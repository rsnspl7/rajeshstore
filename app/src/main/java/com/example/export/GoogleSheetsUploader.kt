package com.example.export

import com.example.data.GstCalculator
import com.example.data.ItcMonthRecord
import com.example.data.PurchaseItcEntry
import com.example.data.SaleEntry
import com.example.data.SellerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

sealed interface GoogleSheetUploadResult {
    data class Success(
        val sheet: UploadedSheetInfo,
        val wasUpdated: Boolean,
    ) : GoogleSheetUploadResult

    data class AuthError(val message: String) : GoogleSheetUploadResult
    data class Failure(val message: String) : GoogleSheetUploadResult
}

object GoogleSheetsUploader {
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val GOOGLE_SHEET_MIME_TYPE = "application/vnd.google-apps.spreadsheet"
    private const val MAX_MULTIPART_BYTES = 5 * 1024 * 1024 // 5 MB Drive API multipart limit
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    fun buildSheetTitle(monthKey: String, businessName: String): String {
        val seller = businessName.trim().ifBlank { "Rajesh Store" }.take(40)
        val monthLabel = GstCalculator.formatMonthTitle(monthKey)
        return "$seller - GST Sales $monthLabel"
    }

    private fun escapeJsonString(raw: String): String = buildString(raw.length + 8) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    internal fun buildMultipartBody(
        boundary: String,
        title: String,
        xlsxBytes: ByteArray,
    ): ByteArray {
        val metadataJson = """{"name":${escapeJsonString(title)},"mimeType":${escapeJsonString(GOOGLE_SHEET_MIME_TYPE)}}"""

        val crlf = "\r\n"
        val out = ByteArrayOutputStream(xlsxBytes.size + 512)
        val header1 = buildString {
            append("--").append(boundary).append(crlf)
            append("Content-Type: application/json; charset=UTF-8").append(crlf)
            append(crlf)
            append(metadataJson).append(crlf)
            append("--").append(boundary).append(crlf)
            append("Content-Type: ").append(ExcelExportWriter.XLSX_MIME_TYPE).append(crlf)
            append(crlf)
        }
        val footer = "$crlf--$boundary--$crlf"
        out.write(header1.toByteArray(Charsets.UTF_8))
        out.write(xlsxBytes)
        out.write(footer.toByteArray(Charsets.UTF_8))
        return out.toByteArray()
    }

    internal fun parseErrorMessage(httpCode: Int, responseBody: String): Pair<Boolean, String> {
        val parsedMsg = try {
            val root = JSONObject(responseBody)
            root.optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val lower = "$parsedMsg $responseBody".lowercase()
        return when {
            httpCode == 401 -> true to "Google authorization expired. Please try uploading again."
            httpCode == 403 && (lower.contains("insufficient") || lower.contains("scope")) ->
                true to "Please allow Google Drive access to create your Google Sheet."
            httpCode == 403 && (lower.contains("has not been used") || lower.contains("disabled")) ->
                false to "Google Drive API is not enabled yet for this project. Enable it in Google Cloud Console and retry."
            httpCode == 403 ->
                false to (parsedMsg.ifBlank { "Google Drive refused access to create the sheet." })
            httpCode == 404 ->
                false to "Previously uploaded sheet was not found."
            httpCode in 500..599 ->
                false to "Google Drive is temporarily unavailable. Please try again in a moment."
            else ->
                false to (parsedMsg.ifBlank { "Upload failed (HTTP $httpCode). Please try again." })
        }
    }

    suspend fun uploadMonthRegister(
        accessToken: String,
        monthKey: String,
        entries: List<SaleEntry>,
        profile: SellerProfile?,
        existingSpreadsheetId: String? = null,
        itcRecord: ItcMonthRecord? = null,
        purchases: List<PurchaseItcEntry> = emptyList(),
    ): GoogleSheetUploadResult = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) {
            return@withContext GoogleSheetUploadResult.AuthError("Google authorization token missing. Please try again.")
        }
        if (entries.isEmpty()) {
            return@withContext GoogleSheetUploadResult.Failure("Add at least one invoice before uploading.")
        }

        val title = buildSheetTitle(monthKey, profile?.businessName.orEmpty())
        val xlsxStream = ByteArrayOutputStream()
        ExcelExportWriter.writeXlsx(xlsxStream, monthKey, entries, profile, itcRecord, purchases)
        val xlsxBytes = xlsxStream.toByteArray()

        if (xlsxBytes.size > MAX_MULTIPART_BYTES) {
            return@withContext GoogleSheetUploadResult.Failure("This month's sheet is too large for direct upload.")
        }

        val boundary = "rajesh_store_${UUID.randomUUID().toString().replace("-", "")}"
        val body = buildMultipartBody(boundary, title, xlsxBytes)

        val validExistingId = existingSpreadsheetId
            ?.takeIf { UploadedSheetsStore.isValidSpreadsheetId(it) }

        if (validExistingId != null) {
            val patchResult = sendUploadRequest(
                method = "PATCH",
                endpoint = "https://www.googleapis.com/upload/drive/v3/files/$validExistingId?uploadType=multipart&fields=id,name,webViewLink",
                accessToken = accessToken,
                boundary = boundary,
                body = body,
                fallbackTitle = title,
                invoiceCount = entries.size,
                isUpdate = true,
            )
            // If the previously uploaded sheet was deleted or trashed externally, create a fresh sheet.
            if (patchResult !is HttpUploadOutcome.NotFound) {
                return@withContext patchResult.toPublicResult()
            }
        }

        val postResult = sendUploadRequest(
            method = "POST",
            endpoint = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webViewLink",
            accessToken = accessToken,
            boundary = boundary,
            body = body,
            fallbackTitle = title,
            invoiceCount = entries.size,
            isUpdate = false,
        )
        postResult.toPublicResult()
    }

    private sealed interface HttpUploadOutcome {
        data class Ok(val result: GoogleSheetUploadResult.Success) : HttpUploadOutcome
        data object NotFound : HttpUploadOutcome
        data class Auth(val message: String) : HttpUploadOutcome
        data class Error(val message: String) : HttpUploadOutcome

        fun toPublicResult(): GoogleSheetUploadResult = when (this) {
            is Ok -> result
            NotFound -> GoogleSheetUploadResult.Failure("Google Sheet could not be found.")
            is Auth -> GoogleSheetUploadResult.AuthError(message)
            is Error -> GoogleSheetUploadResult.Failure(message)
        }
    }

    private fun sendUploadRequest(
        method: String,
        endpoint: String,
        accessToken: String,
        boundary: String,
        body: ByteArray,
        fallbackTitle: String,
        invoiceCount: Int,
        isUpdate: Boolean,
    ): HttpUploadOutcome {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                doInput = true
                useCaches = false
                if (method == "PATCH") {
                    requestMethod = "POST"
                    setRequestProperty("X-HTTP-Method-Override", "PATCH")
                } else {
                    requestMethod = method
                }
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                setFixedLengthStreamingMode(body.size)
            }

            conn.outputStream.use { out ->
                out.write(body)
                out.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            when {
                code in 200..299 -> {
                    val json = JSONObject(responseText)
                    val id = json.optString("id").trim()
                    val name = json.optString("name").ifBlank { fallbackTitle }
                    val rawLink = json.optString("webViewLink").ifBlank { null }
                    if (!UploadedSheetsStore.isValidSpreadsheetId(id)) {
                        HttpUploadOutcome.Error("Google Drive returned an unexpected sheet ID.")
                    } else {
                        val safeLink = UploadedSheetsStore.sanitizeSheetUrl(rawLink, id)
                        HttpUploadOutcome.Ok(
                            GoogleSheetUploadResult.Success(
                                sheet = UploadedSheetInfo(
                                    spreadsheetId = id,
                                    title = name,
                                    webViewLink = safeLink,
                                    uploadedAtMillis = System.currentTimeMillis(),
                                    invoiceCount = invoiceCount,
                                ),
                                wasUpdated = isUpdate,
                            )
                        )
                    }
                }
                code == 404 && isUpdate -> HttpUploadOutcome.NotFound
                else -> {
                    val (isAuth, msg) = parseErrorMessage(code, responseText)
                    if (isAuth) HttpUploadOutcome.Auth(msg) else HttpUploadOutcome.Error(msg)
                }
            }
        } catch (_: IOException) {
            HttpUploadOutcome.Error("Network error while uploading to Google Sheets. Check your connection and retry.")
        } catch (e: Exception) {
            HttpUploadOutcome.Error(e.localizedMessage ?: "Upload failed. Please try again.")
        } finally {
            conn?.disconnect()
        }
    }
}

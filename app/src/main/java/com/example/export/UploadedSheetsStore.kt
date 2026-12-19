package com.example.export

import android.content.Context
import androidx.core.content.edit
import java.net.URI

data class UploadedSheetInfo(
    val spreadsheetId: String,
    val title: String,
    val webViewLink: String,
    val uploadedAtMillis: Long,
    val invoiceCount: Int,
)

object UploadedSheetsStore {
    private const val PREFS_NAME = "rajesh_store_uploaded_sheets"
    private const val KEY_ID = "id"
    private const val KEY_TITLE = "title"
    private const val KEY_LINK = "link"
    private const val KEY_TIME = "time"
    private const val KEY_COUNT = "count"

    private val VALID_SHEET_ID = Regex("^[a-zA-Z0-9_-]{10,120}$")
    private val ALLOWED_HOSTS = setOf("docs.google.com", "drive.google.com")

    fun isValidSpreadsheetId(id: String): Boolean = VALID_SHEET_ID.matches(id)

    fun sanitizeSheetUrl(rawUrl: String?, fallbackId: String): String {
        if (!rawUrl.isNullOrBlank()) {
            try {
                val uri = URI(rawUrl.trim())
                val scheme = uri.scheme?.lowercase()
                val host = uri.host?.lowercase()
                if (scheme == "https" && host != null && host in ALLOWED_HOSTS) {
                    return rawUrl.trim()
                }
            } catch (_: Exception) {
                // Fall back to canonical Google Sheets URL below
            }
        }
        return if (isValidSpreadsheetId(fallbackId)) {
            "https://docs.google.com/spreadsheets/d/$fallbackId/edit"
        } else {
            ""
        }
    }

    private fun prefix(userId: String, monthKey: String): String {
        val safeUser = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val safeMonth = monthKey.replace(Regex("[^0-9-]"), "")
        return "${safeUser}_${safeMonth}_"
    }

    fun get(context: Context, userId: String, monthKey: String): UploadedSheetInfo? {
        if (userId.isBlank() || monthKey.isBlank()) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = prefix(userId, monthKey)
        val id = prefs.getString("${p}$KEY_ID", null).orEmpty()
        if (!isValidSpreadsheetId(id)) return null
        val title = prefs.getString("${p}$KEY_TITLE", null).orEmpty()
        val link = sanitizeSheetUrl(prefs.getString("${p}$KEY_LINK", null), id)
        val time = prefs.getLong("${p}$KEY_TIME", 0L)
        val count = prefs.getInt("${p}$KEY_COUNT", 0)
        return UploadedSheetInfo(
            spreadsheetId = id,
            title = title,
            webViewLink = link,
            uploadedAtMillis = time,
            invoiceCount = count,
        )
    }

    fun save(context: Context, userId: String, monthKey: String, info: UploadedSheetInfo) {
        if (userId.isBlank() || monthKey.isBlank() || !isValidSpreadsheetId(info.spreadsheetId)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val p = prefix(userId, monthKey)
        val safeLink = sanitizeSheetUrl(info.webViewLink, info.spreadsheetId)
        prefs.edit {
            putString("${p}$KEY_ID", info.spreadsheetId)
            putString("${p}$KEY_TITLE", info.title)
            putString("${p}$KEY_LINK", safeLink)
            putLong("${p}$KEY_TIME", info.uploadedAtMillis)
            putInt("${p}$KEY_COUNT", info.invoiceCount)
        }
    }
}

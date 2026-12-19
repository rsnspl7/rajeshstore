package com.example

import com.example.data.GstCalculator
import com.example.data.ItcMonthRecord
import com.example.data.MonthSummary
import com.example.data.PurchaseItcEntry
import com.example.data.SaleEntry
import com.example.data.SellerProfile
import com.example.export.ExcelExportWriter
import com.example.export.GoogleSheetsUploader
import com.example.export.UploadedSheetsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class GstAndExportTest {

    @Test
    fun matchesUsersRealSeptemberExcelRowAndTotals() {
        val row1 = GstCalculator.calculateInvoice(qtyKg = 38.0, rate = 360.0)
        assertEquals(13680.0, row1.taxableAmount, 0.001)
        assertEquals(342.0, row1.cgstAmount, 0.001)
        assertEquals(342.0, row1.sgstAmount, 0.001)
        assertEquals(684.0, row1.totalGst, 0.001)
        assertEquals(14364.0, row1.totalAmount, 0.001)

        val row2 = GstCalculator.calculateInvoice(qtyKg = 26.0, rate = 180.0)
        assertEquals(4680.0, row2.taxableAmount, 0.001)
        assertEquals(117.0, row2.cgstAmount, 0.001)
        assertEquals(117.0, row2.sgstAmount, 0.001)
        assertEquals(4914.0, row2.totalAmount, 0.001)

        assertEquals("1-Sep-26", GstCalculator.formatDisplayDate("2026-09-01"))
        assertEquals("38 Kg", GstCalculator.formatQtyWithUnit(38.0))
        assertEquals("360", GstCalculator.formatRateClean(360.0))
        assertEquals("SALE FOR THE SEPT- 2026", GstCalculator.formatSheetHeaderTitle("2026-09"))
    }

    @Test
    fun computesMonthSummaryAndBillRangeAccurately() {
        val entries = listOf(
            SaleEntry(
                id = "1",
                monthKey = "2026-09",
                date = "2026-09-01",
                billNo = "RS/26-27/188",
                qtyKg = 38.0,
                rate = 360.0,
                taxableAmount = 13680.0,
                cgstAmount = 342.0,
                sgstAmount = 342.0,
                totalAmount = 14364.0,
            ),
            SaleEntry(
                id = "2",
                monthKey = "2026-09",
                date = "2026-09-01",
                billNo = "RS/26-27/189",
                qtyKg = 38.0,
                rate = 360.0,
                taxableAmount = 13680.0,
                cgstAmount = 342.0,
                sgstAmount = 342.0,
                totalAmount = 14364.0,
            ),
        )
        val summary = GstCalculator.computeSummary(entries)
        assertEquals(2, summary.invoiceCount)
        assertEquals(76.0, summary.totalQtyKg, 0.001)
        assertEquals(27360.0, summary.totalTaxable, 0.001)
        assertEquals(684.0, summary.totalCgst, 0.001)
        assertEquals(684.0, summary.totalSgst, 0.001)
        assertEquals(1368.0, summary.totalGst, 0.001)
        assertEquals(28728.0, summary.grandTotal, 0.001)
        assertEquals("RS/26-27/188", summary.firstBillNo)
        assertEquals("RS/26-27/189", summary.lastBillNo)
    }

    @Test
    fun suggestsNextSequentialBillNumberPreservingCustomPrefix() {
        val entries = listOf(
            SaleEntry(billNo = "RS/26-27/188"),
            SaleEntry(billNo = "RS/26-27/223"),
        )
        assertEquals("RS/26-27/224", GstCalculator.suggestNextBillNo(entries, "TL-"))
        assertEquals("RS/26-27/001", GstCalculator.suggestNextBillNo(emptyList(), "RS/26-27/"))
    }

    @Test
    fun generatesValidTwoSheetXlsxMatchingUsersSheet() {
        val entries = listOf(
            SaleEntry(
                id = "1",
                monthKey = "2026-09",
                date = "2026-09-01",
                billNo = "RS/26-27/188",
                buyerName = "",
                qtyKg = 38.0,
                rate = 360.0,
                taxableAmount = 13680.0,
                cgstAmount = 342.0,
                sgstAmount = 342.0,
                totalAmount = 14364.0,
            ),
        )
        val profile = SellerProfile(
            businessName = "RS Tea Traders",
            gstin = "19ABCDE1234F1Z5",
            hsnCode = "0902",
        )
        val itcRecord = ItcMonthRecord(
            monthKey = "2026-09",
            openingIgst = 0.0,
            openingCgst = 8869.0,
            openingSgst = 1784.0,
            rcmDate = "2026-09-02",
            rcmBillNo = "LR-101",
            rcmSupplierName = "ABC Transport GTA",
            rcmTaxableAmount = 10000.0,
            rcmIgstAmount = 500.0,
        )
        val purchases = listOf(
            PurchaseItcEntry(
                id = "p1",
                monthKey = "2026-09",
                supplierGstin = "20AANFS1346J1Z9",
                supplierName = "M/S SREE RAM TRADERS",
                invoiceNo = "SRT2612238",
                invoiceDate = "2026-09-01",
                placeOfSupply = "Jharkhand",
                taxableValue = 7456.0,
                cgstAmount = 186.40,
                sgstAmount = 186.40,
                invoiceValue = 7828.80,
            ),
        )
        val out = ByteArrayOutputStream()
        ExcelExportWriter.writeXlsx(out, "2026-09", entries, profile, itcRecord, purchases)

        val zipEntries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                zipEntries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }

        assertTrue(zipEntries["[Content_Types].xml"].orEmpty().contains("openxmlformats-package.relationships+xml"))
        assertTrue(zipEntries["xl/workbook.xml"].orEmpty().contains("Purchases 2B"))
        val sheet1 = zipEntries["xl/worksheets/sheet1.xml"].orEmpty()
        val sheet2 = zipEntries["xl/worksheets/sheet2.xml"].orEmpty()
        val sheet3 = zipEntries["xl/worksheets/sheet3.xml"].orEmpty()
        assertTrue(sheet1.contains("SALE FOR THE SEPT- 2026"))
        assertTrue(sheet1.contains("hsn 0902"))
        assertTrue(sheet1.contains("OUTPUT IGST"))
        assertTrue(sheet1.contains("cgst @ 2.5%"))
        assertTrue(sheet1.contains("LR-101"))
        assertTrue(sheet1.contains("RS/26-27/188"))
        assertTrue(sheet1.contains("1-Sep-26"))
        assertTrue(sheet1.contains("ROUND(D9*E9,2)"))
        assertTrue(sheet2.contains("'Sales Register'!F5"))
        assertTrue(sheet2.contains("ADD : RCM ITC (GTA FREIGHT"))
        assertTrue(sheet2.contains("ITC C/F FOR NEXT MONTH"))
        assertTrue(sheet2.contains("0902"))
        assertTrue(sheet3.contains("M/S SREE RAM TRADERS"))
        assertTrue(sheet3.contains("SRT2612238"))
    }

    @Test
    fun computesRule88AItcReconciliationMatchingUsersScreenshot() {
        val salesSummary = MonthSummary(
            totalCgst = 5870.00,
            totalSgst = 5870.00,
            totalGst = 11740.00,
        )
        val itcRecord = ItcMonthRecord(
            openingIgst = 0.0,
            openingCgst = 8869.00,
            openingSgst = 1784.00,
        )
        val purchases = listOf(
            PurchaseItcEntry(
                taxableValue = 364016.62,
                igstAmount = 15002.70,
                cgstAmount = 1637.07,
                sgstAmount = 1637.07,
            ),
        )
        val rec = GstCalculator.computeItcReconciliation(salesSummary, itcRecord, purchases)
        assertEquals(10653.00, rec.openingTotal, 0.001)
        assertEquals(18276.84, rec.purchaseTotal, 0.001)
        assertEquals(28929.84, rec.totalItcAll, 0.001)
        assertEquals(11740.00, rec.outputTotalAll, 0.001)
        // Rule 88A exhausts IGST ITC first to cover both CGST & SGST output
        assertEquals(5870.00, rec.igstUsedOnCgst, 0.001)
        assertEquals(5870.00, rec.igstUsedOnSgst, 0.001)
        assertEquals(0.00, rec.totalCashPayable, 0.001)
        assertEquals(3262.70, rec.closingItcIgst, 0.001)
        assertEquals(10506.07, rec.closingItcCgst, 0.001)
        assertEquals(3421.07, rec.closingItcSgst, 0.001)
        assertEquals(17189.84, rec.closingItcTotal, 0.001)
    }

    @Test
    fun enforcesCashPaymentForRcmFreightAndAddsSeparateItc() {
        assertEquals(500.00, GstCalculator.calculateRcmIgst(10000.0, 5.0), 0.001)
        val salesSummary = MonthSummary(
            totalCgst = 1000.00,
            totalSgst = 1000.00,
            totalGst = 2000.00,
        )
        val itcRecord = ItcMonthRecord(
            openingIgst = 0.0,
            openingCgst = 5000.00,
            openingSgst = 5000.00,
            rcmTaxableAmount = 10000.00,
            rcmIgstAmount = 500.00,
        )
        val rec = GstCalculator.computeItcReconciliation(salesSummary, itcRecord, emptyList())
        assertEquals(500.00, rec.rcmIgst, 0.001)
        assertEquals(500.00, rec.totalItcIgst, 0.001)
        assertEquals(500.00, rec.outputTotalIgst, 0.001)
        // RCM IGST MUST be paid in cash even though CGST/SGST ITC surplus exists
        assertEquals(500.00, rec.cashRcmIgst, 0.001)
        assertEquals(500.00, rec.totalCashPayable, 0.001)
        // RCM ITC must NOT be used against normal forward output tax liability; it carries forward in IGST
        assertEquals(0.00, rec.igstUsedOnCgst, 0.001)
        assertEquals(0.00, rec.igstUsedOnSgst, 0.001)
        assertEquals(500.00, rec.closingItcIgst, 0.001)
        assertEquals(4000.00, rec.closingItcCgst, 0.001)
        assertEquals(4000.00, rec.closingItcSgst, 0.001)
        assertEquals(8500.00, rec.closingItcTotal, 0.001)

        // When there is NO normal ITC, forward CGST/SGST output MUST still be payable in cash (RCM ITC untouched)
        val noOpeningRec = GstCalculator.computeItcReconciliation(
            salesSummary,
            ItcMonthRecord(rcmTaxableAmount = 10000.00, rcmIgstAmount = 500.00),
            emptyList(),
        )
        assertEquals(1000.00, noOpeningRec.cashForwardCgst, 0.001)
        assertEquals(1000.00, noOpeningRec.cashForwardSgst, 0.001)
        assertEquals(500.00, noOpeningRec.cashRcmIgst, 0.001)
        assertEquals(2500.00, noOpeningRec.totalCashPayable, 0.001)
        assertEquals(500.00, noOpeningRec.closingItcIgst, 0.001)
        assertEquals(500.00, noOpeningRec.closingItcTotal, 0.001)
    }

    @Test
    fun formatsCompactMobileColumnsAndTodayDefaultDate() {
        assertEquals("1-Sep", GstCalculator.formatCompactDate("2026-09-01"))
        assertEquals("RS/188", GstCalculator.formatCompactBillNo("RS/26-27/188"))
        val currentMonth = GstCalculator.currentMonthKey()
        assertEquals(GstCalculator.currentIsoDate(), GstCalculator.defaultDateForMonth(currentMonth))
        assertEquals("2025-01-01", GstCalculator.defaultDateForMonth("2025-01"))
    }

    @Test
    fun buildsValidGoogleSheetsMultipartPayloadAndSanitizesLinks() {
        val title = GoogleSheetsUploader.buildSheetTitle("2026-09", "")
        assertEquals("Rajesh Store - GST Sales September 2026", title)

        val bodyBytes = GoogleSheetsUploader.buildMultipartBody(
            boundary = "test_boundary",
            title = title,
            xlsxBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04),
        )
        val bodyText = bodyBytes.toString(Charsets.UTF_8)
        assertTrue(bodyText.contains("--test_boundary\r\n"))
        assertTrue(bodyText.contains("application/json; charset=UTF-8"))
        assertTrue(bodyText.contains(GoogleSheetsUploader.GOOGLE_SHEET_MIME_TYPE))
        assertTrue(bodyText.contains(ExcelExportWriter.XLSX_MIME_TYPE))
        assertTrue(bodyText.contains("--test_boundary--\r\n"))

        assertTrue(UploadedSheetsStore.isValidSpreadsheetId("1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms"))
        assertFalse(UploadedSheetsStore.isValidSpreadsheetId("../evil"))
        assertFalse(UploadedSheetsStore.isValidSpreadsheetId("short"))

        assertEquals(
            "https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit",
            UploadedSheetsStore.sanitizeSheetUrl(
                "javascript:alert(1)",
                "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            ),
        )
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit?usp=drivesdk",
            UploadedSheetsStore.sanitizeSheetUrl(
                "https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit?usp=drivesdk",
                "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            ),
        )
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit",
            UploadedSheetsStore.sanitizeSheetUrl(
                "https://evil.example.com/phish",
                "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            ),
        )
    }

    @Test
    fun parsesGoogleDriveApiErrorsClearly() {
        val (isAuth401, msg401) = GoogleSheetsUploader.parseErrorMessage(401, """{"error":{"message":"Invalid Credentials"}}""")
        assertTrue(isAuth401)
        assertTrue(msg401.contains("expired"))

        val (isAuthDisabled, msgDisabled) = GoogleSheetsUploader.parseErrorMessage(
            403,
            """{"error":{"message":"Google Drive API has not been used in project 123 before or it is disabled."}}""",
        )
        assertFalse(isAuthDisabled)
        assertTrue(msgDisabled.contains("not enabled"))

        val (isAuthScope, msgScope) = GoogleSheetsUploader.parseErrorMessage(
            403,
            """{"error":{"message":"Request had insufficient authentication scopes."}}""",
        )
        assertTrue(isAuthScope)
        assertTrue(msgScope.contains("Google Drive access"))
    }
}

package com.example.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.GstCalculator
import com.example.data.ItcMonthRecord
import com.example.data.ItcReconciliation
import com.example.data.MonthSummary
import com.example.data.PurchaseItcEntry
import com.example.data.SaleEntry
import com.example.data.SellerProfile
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelExportWriter {
    const val XLSX_MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val CSV_MIME_TYPE = "text/csv"

    fun buildFileName(monthKey: String, businessName: String, extension: String): String {
        val slug = businessName
            .ifBlank { "Rajesh Store" }
            .replace(Regex("[^a-zA-Z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "Rajesh_Store" }
        val monthSlug = GstCalculator.formatMonthShortFileSlug(monthKey)
        return "${slug}_GST_Sales_${monthSlug}.$extension"
    }

    fun writeXlsxToCache(
        context: Context,
        monthKey: String,
        entries: List<SaleEntry>,
        profile: SellerProfile?,
        itcRecord: ItcMonthRecord? = null,
        purchases: List<PurchaseItcEntry> = emptyList(),
    ): Pair<File, Uri> {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = buildFileName(monthKey, profile?.businessName.orEmpty(), "xlsx")
        val file = File(exportDir, fileName)
        FileOutputStream(file).use { out ->
            writeXlsx(out, monthKey, entries, profile, itcRecord, purchases)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun writeCsvToCache(
        context: Context,
        monthKey: String,
        entries: List<SaleEntry>,
        profile: SellerProfile?,
    ): Pair<File, Uri> {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = buildFileName(monthKey, profile?.businessName.orEmpty(), "csv")
        val file = File(exportDir, fileName)
        FileOutputStream(file).use { out ->
            writeCsv(out, monthKey, entries, profile)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun writeXlsx(
        outputStream: OutputStream,
        monthKey: String,
        entries: List<SaleEntry>,
        profile: SellerProfile?,
        itcRecord: ItcMonthRecord? = null,
        purchases: List<PurchaseItcEntry> = emptyList(),
    ) {
        val summary = GstCalculator.computeSummary(entries)
        val reconciliation = GstCalculator.computeItcReconciliation(summary, itcRecord, purchases)
        ZipOutputStream(outputStream).use { zip ->
            addZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            addZipEntry(zip, "_rels/.rels", rootRelsXml())
            addZipEntry(zip, "xl/workbook.xml", workbookXml())
            addZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
            addZipEntry(zip, "xl/styles.xml", stylesXml())
            addZipEntry(zip, "xl/worksheets/sheet1.xml", salesRegisterSheetXml(monthKey, entries, summary, profile, itcRecord))
            addZipEntry(zip, "xl/worksheets/sheet2.xml", gstSummarySheetXml(monthKey, entries, summary, profile, reconciliation, purchases.size))
            addZipEntry(zip, "xl/worksheets/sheet3.xml", purchasesSheetXml(monthKey, purchases, reconciliation, profile))
        }
    }

    fun writeCsv(
        outputStream: OutputStream,
        monthKey: String,
        entries: List<SaleEntry>,
        profile: SellerProfile?,
    ) {
        val summary = GstCalculator.computeSummary(entries)
        val hsn = profile?.hsnCode?.ifBlank { "0902" } ?: "0902"
        val sb = StringBuilder()
        sb.append('\uFEFF')
        val seller = profile?.businessName?.ifBlank { "Rajesh Store" } ?: "Rajesh Store"
        val gstin = profile?.gstin.orEmpty()
        sb.appendLine("${csvCell(GstCalculator.formatSheetHeaderTitle(monthKey))},${csvCell(seller)},${csvCell(if (gstin.isNotBlank()) "GSTIN: $gstin" else "")},${csvCell("HSN $hsn")}")
        sb.appendLine("TOTAL SUMMARY,,Invoices: ${summary.invoiceCount},${fmtNum(summary.totalQtyKg, 3)} Kg,,${fmtNum(summary.totalTaxable, 2)},0.00,${fmtNum(summary.totalCgst, 2)},${fmtNum(summary.totalSgst, 2)},${fmtNum(summary.grandTotal, 2)},Total GST: ${fmtNum(summary.totalGst, 2)}")
        sb.appendLine("SL NO,DATE,BILL NO,QTY,RATE,Taxable value,OUTPUT IGST,cgst @ 2.5%,SGST 2.5%,TOTAL,HSN $hsn / Party")
        entries.forEachIndexed { idx, e ->
            sb.appendLine(
                listOf(
                    (idx + 1).toString(),
                    csvCell(GstCalculator.formatDisplayDate(e.date)),
                    csvCell(e.billNo),
                    "${GstCalculator.formatQty(e.qtyKg)} Kg",
                    fmtNum(e.rate, 2),
                    fmtNum(e.taxableAmount, 2),
                    "0.00",
                    fmtNum(e.cgstAmount, 2),
                    fmtNum(e.sgstAmount, 2),
                    fmtNum(e.totalAmount, 2),
                    csvCell(e.buyerName.ifBlank { hsn }),
                ).joinToString(",")
            )
        }
        outputStream.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    private fun salesRegisterSheetXml(
        monthKey: String,
        entries: List<SaleEntry>,
        summary: MonthSummary,
        profile: SellerProfile?,
        itcRecord: ItcMonthRecord?,
    ): String {
        val sheetTitle = GstCalculator.formatSheetHeaderTitle(monthKey)
        val fy = GstCalculator.formatFinancialYear(monthKey)
        val seller = profile?.businessName?.ifBlank { "Rajesh Store" } ?: "Rajesh Store"
        val hsn = profile?.hsnCode?.ifBlank { "0902" } ?: "0902"
        val gstinPart = profile?.gstin?.takeIf { it.isNotBlank() }?.let { " · GSTIN: $it" } ?: ""
        val addrPart = profile?.address?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""

        val headerRow = 7
        val rcmRow = 8 // Sl No 0 — RCM Freight (GTA)
        val firstDataRow = 9
        val lastDataRow = (firstDataRow + entries.size - 1).coerceAtLeast(firstDataRow)
        val bottomTotalRow = firstDataRow + entries.size

        val rcmDate = itcRecord?.rcmDate?.takeIf { it.isNotBlank() }?.let { GstCalculator.formatDisplayDate(it) } ?: "RCM"
        val rcmBill = itcRecord?.rcmBillNo?.ifBlank { "RCM-GTA" } ?: "RCM-GTA"
        val rcmSupplier = itcRecord?.rcmSupplierName?.ifBlank { "GTA Freight (RCM 5%)" } ?: "GTA Freight (RCM 5%)"
        val rcmTaxable = itcRecord?.rcmTaxableAmount ?: 0.0
        val rcmIgst = itcRecord?.rcmIgstAmount ?: 0.0
        val rcmTotal = rcmTaxable + rcmIgst

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"><pane ySplit="7" topLeftCell="A8" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<cols>""")
        sb.append("""<col min="1" max="1" width="7" customWidth="1"/>""")   // A: SL NO
        sb.append("""<col min="2" max="2" width="12" customWidth="1"/>""")  // B: DATE
        sb.append("""<col min="3" max="3" width="17" customWidth="1"/>""")  // C: BILL NO
        sb.append("""<col min="4" max="4" width="12" customWidth="1"/>""")  // D: QTY (Kg)
        sb.append("""<col min="5" max="5" width="11" customWidth="1"/>""")  // E: RATE
        sb.append("""<col min="6" max="6" width="16" customWidth="1"/>""")  // F: Taxable value
        sb.append("""<col min="7" max="7" width="14" customWidth="1"/>""")  // G: OUTPUT IGST
        sb.append("""<col min="8" max="8" width="14" customWidth="1"/>""")  // H: cgst @ 2.5%
        sb.append("""<col min="9" max="9" width="14" customWidth="1"/>""")  // I: SGST 2.5%
        sb.append("""<col min="10" max="10" width="16" customWidth="1"/>""") // J: TOTAL
        sb.append("""<col min="11" max="11" width="22" customWidth="1"/>""") // K: hsn 0902 / Notes
        sb.append("""</cols>""")
        sb.append("""<sheetData>""")

        // Row 1: Title banner matching user's Excel sheet ("SALE FOR THE SEPT- 2026")
        sb.append("""<row r="1" ht="28" customHeight="1">""")
        sb.append(inlineStrCell("A1", sheetTitle, 1))
        for (col in listOf("B", "C", "D", "E", "F", "G", "H", "I", "J", "K")) {
            sb.append(inlineStrCell("${col}1", "", 1))
        }
        sb.append("""</row>""")

        // Row 2: Seller subtitle
        sb.append("""<row r="2" ht="18" customHeight="1">""")
        sb.append(inlineStrCell("A2", "$seller · $fy · HSN $hsn · GST 5% (CGST 2.5% + SGST 2.5%) · Sl 0 = RCM Freight GTA$gstinPart$addrPart", 2))
        for (col in listOf("B", "C", "D", "E", "F", "G", "H", "I", "J", "K")) {
            sb.append(inlineStrCell("${col}2", "", 2))
        }
        sb.append("""</row>""")

        // Row 3: Blank spacer
        sb.append("""<row r="3" ht="8" customHeight="1"/>""")

        // Row 4: Top summary label row
        sb.append("""<row r="4" ht="19" customHeight="1">""")
        sb.append(inlineStrCell("A4", "SUM", 18))
        sb.append(inlineStrCell("B4", "Invoices", 18))
        sb.append(inlineStrCell("C4", "Sales GST (5%)", 18))
        sb.append(inlineStrCell("D4", "Total Qty", 18))
        sb.append(inlineStrCell("E4", "Avg Rate", 18))
        sb.append(inlineStrCell("F4", "Taxable Sum", 18))
        sb.append(inlineStrCell("G4", "RCM IGST", 18))
        sb.append(inlineStrCell("H4", "CGST 2.5%", 18))
        sb.append(inlineStrCell("I4", "SGST 2.5%", 18))
        sb.append(inlineStrCell("J4", "Grand Total", 18))
        sb.append(inlineStrCell("K4", "HSN Code", 18))
        sb.append("""</row>""")

        // Row 5: Top summary live Excel formula row
        val hasEntries = entries.isNotEmpty()
        val avgRate = if (summary.totalQtyKg > 0.0) {
            BigDecimal.valueOf(summary.totalTaxable)
                .divide(BigDecimal.valueOf(summary.totalQtyKg), 2, RoundingMode.HALF_UP)
                .toDouble()
        } else 0.0

        sb.append("""<row r="5" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A5", "TOP", 3))
        if (hasEntries) {
            sb.append(formulaCell("B5", "COUNTA(C$firstDataRow:C$lastDataRow)", summary.invoiceCount.toDouble(), 4))
            sb.append(formulaCell("C5", "H5+I5", summary.totalGst, 6))
            sb.append(formulaCell("D5", "SUM(D$firstDataRow:D$lastDataRow)", summary.totalQtyKg, 5))
            sb.append(formulaCell("E5", "IF(D5>0,ROUND(F5/D5,2),0)", avgRate, 6))
            sb.append(formulaCell("F5", "SUM(F$firstDataRow:F$lastDataRow)", summary.totalTaxable, 6))
            sb.append(formulaCell("G5", "G$rcmRow", rcmIgst, 6))
            sb.append(formulaCell("H5", "SUM(H$firstDataRow:H$lastDataRow)", summary.totalCgst, 6))
            sb.append(formulaCell("I5", "SUM(I$firstDataRow:I$lastDataRow)", summary.totalSgst, 6))
            sb.append(formulaCell("J5", "SUM(J$firstDataRow:J$lastDataRow)", summary.grandTotal, 19))
        } else {
            sb.append(numCell("B5", 0.0, 4))
            sb.append(numCell("C5", 0.0, 6))
            sb.append(numCell("D5", 0.0, 5))
            sb.append(numCell("E5", 0.0, 6))
            sb.append(numCell("F5", 0.0, 6))
            sb.append(formulaCell("G5", "G$rcmRow", rcmIgst, 6))
            sb.append(numCell("H5", 0.0, 6))
            sb.append(numCell("I5", 0.0, 6))
            sb.append(numCell("J5", 0.0, 19))
        }
        sb.append(inlineStrCell("K5", "HSN $hsn", 3))
        sb.append("""</row>""")

        // Row 6: Spacer
        sb.append("""<row r="6" ht="10" customHeight="1"/>""")

        // Row 7: Column headers matching user's exact Excel sheet + new OUTPUT IGST column (A..K)
        sb.append("""<row r="$headerRow" ht="26" customHeight="1">""")
        sb.append(inlineStrCell("A$headerRow", "SL NO", 7))
        sb.append(inlineStrCell("B$headerRow", "DATE", 7))
        sb.append(inlineStrCell("C$headerRow", "BILL NO", 7))
        sb.append(inlineStrCell("D$headerRow", "QTY", 7))
        sb.append(inlineStrCell("E$headerRow", "RATE", 7))
        sb.append(inlineStrCell("F$headerRow", "Taxable value", 7))
        sb.append(inlineStrCell("G$headerRow", "OUTPUT IGST", 27))
        sb.append(inlineStrCell("H$headerRow", "cgst @ 2.5%", 20))
        sb.append(inlineStrCell("I$headerRow", "SGST 2.5%", 20))
        sb.append(inlineStrCell("J$headerRow", "TOTAL", 7))
        sb.append(inlineStrCell("K$headerRow", "hsn $hsn", 7))
        sb.append("""</row>""")

        // Row 8: Sl No 0 — RCM inward supply (Freight service by GTA @ 5% IGST)
        sb.append("""<row r="$rcmRow" ht="22" customHeight="1">""")
        sb.append(numCell("A$rcmRow", 0.0, 28))
        sb.append(inlineStrCell("B$rcmRow", rcmDate, 28))
        sb.append(inlineStrCell("C$rcmRow", rcmBill, 29))
        sb.append(inlineStrCell("D$rcmRow", "GTA", 28))
        sb.append(inlineStrCell("E$rcmRow", "5% RCM", 28))
        sb.append(numCell("F$rcmRow", rcmTaxable, 30))
        sb.append(numCell("G$rcmRow", rcmIgst, 30))
        sb.append(numCell("H$rcmRow", 0.0, 30))
        sb.append(numCell("I$rcmRow", 0.0, 30))
        sb.append(formulaCell("J$rcmRow", "ROUND(F$rcmRow+G$rcmRow+H$rcmRow+I$rcmRow,2)", rcmTotal, 30))
        sb.append(inlineStrCell("K$rcmRow", "$rcmSupplier (Cash)", 29))
        sb.append("""</row>""")

        // Data rows (Sl No 1..N) with live row formulas + OUTPUT IGST + shaded peach CGST/SGST + right-hand HSN 0902 summary block
        entries.forEachIndexed { idx, entry ->
            val r = firstDataRow + idx
            val isOdd = idx % 2 == 1
            val sText = if (isOdd) 9 else 8
            val sCenter = if (isOdd) 11 else 10
            val sQty = if (isOdd) 13 else 12
            val sRate = if (isOdd) 24 else 23
            val sMoney = if (isOdd) 15 else 14
            val sTax = if (isOdd) 22 else 21
            val sTotal = if (isOdd) 17 else 16

            sb.append("""<row r="$r" ht="20" customHeight="1">""")
            sb.append(numCell("A$r", (idx + 1).toDouble(), sCenter))
            sb.append(inlineStrCell("B$r", GstCalculator.formatDisplayDate(entry.date), sCenter))
            sb.append(inlineStrCell("C$r", entry.billNo, sText))
            sb.append(numCell("D$r", entry.qtyKg, sQty))
            sb.append(numCell("E$r", entry.rate, sRate))
            sb.append(formulaCell("F$r", "ROUND(D$r*E$r,2)", entry.taxableAmount, sMoney))
            sb.append(numCell("G$r", 0.0, sMoney))
            sb.append(formulaCell("H$r", "ROUND(F$r*0.025,2)", entry.cgstAmount, sTax))
            sb.append(formulaCell("I$r", "ROUND(F$r*0.025,2)", entry.sgstAmount, sTax))
            sb.append(formulaCell("J$r", "ROUND(F$r+G$r+H$r+I$r,2)", entry.totalAmount, sTotal))

            when (idx) {
                0 -> sb.append(inlineStrCell("K$r", summary.firstBillNo, 10))
                1 -> sb.append(inlineStrCell("K$r", summary.lastBillNo, 10))
                2 -> sb.append(formulaCell("K$r", "COUNTA(C$firstDataRow:C$lastDataRow)", summary.invoiceCount.toDouble(), 10))
                3 -> sb.append(formulaCell("K$r", "SUM(D$firstDataRow:D$lastDataRow)", summary.totalQtyKg, 12))
                else -> sb.append(inlineStrCell("K$r", entry.buyerName, sText))
            }
            sb.append("""</row>""")
        }

        // Bottom Totals Row
        if (hasEntries) {
            sb.append("""<row r="$bottomTotalRow" ht="23" customHeight="1">""")
            sb.append(inlineStrCell("A$bottomTotalRow", "", 3))
            sb.append(inlineStrCell("B$bottomTotalRow", "SALES TOT", 3))
            sb.append(formulaCell("C$bottomTotalRow", "COUNTA(C$firstDataRow:C$lastDataRow)", summary.invoiceCount.toDouble(), 4))
            sb.append(formulaCell("D$bottomTotalRow", "SUM(D$firstDataRow:D$lastDataRow)", summary.totalQtyKg, 5))
            sb.append(inlineStrCell("E$bottomTotalRow", "", 3))
            sb.append(formulaCell("F$bottomTotalRow", "SUM(F$firstDataRow:F$lastDataRow)", summary.totalTaxable, 6))
            sb.append(formulaCell("G$bottomTotalRow", "G$rcmRow", rcmIgst, 6))
            sb.append(formulaCell("H$bottomTotalRow", "SUM(H$firstDataRow:H$lastDataRow)", summary.totalCgst, 6))
            sb.append(formulaCell("I$bottomTotalRow", "SUM(I$firstDataRow:I$lastDataRow)", summary.totalSgst, 6))
            sb.append(formulaCell("J$bottomTotalRow", "SUM(J$firstDataRow:J$lastDataRow)", summary.grandTotal, 19))
            sb.append(inlineStrCell("K$bottomTotalRow", "HSN $hsn", 3))
            sb.append("""</row>""")
        }

        sb.append("""</sheetData>""")
        sb.append("""<mergeCells count="2"><mergeCell ref="A1:K1"/><mergeCell ref="A2:K2"/></mergeCells>""")
        sb.append("""<pageMargins left="0.3" right="0.3" top="0.45" bottom="0.45" header="0.2" footer="0.2"/>""")
        sb.append("""</worksheet>""")
        return sb.toString()
    }

    private fun gstSummarySheetXml(
        monthKey: String,
        entries: List<SaleEntry>,
        summary: MonthSummary,
        profile: SellerProfile?,
        reconciliation: ItcReconciliation,
        purchaseCount: Int,
    ): String {
        val monthTitle = GstCalculator.formatMonthTitle(monthKey)
        val fy = GstCalculator.formatFinancialYear(monthKey)
        val seller = profile?.businessName?.ifBlank { "Rajesh Store" } ?: "Rajesh Store"
        val gstin = profile?.gstin?.ifBlank { "Not specified" } ?: "Not specified"
        val hsn = profile?.hsnCode?.ifBlank { "0902" } ?: "0902"
        val firstBill = entries.firstOrNull()?.billNo ?: "-"
        val lastBill = entries.lastOrNull()?.billNo ?: "-"
        val pTotalRow = 5 + purchaseCount.coerceAtLeast(1)

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        sb.append("""<col min="1" max="1" width="34" customWidth="1"/>""")
        sb.append("""<col min="2" max="2" width="16" customWidth="1"/>""")
        sb.append("""<col min="3" max="3" width="16" customWidth="1"/>""")
        sb.append("""<col min="4" max="4" width="16" customWidth="1"/>""")
        sb.append("""<col min="5" max="5" width="18" customWidth="1"/>""")
        sb.append("""</cols>""")
        sb.append("""<sheetData>""")

        sb.append("""<row r="1" ht="28" customHeight="1">""")
        sb.append(inlineStrCell("A1", "GST Return & ITC Reconciliation — $monthTitle", 1))
        for (c in listOf("B", "C", "D", "E")) sb.append(inlineStrCell("${c}1", "", 1))
        sb.append("""</row>""")

        sb.append("""<row r="2" ht="18" customHeight="1">""")
        sb.append(inlineStrCell("A2", "$seller · $fy · HSN $hsn · GST Rule 88A & RCM Compliant", 2))
        for (c in listOf("B", "C", "D", "E")) sb.append(inlineStrCell("${c}2", "", 2))
        sb.append("""</row>""")

        val textRows = listOf(
            "Business / Trade Name" to seller,
            "GSTIN" to gstin,
            "HSN Code" to hsn,
            "Return Period" to "$monthTitle ($fy)",
            "Tax Rate Slab" to "5% (CGST 2.5% + SGST 2.5%) | RCM GTA 5% IGST",
            "Invoice Series Range" to if (entries.isEmpty()) "No invoices" else "$firstBill to $lastBill",
        )
        var r = 4
        textRows.forEachIndexed { i, (label, value) ->
            val s = if (i % 2 == 1) 9 else 8
            sb.append("""<row r="$r" ht="20" customHeight="1">""")
            sb.append(inlineStrCell("A$r", label, s))
            sb.append(inlineStrCell("B$r", value, s))
            sb.append("""</row>""")
            r++
        }

        // Sales Output Metric Section
        r++
        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Sales Metric", 7))
        sb.append(inlineStrCell("B$r", "Amount / Value", 7))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Total Invoices Issued", 8))
        sb.append(formulaCell("B$r", "'Sales Register'!B5", summary.invoiceCount.toDouble(), 4))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Total Quantity Sold (Kg)", 9))
        sb.append(formulaCell("B$r", "'Sales Register'!D5", summary.totalQtyKg, 5))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Total Taxable Value (₹)", 8))
        sb.append(formulaCell("B$r", "'Sales Register'!F5", summary.totalTaxable, 6))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Output IGST — RCM Freight (₹)", 30))
        sb.append(formulaCell("B$r", "'Sales Register'!G5", reconciliation.outputRcmIgst, 30))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Total CGST @ 2.5% (₹)", 21))
        sb.append(formulaCell("B$r", "'Sales Register'!H5", summary.totalCgst, 21))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="20" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Total SGST @ 2.5% (₹)", 22))
        sb.append(formulaCell("B$r", "'Sales Register'!I5", summary.totalSgst, 22))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Total Forward Sales GST @ 5% (₹)", 3))
        sb.append(formulaCell("B$r", "'Sales Register'!C5", summary.totalGst, 6))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "Grand Total Invoice Value (₹)", 3))
        sb.append(formulaCell("B$r", "'Sales Register'!J5", summary.grandTotal, 19))
        sb.append("""</row>"""); r += 2

        // ITC & GST LIABILITY RECONCILIATION MATRIX (matches user's attached Excel screenshot!)
        sb.append("""<row r="$r" ht="26" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "ITC & TAX RECONCILIATION", 25))
        sb.append(inlineStrCell("B$r", "IGST", 25))
        sb.append(inlineStrCell("C$r", "CGST", 25))
        sb.append(inlineStrCell("D$r", "SGST", 25))
        sb.append(inlineStrCell("E$r", "TOTAL", 25))
        sb.append("""</row>"""); r++

        val openRow = r
        sb.append("""<row r="$r" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "OPENING ITC", 3))
        sb.append(numCell("B$r", reconciliation.openingIgst, 6))
        sb.append(numCell("C$r", reconciliation.openingCgst, 6))
        sb.append(numCell("D$r", reconciliation.openingSgst, 6))
        sb.append(formulaCell("E$r", "SUM(B$r:D$r)", reconciliation.openingTotal, 6))
        sb.append("""</row>"""); r++

        val purchRow = r
        sb.append("""<row r="$r" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "ADD : INPUT TAX DURING MONTH (2B)", 26))
        if (purchaseCount > 0) {
            sb.append(formulaCell("B$r", "'Purchases 2B'!I$pTotalRow", reconciliation.purchaseIgst, 26))
            sb.append(formulaCell("C$r", "'Purchases 2B'!J$pTotalRow", reconciliation.purchaseCgst, 26))
            sb.append(formulaCell("D$r", "'Purchases 2B'!K$pTotalRow", reconciliation.purchaseSgst, 26))
        } else {
            sb.append(numCell("B$r", reconciliation.purchaseIgst, 26))
            sb.append(numCell("C$r", reconciliation.purchaseCgst, 26))
            sb.append(numCell("D$r", reconciliation.purchaseSgst, 26))
        }
        sb.append(formulaCell("E$r", "SUM(B$r:D$r)", reconciliation.purchaseTotal, 26))
        sb.append("""</row>"""); r++

        val rcmItcRow = r
        sb.append("""<row r="$r" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "ADD : RCM ITC (GTA FREIGHT — SL 0)", 29))
        sb.append(formulaCell("B$r", "'Sales Register'!G8", reconciliation.rcmIgst, 30))
        sb.append(numCell("C$r", 0.0, 30))
        sb.append(numCell("D$r", 0.0, 30))
        sb.append(formulaCell("E$r", "SUM(B$r:D$r)", reconciliation.rcmTotal, 30))
        sb.append("""</row>"""); r++

        val totItcRow = r
        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "TOTAL INPUT TAX CREDIT", 19))
        sb.append(formulaCell("B$r", "B$openRow+B$purchRow+B$rcmItcRow", reconciliation.totalItcIgst, 19))
        sb.append(formulaCell("C$r", "C$openRow+C$purchRow+C$rcmItcRow", reconciliation.totalItcCgst, 19))
        sb.append(formulaCell("D$r", "D$openRow+D$purchRow+D$rcmItcRow", reconciliation.totalItcSgst, 19))
        sb.append(formulaCell("E$r", "SUM(B$totItcRow:D$totItcRow)", reconciliation.totalItcAll, 19))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "OUTPUT TAX LIABILITY", 31))
        sb.append(formulaCell("B$r", "'Sales Register'!G5", reconciliation.outputTotalIgst, 31))
        sb.append(formulaCell("C$r", "'Sales Register'!H5", reconciliation.outputForwardCgst, 31))
        sb.append(formulaCell("D$r", "'Sales Register'!I5", reconciliation.outputForwardSgst, 31))
        sb.append(formulaCell("E$r", "SUM(B$r:D$r)", reconciliation.outputTotalAll, 31))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "RULE 88A SET-OFF (IGST → C/S)", 8))
        sb.append(numCell("B$r", reconciliation.igstUsedOnCgst + reconciliation.igstUsedOnSgst, 14))
        sb.append(numCell("C$r", reconciliation.igstUsedOnCgst, 14))
        sb.append(numCell("D$r", reconciliation.igstUsedOnSgst, 14))
        sb.append(numCell("E$r", reconciliation.igstUsedOnCgst + reconciliation.igstUsedOnSgst, 14))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "NET CASH PAYABLE (Incl. RCM Cash)", 31))
        sb.append(numCell("B$r", reconciliation.cashForwardIgst + reconciliation.cashRcmIgst, 31))
        sb.append(numCell("C$r", reconciliation.cashForwardCgst, 31))
        sb.append(numCell("D$r", reconciliation.cashForwardSgst, 31))
        sb.append(formulaCell("E$r", "SUM(B$r:D$r)", reconciliation.totalCashPayable, 31))
        sb.append("""</row>"""); r++

        sb.append("""<row r="$r" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$r", "ITC C/F FOR NEXT MONTH", 19))
        sb.append(numCell("B$r", reconciliation.closingItcIgst, 19))
        sb.append(numCell("C$r", reconciliation.closingItcCgst, 19))
        sb.append(numCell("D$r", reconciliation.closingItcSgst, 19))
        sb.append(formulaCell("E$r", "SUM(B$r:D$r)", reconciliation.closingItcTotal, 19))
        sb.append("""</row>""")

        sb.append("""</sheetData>""")
        sb.append("""<mergeCells count="2"><mergeCell ref="A1:E1"/><mergeCell ref="A2:E2"/></mergeCells>""")
        sb.append("""</worksheet>""")
        return sb.toString()
    }

    private fun purchasesSheetXml(
        monthKey: String,
        purchases: List<PurchaseItcEntry>,
        reconciliation: ItcReconciliation,
        profile: SellerProfile?,
    ): String {
        val monthTitle = GstCalculator.formatMonthTitle(monthKey)
        val seller = profile?.businessName?.ifBlank { "Rajesh Store" } ?: "Rajesh Store"
        val firstRow = 5
        val lastRow = (firstRow + purchases.size - 1).coerceAtLeast(firstRow)
        val totalRow = firstRow + purchases.size.coerceAtLeast(1)

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<cols>""")
        sb.append("""<col min="1" max="1" width="18" customWidth="1"/>""") // A: GSTIN
        sb.append("""<col min="2" max="2" width="28" customWidth="1"/>""") // B: Supplier Name
        sb.append("""<col min="3" max="3" width="18" customWidth="1"/>""") // C: Invoice number
        sb.append("""<col min="4" max="4" width="11" customWidth="1"/>""") // D: Invoice type
        sb.append("""<col min="5" max="5" width="13" customWidth="1"/>""") // E: Invoice Date
        sb.append("""<col min="6" max="6" width="14" customWidth="1"/>""") // F: Invoice Value
        sb.append("""<col min="7" max="7" width="14" customWidth="1"/>""") // G: Place of supply
        sb.append("""<col min="8" max="8" width="15" customWidth="1"/>""") // H: Taxable Value
        sb.append("""<col min="9" max="9" width="14" customWidth="1"/>""") // I: Integrated Tax
        sb.append("""<col min="10" max="10" width="14" customWidth="1"/>""") // J: Central Tax
        sb.append("""<col min="11" max="11" width="14" customWidth="1"/>""") // K: State/UT tax
        sb.append("""</cols>""")
        sb.append("""<sheetData>""")

        sb.append("""<row r="1" ht="26" customHeight="1">""")
        sb.append(inlineStrCell("A1", "GSTR-2B Inward Purchase ITC Register — $monthTitle", 1))
        for (c in listOf("B", "C", "D", "E", "F", "G", "H", "I", "J", "K")) sb.append(inlineStrCell("${c}1", "", 1))
        sb.append("""</row>""")

        sb.append("""<row r="2" ht="18" customHeight="1">""")
        sb.append(inlineStrCell("A2", "$seller · Input Tax Credit during month", 2))
        for (c in listOf("B", "C", "D", "E", "F", "G", "H", "I", "J", "K")) sb.append(inlineStrCell("${c}2", "", 2))
        sb.append("""</row>""")

        sb.append("""<row r="3" ht="8" customHeight="1"/>""")

        // Row 4: Exact headers matching user's GSTR-2B screenshot
        sb.append("""<row r="4" ht="26" customHeight="1">""")
        sb.append(inlineStrCell("A4", "GSTIN of supplier", 27))
        sb.append(inlineStrCell("B4", "Supplier Name", 27))
        sb.append(inlineStrCell("C4", "Invoice number", 27))
        sb.append(inlineStrCell("D4", "Invoice type", 27))
        sb.append(inlineStrCell("E4", "Invoice Date", 27))
        sb.append(inlineStrCell("F4", "Invoice Value", 27))
        sb.append(inlineStrCell("G4", "Place of supply", 27))
        sb.append(inlineStrCell("H4", "Taxable Value", 27))
        sb.append(inlineStrCell("I4", "Integrated Tax", 27))
        sb.append(inlineStrCell("J4", "Central Tax", 27))
        sb.append(inlineStrCell("K4", "State/UT tax", 27))
        sb.append("""</row>""")

        var invoiceValueSum = BigDecimal.ZERO
        if (purchases.isNotEmpty()) {
            purchases.forEachIndexed { idx, p ->
                val r = firstRow + idx
                val isOdd = idx % 2 == 1
                val sText = if (isOdd) 9 else 8
                val sCenter = if (isOdd) 11 else 10
                val sMoney = if (isOdd) 15 else 14
                invoiceValueSum += BigDecimal.valueOf(p.invoiceValue)

                sb.append("""<row r="$r" ht="20" customHeight="1">""")
                sb.append(inlineStrCell("A$r", p.supplierGstin, sText))
                sb.append(inlineStrCell("B$r", p.supplierName, sText))
                sb.append(inlineStrCell("C$r", p.invoiceNo, sText))
                sb.append(inlineStrCell("D$r", p.invoiceType.ifBlank { "Regular" }, sCenter))
                sb.append(inlineStrCell("E$r", GstCalculator.formatDisplayDate(p.invoiceDate), sCenter))
                sb.append(numCell("F$r", p.invoiceValue, sMoney))
                sb.append(inlineStrCell("G$r", p.placeOfSupply, sCenter))
                sb.append(numCell("H$r", p.taxableValue, sMoney))
                sb.append(numCell("I$r", p.igstAmount, sMoney))
                sb.append(numCell("J$r", p.cgstAmount, sMoney))
                sb.append(numCell("K$r", p.sgstAmount, sMoney))
                sb.append("""</row>""")
            }
        } else {
            sb.append("""<row r="$firstRow" ht="20" customHeight="1">""")
            sb.append(inlineStrCell("A$firstRow", "—", 10))
            sb.append(inlineStrCell("B$firstRow", "No purchase bills entered", 8))
            sb.append(numCell("F$firstRow", 0.0, 14))
            sb.append(numCell("H$firstRow", 0.0, 14))
            sb.append(numCell("I$firstRow", 0.0, 14))
            sb.append(numCell("J$firstRow", 0.0, 14))
            sb.append(numCell("K$firstRow", 0.0, 14))
            sb.append("""</row>""")
        }

        // Totals Row
        sb.append("""<row r="$totalRow" ht="24" customHeight="1">""")
        sb.append(inlineStrCell("A$totalRow", "", 3))
        sb.append(inlineStrCell("B$totalRow", "TOTAL", 3))
        sb.append(inlineStrCell("C$totalRow", "", 3))
        sb.append(inlineStrCell("D$totalRow", "", 3))
        sb.append(inlineStrCell("E$totalRow", "", 3))
        sb.append(formulaCell("F$totalRow", "SUM(F$firstRow:F$lastRow)", invoiceValueSum.setScale(2, RoundingMode.HALF_UP).toDouble(), 19))
        sb.append(inlineStrCell("G$totalRow", "", 3))
        sb.append(formulaCell("H$totalRow", "SUM(H$firstRow:H$lastRow)", reconciliation.purchaseTaxable, 19))
        sb.append(formulaCell("I$totalRow", "SUM(I$firstRow:I$lastRow)", reconciliation.purchaseIgst, 19))
        sb.append(formulaCell("J$totalRow", "SUM(J$firstRow:J$lastRow)", reconciliation.purchaseCgst, 19))
        sb.append(formulaCell("K$totalRow", "SUM(K$firstRow:K$lastRow)", reconciliation.purchaseSgst, 19))
        sb.append("""</row>""")

        sb.append("""</sheetData>""")
        sb.append("""<mergeCells count="2"><mergeCell ref="A1:K1"/><mergeCell ref="A2:K2"/></mergeCells>""")
        sb.append("""</worksheet>""")
        return sb.toString()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Sales Register" sheetId="1" r:id="rId1"/>
    <sheet name="GST Summary" sheetId="2" r:id="rId2"/>
    <sheet name="Purchases 2B" sheetId="3" r:id="rId3"/>
  </sheets>
  <calcPr calcId="191029" fullCalcOnLoad="1"/>
</workbook>"""

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="4">
    <numFmt numFmtId="164" formatCode="#,##0"/>
    <numFmt numFmtId="165" formatCode="#,##0.##&quot; Kg&quot;"/>
    <numFmt numFmtId="166" formatCode="#,##0.00"/>
    <numFmt numFmtId="167" formatCode="#,##0.##"/>
  </numFmts>
  <fonts count="11">
    <font><sz val="10"/><color rgb="FF181C19"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><sz val="10"/><color rgb="FFDCEADF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF5A3E0A"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF1B4332"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF1B4332"/><name val="Calibri"/></font>
    <font><b/><sz val="9"/><color rgb="FF7A5714"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0B3B66"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0B5D36"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFC62828"/><name val="Calibri"/></font>
  </fonts>
  <fills count="13">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1B4332"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFDF6E7"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF6F5EE"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE6F2EB"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFC25E2E"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFCE6D8"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF7DBC9"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFFE599"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD6F0E0"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1565C0"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE3F2FD"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="3">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFD5D0C3"/></left>
      <right style="thin"><color rgb="FFD5D0C3"/></right>
      <top style="thin"><color rgb="FFD5D0C3"/></top>
      <bottom style="thin"><color rgb="FFD5D0C3"/></bottom>
      <diagonal/>
    </border>
    <border>
      <left style="thin"><color rgb="FFC9A44C"/></left>
      <right style="thin"><color rgb="FFC9A44C"/></right>
      <top style="thin"><color rgb="FFC9A44C"/></top>
      <bottom style="thin"><color rgb="FFC9A44C"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="32">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="164" fontId="4" fillId="3" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="165" fontId="4" fillId="3" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="4" fillId="3" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="6" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="6" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="7" fillId="3" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="166" fontId="4" fillId="5" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="166" fontId="0" fillId="7" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="0" fillId="8" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="167" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="167" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="9" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="166" fontId="9" fillId="10" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="11" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="8" fillId="12" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="8" fillId="12" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="166" fontId="8" fillId="12" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="166" fontId="10" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun inlineStrCell(ref: String, value: String, style: Int): String =
        """<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>"""

    private fun numCell(ref: String, value: Double, style: Int): String =
        """<c r="$ref" s="$style"><v>${BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()}</v></c>"""

    private fun formulaCell(ref: String, formula: String, cachedValue: Double, style: Int): String =
        """<c r="$ref" s="$style"><f>${escapeXmlText(formula)}</f><v>${BigDecimal.valueOf(cachedValue).stripTrailingZeros().toPlainString()}</v></c>"""

    private fun addZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXmlText(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun fmtNum(value: Double, scale: Int): String =
        BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).toPlainString()
}

package com.example.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

object GstCalculator {
    private val CGST_RATE = BigDecimal("0.025")
    private val SGST_RATE = BigDecimal("0.025")
    private val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    fun calculateInvoice(qtyKg: Double, rate: Double): GstBreakdown {
        val qtyBd = BigDecimal.valueOf(qtyKg.coerceAtLeast(0.0)).setScale(3, RoundingMode.HALF_UP)
        val rateBd = BigDecimal.valueOf(rate.coerceAtLeast(0.0)).setScale(2, RoundingMode.HALF_UP)
        val taxableBd = qtyBd.multiply(rateBd).setScale(2, RoundingMode.HALF_UP)
        val cgstBd = taxableBd.multiply(CGST_RATE).setScale(2, RoundingMode.HALF_UP)
        val sgstBd = taxableBd.multiply(SGST_RATE).setScale(2, RoundingMode.HALF_UP)
        val totalGstBd = cgstBd.add(sgstBd).setScale(2, RoundingMode.HALF_UP)
        val totalBd = taxableBd.add(totalGstBd).setScale(2, RoundingMode.HALF_UP)

        return GstBreakdown(
            qtyKg = qtyBd.toDouble(),
            rate = rateBd.toDouble(),
            taxableAmount = taxableBd.toDouble(),
            cgstAmount = cgstBd.toDouble(),
            sgstAmount = sgstBd.toDouble(),
            totalGst = totalGstBd.toDouble(),
            totalAmount = totalBd.toDouble(),
        )
    }

    fun computeSummary(entries: List<SaleEntry>): MonthSummary {
        var totalQty = BigDecimal.ZERO
        var totalTaxable = BigDecimal.ZERO
        var totalCgst = BigDecimal.ZERO
        var totalSgst = BigDecimal.ZERO
        var totalAmount = BigDecimal.ZERO

        for (entry in entries) {
            totalQty = totalQty.add(BigDecimal.valueOf(entry.qtyKg))
            totalTaxable = totalTaxable.add(BigDecimal.valueOf(entry.taxableAmount))
            totalCgst = totalCgst.add(BigDecimal.valueOf(entry.cgstAmount))
            totalSgst = totalSgst.add(BigDecimal.valueOf(entry.sgstAmount))
            totalAmount = totalAmount.add(BigDecimal.valueOf(entry.totalAmount))
        }

        val totalGst = totalCgst.add(totalSgst).setScale(2, RoundingMode.HALF_UP)
        return MonthSummary(
            invoiceCount = entries.size,
            totalQtyKg = totalQty.setScale(3, RoundingMode.HALF_UP).toDouble(),
            totalTaxable = totalTaxable.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalCgst = totalCgst.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalSgst = totalSgst.setScale(2, RoundingMode.HALF_UP).toDouble(),
            totalGst = totalGst.toDouble(),
            grandTotal = totalAmount.setScale(2, RoundingMode.HALF_UP).toDouble(),
            firstBillNo = entries.firstOrNull()?.billNo.orEmpty(),
            lastBillNo = entries.lastOrNull()?.billNo.orEmpty(),
        )
    }

    fun formatInr(amount: Double, includeSymbol: Boolean = true): String {
        val formatter = NumberFormat.getNumberInstance(indiaLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = formatter.format(BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP))
        return if (includeSymbol) "₹$formatted" else formatted
    }

    fun formatInrSmart(amount: Double, includeSymbol: Boolean = true): String {
        val bd = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
        val hasPaise = bd.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0
        val formatter = NumberFormat.getNumberInstance(indiaLocale).apply {
            minimumFractionDigits = if (hasPaise) 2 else 0
            maximumFractionDigits = 2
        }
        val formatted = formatter.format(bd)
        return if (includeSymbol) "₹$formatted" else formatted
    }

    fun formatRateClean(rate: Double): String {
        val bd = BigDecimal.valueOf(rate).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        val hasDecimals = bd.scale() > 0
        val formatter = NumberFormat.getNumberInstance(indiaLocale).apply {
            minimumFractionDigits = if (hasDecimals) 2 else 0
            maximumFractionDigits = 2
        }
        return formatter.format(bd)
    }

    fun formatQty(qtyKg: Double): String {
        val bd = BigDecimal.valueOf(qtyKg).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
        val scale = bd.scale().coerceIn(0, 3)
        val formatter = NumberFormat.getNumberInstance(indiaLocale).apply {
            minimumFractionDigits = scale
            maximumFractionDigits = 3
        }
        return formatter.format(bd)
    }

    fun formatQtyWithUnit(qtyKg: Double): String = "${formatQty(qtyKg)} Kg"

    fun currentMonthKey(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", year, month)
    }

    fun currentIsoDate(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    fun defaultDateForMonth(monthKey: String): String {
        val today = currentIsoDate()
        return if (today.startsWith(monthKey)) today else "$monthKey-01"
    }

    fun shiftMonth(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return currentMonthKey()
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    private val monthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )

    private val shortMonthNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )

    private val sheetMonthTitles = listOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUNE",
        "JULY", "AUG", "SEPT", "OCT", "NOV", "DEC",
    )

    fun formatMonthTitle(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val name = monthNames.getOrElse(monthIdx) { monthKey }
        return "$name $year"
    }

    fun formatSheetHeaderTitle(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return "SALE FOR $monthKey"
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val name = sheetMonthTitles.getOrElse(monthIdx) { monthKey }
        return "SALE FOR THE $name- $year"
    }

    fun formatMonthShortFileSlug(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return monthKey
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val name = shortMonthNames.getOrElse(monthIdx) { monthKey }
        return "${name}_$year"
    }

    fun formatFinancialYear(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return ""
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
        return if (month >= 4) {
            "FY $year-${((year + 1) % 100).toString().padStart(2, '0')}"
        } else {
            "FY ${year - 1}-${(year % 100).toString().padStart(2, '0')}"
        }
    }

    fun formatDisplayDate(isoDate: String): String {
        val parts = isoDate.split("-")
        if (parts.size != 3) return isoDate
        val day = parts[2].toIntOrNull() ?: return isoDate
        val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
        val shortMonth = shortMonthNames.getOrElse(monthIdx) { parts[1] }
        val shortYear = parts[0].takeLast(2)
        return "$day-$shortMonth-$shortYear"
    }

    /** Short day-month format (e.g. "1-Sep") so 6 columns fit comfortably on a phone screen. */
    fun formatCompactDate(isoDate: String): String {
        val parts = isoDate.split("-")
        if (parts.size != 3) return isoDate
        val day = parts[2].toIntOrNull() ?: return isoDate
        val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
        val shortMonth = shortMonthNames.getOrElse(monthIdx) { parts[1] }
        return "$day-$shortMonth"
    }

    /** Compact bill number for tight mobile screen display while preserving full value in exports. */
    fun formatCompactBillNo(billNo: String): String {
        val trimmed = billNo.trim()
        return if (trimmed.length > 10 && trimmed.contains('/')) {
            trimmed.substringAfterLast('/').let { last ->
                val prefix = trimmed.substringBefore('/').take(2)
                if (prefix.isNotEmpty()) "$prefix/$last" else last
            }
        } else {
            trimmed
        }
    }

    private fun bd(value: Double): BigDecimal =
        BigDecimal.valueOf(value.coerceAtLeast(0.0)).setScale(2, RoundingMode.HALF_UP)

    /**
     * Calculates Indian GST ITC Reconciliation following:
     * - Sections 49 / 49A / 49B & Rule 88A optimal utilization order:
     *   1. IGST ITC -> IGST output first.
     *   2. Remaining IGST ITC -> CGST / SGST output optimally to minimize cash outflow
     *      (prioritizing whichever head has a shortfall after its own ITC).
     *   3. CGST ITC -> CGST output, then IGST output (NEVER SGST).
     *   4. SGST ITC -> SGST output, then IGST output (NEVER CGST).
     * - Section 9(3) & 49(4): RCM liability (Sl No 0 GTA freight @ 5% IGST) MUST be paid in CASH;
     *   its eligible ITC is tracked in a separate row and added to total available ITC.
     */
    fun computeItcReconciliation(
        monthSummary: MonthSummary,
        itcRecord: ItcMonthRecord?,
        purchases: List<PurchaseItcEntry>,
    ): ItcReconciliation {
        val openIgst = bd(itcRecord?.openingIgst ?: 0.0)
        val openCgst = bd(itcRecord?.openingCgst ?: 0.0)
        val openSgst = bd(itcRecord?.openingSgst ?: 0.0)
        val openTotal = openIgst + openCgst + openSgst

        var pTaxable = BigDecimal.ZERO
        var pIgst = BigDecimal.ZERO
        var pCgst = BigDecimal.ZERO
        var pSgst = BigDecimal.ZERO
        for (p in purchases) {
            pTaxable += bd(p.taxableValue)
            pIgst += bd(p.igstAmount)
            pCgst += bd(p.cgstAmount)
            pSgst += bd(p.sgstAmount)
        }
        val pTotal = pIgst + pCgst + pSgst

        val rcmTaxable = bd(itcRecord?.rcmTaxableAmount ?: 0.0)
        val rcmIgst = bd(itcRecord?.rcmIgstAmount ?: 0.0)

        // Normal ITC pool eligible to offset forward output tax liability.
        // RCM ITC is NOT used for normal output tax liability; it is kept separate and carried forward.
        val normalItcIgst = openIgst + pIgst
        val availCgst = openCgst + pCgst
        val availSgst = openSgst + pSgst
        val availIgst = normalItcIgst + rcmIgst
        val availTotal = availIgst + availCgst + availSgst

        val outFwdIgst = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        val outFwdCgst = bd(monthSummary.totalCgst)
        val outFwdSgst = bd(monthSummary.totalSgst)
        val outTotalIgst = outFwdIgst + rcmIgst
        val outTotalAll = outFwdCgst + outFwdSgst + outTotalIgst

        // Step 1: Normal IGST ITC -> Forward IGST Output (RCM ITC excluded)
        var remItcIgst = normalItcIgst
        var remOutIgst = outFwdIgst
        var remOutCgst = outFwdCgst
        var remOutSgst = outFwdSgst

        val igstOnIgst = remItcIgst.min(remOutIgst)
        remItcIgst -= igstOnIgst
        remOutIgst -= igstOnIgst

        // Step 2: Optimal Rule 88A split of remaining normal IGST ITC to minimize cash outflow
        // First cover any shortfall of CGST & SGST beyond their own ITC
        val cgstShortfall = (remOutCgst - availCgst).max(BigDecimal.ZERO)
        val sgstShortfall = (remOutSgst - availSgst).max(BigDecimal.ZERO)

        val igstCoverCgstFirst = remItcIgst.min(cgstShortfall)
        remItcIgst -= igstCoverCgstFirst
        remOutCgst -= igstCoverCgstFirst

        val igstCoverSgstFirst = remItcIgst.min(sgstShortfall)
        remItcIgst -= igstCoverSgstFirst
        remOutSgst -= igstCoverSgstFirst

        // Apply any still-remaining normal IGST ITC to CGST, then SGST (saves CGST/SGST credit)
        val igstExtraCgst = remItcIgst.min(remOutCgst)
        remItcIgst -= igstExtraCgst
        remOutCgst -= igstExtraCgst

        val igstExtraSgst = remItcIgst.min(remOutSgst)
        remItcIgst -= igstExtraSgst
        remOutSgst -= igstExtraSgst

        val igstOnCgst = igstCoverCgstFirst + igstExtraCgst
        val igstOnSgst = igstCoverSgstFirst + igstExtraSgst

        // Step 3: CGST ITC -> CGST output, then remaining IGST output (never SGST)
        var remItcCgst = availCgst
        val cgstOnCgst = remItcCgst.min(remOutCgst)
        remItcCgst -= cgstOnCgst
        remOutCgst -= cgstOnCgst

        val cgstOnIgst = remItcCgst.min(remOutIgst)
        remItcCgst -= cgstOnIgst
        remOutIgst -= cgstOnIgst

        // Step 4: SGST ITC -> SGST output, then remaining IGST output (never CGST)
        var remItcSgst = availSgst
        val sgstOnSgst = remItcSgst.min(remOutSgst)
        remItcSgst -= sgstOnSgst
        remOutSgst -= sgstOnSgst

        val sgstOnIgst = remItcSgst.min(remOutIgst)
        remItcSgst -= sgstOnIgst
        remOutIgst -= sgstOnIgst

        // Add untouched RCM ITC back into closing IGST ITC carry-forward
        val closingIgstWithRcm = remItcIgst + rcmIgst

        val cashFwdIgst = remOutIgst
        val cashFwdCgst = remOutCgst
        val cashFwdSgst = remOutSgst
        val totalCashPayable = cashFwdIgst + cashFwdCgst + cashFwdSgst + rcmIgst
        val closingTotal = closingIgstWithRcm + remItcCgst + remItcSgst

        return ItcReconciliation(
            openingIgst = openIgst.toDouble(),
            openingCgst = openCgst.toDouble(),
            openingSgst = openSgst.toDouble(),
            openingTotal = openTotal.toDouble(),
            purchaseTaxable = pTaxable.toDouble(),
            purchaseIgst = pIgst.toDouble(),
            purchaseCgst = pCgst.toDouble(),
            purchaseSgst = pSgst.toDouble(),
            purchaseTotal = pTotal.toDouble(),
            rcmTaxable = rcmTaxable.toDouble(),
            rcmIgst = rcmIgst.toDouble(),
            rcmTotal = rcmIgst.toDouble(),
            totalItcIgst = availIgst.toDouble(),
            totalItcCgst = availCgst.toDouble(),
            totalItcSgst = availSgst.toDouble(),
            totalItcAll = availTotal.toDouble(),
            outputForwardIgst = outFwdIgst.toDouble(),
            outputForwardCgst = outFwdCgst.toDouble(),
            outputForwardSgst = outFwdSgst.toDouble(),
            outputRcmIgst = rcmIgst.toDouble(),
            outputTotalIgst = outTotalIgst.toDouble(),
            outputTotalAll = outTotalAll.toDouble(),
            igstUsedOnIgst = igstOnIgst.toDouble(),
            igstUsedOnCgst = igstOnCgst.toDouble(),
            igstUsedOnSgst = igstOnSgst.toDouble(),
            cgstUsedOnCgst = cgstOnCgst.toDouble(),
            cgstUsedOnIgst = cgstOnIgst.toDouble(),
            sgstUsedOnSgst = sgstOnSgst.toDouble(),
            sgstUsedOnIgst = sgstOnIgst.toDouble(),
            cashForwardIgst = cashFwdIgst.toDouble(),
            cashForwardCgst = cashFwdCgst.toDouble(),
            cashForwardSgst = cashFwdSgst.toDouble(),
            cashRcmIgst = rcmIgst.toDouble(),
            totalCashPayable = totalCashPayable.toDouble(),
            closingItcIgst = closingIgstWithRcm.toDouble(),
            closingItcCgst = remItcCgst.toDouble(),
            closingItcSgst = remItcSgst.toDouble(),
            closingItcTotal = closingTotal.toDouble(),
        )
    }

    fun calculateRcmIgst(taxableFreight: Double, ratePercent: Double = 5.0): Double {
        return BigDecimal.valueOf(taxableFreight.coerceAtLeast(0.0))
            .multiply(BigDecimal.valueOf(ratePercent))
            .divide(BigDecimal("100"), 2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun isoDateToUtcMillis(isoDate: String): Long {
        val parts = isoDate.split("-")
        if (parts.size != 3) return System.currentTimeMillis()
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, parts[0].toIntOrNull() ?: 2026)
            set(Calendar.MONTH, (parts[1].toIntOrNull() ?: 1) - 1)
            set(Calendar.DAY_OF_MONTH, parts[2].toIntOrNull() ?: 1)
        }
        return cal.timeInMillis
    }

    fun utcMillisToIsoDate(millis: Long): String {
        val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = millis
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun suggestNextBillNo(existingEntries: List<SaleEntry>, prefix: String): String {
        val cleanPrefix = prefix.ifBlank { "RS/26-27/" }
        var maxNum = 0
        var padWidth = 3
        var detectedPrefix = cleanPrefix
        val trailingDigits = Regex("^(.*?)(\\d+)$")
        for (entry in existingEntries) {
            val match = trailingDigits.find(entry.billNo.trim())
            if (match != null) {
                val pfx = match.groupValues[1]
                val digits = match.groupValues[2]
                val num = digits.toIntOrNull() ?: continue
                if (num >= maxNum) {
                    maxNum = num
                    padWidth = digits.length.coerceIn(1, 6)
                    if (pfx.isNotEmpty()) detectedPrefix = pfx
                }
            }
        }
        val nextNum = maxNum + 1
        return "$detectedPrefix${nextNum.toString().padStart(padWidth, '0')}"
    }
}

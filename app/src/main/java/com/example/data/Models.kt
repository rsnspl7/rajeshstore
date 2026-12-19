package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SellerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "",
    val gstin: String = "",
    val address: String = "",
    val defaultRate: Double = 0.0,
    val billPrefix: String = "RS/26-27/",
    val hsnCode: String = "0902",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SaleEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "",
    val date: String = "",
    val billNo: String = "",
    val buyerName: String = "",
    val qtyKg: Double = 0.0,
    val rate: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ItcMonthRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "",
    val openingIgst: Double = 0.0,
    val openingCgst: Double = 0.0,
    val openingSgst: Double = 0.0,
    val rcmDate: String = "",
    val rcmBillNo: String = "RCM-GTA",
    val rcmSupplierName: String = "Freight Service (GTA)",
    val rcmTaxableAmount: Double = 0.0,
    val rcmIgstAmount: Double = 0.0,
    val rcmNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PurchaseItcEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthKey: String = "",
    val supplierGstin: String = "",
    val supplierName: String = "",
    val invoiceNo: String = "",
    val invoiceDate: String = "",
    val invoiceType: String = "Regular",
    val placeOfSupply: String = "Jharkhand",
    val taxableValue: Double = 0.0,
    val igstAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val invoiceValue: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class GstBreakdown(
    val qtyKg: Double,
    val rate: Double,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val totalGst: Double,
    val totalAmount: Double,
)

data class MonthSummary(
    val invoiceCount: Int = 0,
    val totalQtyKg: Double = 0.0,
    val totalTaxable: Double = 0.0,
    val totalCgst: Double = 0.0,
    val totalSgst: Double = 0.0,
    val totalGst: Double = 0.0,
    val grandTotal: Double = 0.0,
    val firstBillNo: String = "",
    val lastBillNo: String = "",
)

/**
 * Full monthly ITC & GST Liability reconciliation strictly following
 * Indian GST Section 49 / 49A / 49B, Rule 88A optimal set-off order,
 * and Section 9(3) / 49(4) RCM (GTA 5% freight) cash payment rules.
 */
data class ItcReconciliation(
    // Opening ITC (brought forward)
    val openingIgst: Double = 0.0,
    val openingCgst: Double = 0.0,
    val openingSgst: Double = 0.0,
    val openingTotal: Double = 0.0,

    // Regular Input Tax during month (GSTR-2B purchases)
    val purchaseTaxable: Double = 0.0,
    val purchaseIgst: Double = 0.0,
    val purchaseCgst: Double = 0.0,
    val purchaseSgst: Double = 0.0,
    val purchaseTotal: Double = 0.0,

    // Separate row: RCM ITC on GTA freight service (Sl No 0)
    val rcmTaxable: Double = 0.0,
    val rcmIgst: Double = 0.0,
    val rcmTotal: Double = 0.0,

    // Total Available ITC = Opening + Purchases + RCM ITC
    val totalItcIgst: Double = 0.0,
    val totalItcCgst: Double = 0.0,
    val totalItcSgst: Double = 0.0,
    val totalItcAll: Double = 0.0,

    // Output Tax Liability (Forward-charge sales CGST/SGST + RCM IGST)
    val outputForwardIgst: Double = 0.0,
    val outputForwardCgst: Double = 0.0,
    val outputForwardSgst: Double = 0.0,
    val outputRcmIgst: Double = 0.0,
    val outputTotalIgst: Double = 0.0,
    val outputTotalAll: Double = 0.0,

    // Rule 88A optimal ITC utilization against Forward-charge output tax
    val igstUsedOnIgst: Double = 0.0,
    val igstUsedOnCgst: Double = 0.0,
    val igstUsedOnSgst: Double = 0.0,
    val cgstUsedOnCgst: Double = 0.0,
    val cgstUsedOnIgst: Double = 0.0,
    val sgstUsedOnSgst: Double = 0.0,
    val sgstUsedOnIgst: Double = 0.0,

    // Net Cash Payable (Forward Charge shortfall + mandatory RCM Cash)
    val cashForwardIgst: Double = 0.0,
    val cashForwardCgst: Double = 0.0,
    val cashForwardSgst: Double = 0.0,
    val cashRcmIgst: Double = 0.0,
    val totalCashPayable: Double = 0.0,

    // Closing ITC carried forward (C/F) to next month
    val closingItcIgst: Double = 0.0,
    val closingItcCgst: Double = 0.0,
    val closingItcSgst: Double = 0.0,
    val closingItcTotal: Double = 0.0,
) {
    /** Positive means net cash payable, negative means net ITC credit surplus carried forward. */
    val netPositionBalance: Double
        get() = totalCashPayable - closingItcTotal
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

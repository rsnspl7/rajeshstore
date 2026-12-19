package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SalesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your GST sales register.")
    }

    fun observeSellerProfile(userId: String): Flow<SellerProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val docRef = db.collection("users").document(userId)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            SellerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeSalesForMonth(userId: String, monthKey: String): Flow<List<SaleEntry>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val collectionRef = db.collection("users").document(userId).collection("sales")
        val path = collectionRef.path
        emitAll(
            collectionRef
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SaleEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(compareBy<SaleEntry> { it.date }.thenBy { it.billNo })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addSale(
        date: String,
        billNo: String,
        buyerName: String,
        qtyKg: Double,
        rate: Double,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales"
        return try {
            val uid = requireUserId()
            val cleanDate = date.trim()
            val monthKey = cleanDate.take(7)
            val cleanBillNo = billNo.trim()
            val cleanBuyer = buyerName.trim()

            require(DATE_REGEX.matches(cleanDate)) { "Enter a valid date (YYYY-MM-DD)." }
            require(MONTH_REGEX.matches(monthKey)) { "Invalid reporting month." }
            require(cleanBillNo.isNotEmpty() && cleanBillNo.length <= 40) { "Bill no must be 1–40 characters." }
            require(cleanBuyer.length <= 100) { "Party name must be under 100 characters." }
            require(qtyKg > 0.0 && qtyKg <= 1_000_000.0) { "Quantity must be greater than 0 kg." }
            require(rate > 0.0 && rate <= 1_000_000.0) { "Rate must be greater than ₹0." }

            val breakdown = GstCalculator.calculateInvoice(qtyKg, rate)
            val docRef = db.collection("users").document(uid).collection("sales").document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "monthKey" to monthKey,
                "date" to cleanDate,
                "billNo" to cleanBillNo,
                "qtyKg" to breakdown.qtyKg,
                "rate" to breakdown.rate,
                "taxableAmount" to breakdown.taxableAmount,
                "cgstAmount" to breakdown.cgstAmount,
                "sgstAmount" to breakdown.sgstAmount,
                "totalAmount" to breakdown.totalAmount,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanBuyer.isNotEmpty()) {
                payload["buyerName"] = cleanBuyer
            }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSale(
        saleId: String,
        date: String,
        billNo: String,
        buyerName: String,
        qtyKg: Double,
        rate: Double,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales/$saleId"
        return try {
            val uid = requireUserId()
            require(saleId.isNotBlank()) { "Invoice ID is missing." }
            val cleanDate = date.trim()
            val monthKey = cleanDate.take(7)
            val cleanBillNo = billNo.trim()
            val cleanBuyer = buyerName.trim()

            require(DATE_REGEX.matches(cleanDate)) { "Enter a valid date (YYYY-MM-DD)." }
            require(MONTH_REGEX.matches(monthKey)) { "Invalid reporting month." }
            require(cleanBillNo.isNotEmpty() && cleanBillNo.length <= 40) { "Bill no must be 1–40 characters." }
            require(cleanBuyer.length <= 100) { "Party name must be under 100 characters." }
            require(qtyKg > 0.0 && qtyKg <= 1_000_000.0) { "Quantity must be greater than 0 kg." }
            require(rate > 0.0 && rate <= 1_000_000.0) { "Rate must be greater than ₹0." }

            val breakdown = GstCalculator.calculateInvoice(qtyKg, rate)
            val docRef = db.collection("users").document(uid).collection("sales").document(saleId)
            docPath = docRef.path

            val updates = mapOf<String, Any>(
                "monthKey" to monthKey,
                "date" to cleanDate,
                "billNo" to cleanBillNo,
                "buyerName" to cleanBuyer,
                "qtyKg" to breakdown.qtyKg,
                "rate" to breakdown.rate,
                "taxableAmount" to breakdown.taxableAmount,
                "cgstAmount" to breakdown.cgstAmount,
                "sgstAmount" to breakdown.sgstAmount,
                "totalAmount" to breakdown.totalAmount,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSale(saleId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales/$saleId"
        return try {
            val uid = requireUserId()
            require(saleId.isNotBlank()) { "Invoice ID is missing." }
            val docRef = db.collection("users").document(uid).collection("sales").document(saleId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSellerProfile(
        existingProfile: SellerProfile?,
        businessName: String,
        gstin: String,
        address: String,
        defaultRate: Double,
        billPrefix: String,
        hsnCode: String = "0902",
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = businessName.trim()
            val cleanGstin = gstin.trim().uppercase()
            val cleanAddress = address.trim()
            val cleanPrefix = billPrefix.trim()
            val cleanHsn = hsnCode.trim().ifEmpty { "0902" }

            require(cleanName.isNotEmpty() && cleanName.length <= 120) { "Business name must be 1–120 characters." }
            require(cleanGstin.length <= 15) { "GSTIN must be at most 15 characters." }
            require(cleanAddress.length <= 200) { "Address must be under 200 characters." }
            require(defaultRate in 0.0..100_000.0) { "Default rate must be between ₹0 and ₹1,00,000." }
            require(cleanPrefix.length <= 20) { "Bill prefix must be under 20 characters." }
            require(cleanHsn.length <= 16) { "HSN code must be under 16 characters." }

            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            if (existingProfile == null) {
                val payload = linkedMapOf<String, Any>(
                    "userId" to uid,
                    "businessName" to cleanName,
                    "gstin" to cleanGstin,
                    "address" to cleanAddress,
                    "defaultRate" to defaultRate,
                    "billPrefix" to cleanPrefix,
                    "hsnCode" to cleanHsn,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf<String, Any>(
                    "businessName" to cleanName,
                    "gstin" to cleanGstin,
                    "address" to cleanAddress,
                    "defaultRate" to defaultRate,
                    "billPrefix" to cleanPrefix,
                    "hsnCode" to cleanHsn,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingProfile == null) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeItcMonth(userId: String, monthKey: String): Flow<ItcMonthRecord?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val docRef = db.collection("users").document(userId).collection("itcMonths").document(monthKey)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ItcMonthRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveItcMonth(
        monthKey: String,
        openingIgst: Double,
        openingCgst: Double,
        openingSgst: Double,
        rcmDate: String,
        rcmBillNo: String,
        rcmSupplierName: String,
        rcmTaxableAmount: Double,
        rcmIgstAmount: Double,
        rcmNotes: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/itcMonths/$monthKey"
        return try {
            val uid = requireUserId()
            require(MONTH_REGEX.matches(monthKey)) { "Invalid reporting month." }
            require(openingIgst >= 0.0 && openingCgst >= 0.0 && openingSgst >= 0.0) {
                "Opening ITC values cannot be negative."
            }
            require(rcmTaxableAmount >= 0.0 && rcmIgstAmount >= 0.0) {
                "RCM freight amounts cannot be negative."
            }
            val docRef = db.collection("users").document(uid).collection("itcMonths").document(monthKey)
            docPath = docRef.path
            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "monthKey" to monthKey,
                "openingIgst" to openingIgst,
                "openingCgst" to openingCgst,
                "openingSgst" to openingSgst,
                "rcmDate" to rcmDate.trim().take(10),
                "rcmBillNo" to rcmBillNo.trim().take(40),
                "rcmSupplierName" to rcmSupplierName.trim().take(100),
                "rcmTaxableAmount" to rcmTaxableAmount,
                "rcmIgstAmount" to rcmIgstAmount,
                "rcmNotes" to rcmNotes.trim().take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observePurchasesForMonth(userId: String, monthKey: String): Flow<List<PurchaseItcEntry>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val collectionRef = db.collection("users").document(userId).collection("purchases")
        val path = collectionRef.path
        emitAll(
            collectionRef
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PurchaseItcEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(compareBy<PurchaseItcEntry> { it.invoiceDate }.thenBy { it.supplierName })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePurchase(
        existingId: String?,
        monthKey: String,
        supplierGstin: String,
        supplierName: String,
        invoiceNo: String,
        invoiceDate: String,
        invoiceType: String,
        placeOfSupply: String,
        taxableValue: Double,
        igstAmount: Double,
        cgstAmount: Double,
        sgstAmount: Double,
        invoiceValue: Double,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/purchases"
        return try {
            val uid = requireUserId()
            val cleanDate = invoiceDate.trim()
            val cleanMonth = cleanDate.take(7)
            val cleanSupplier = supplierName.trim()
            val cleanInvNo = invoiceNo.trim()
            val cleanGstin = supplierGstin.trim().uppercase()

            require(DATE_REGEX.matches(cleanDate)) { "Enter a valid invoice date (YYYY-MM-DD)." }
            require(MONTH_REGEX.matches(cleanMonth)) { "Invalid reporting month." }
            require(cleanSupplier.isNotEmpty() && cleanSupplier.length <= 120) { "Enter supplier name." }
            require(cleanInvNo.isNotEmpty() && cleanInvNo.length <= 40) { "Enter invoice number." }
            require(cleanGstin.length <= 15) { "GSTIN must be at most 15 characters." }
            require(taxableValue >= 0.0 && igstAmount >= 0.0 && cgstAmount >= 0.0 && sgstAmount >= 0.0) {
                "Amounts cannot be negative."
            }

            val colRef = db.collection("users").document(uid).collection("purchases")
            val docRef = if (existingId.isNullOrBlank()) colRef.document() else colRef.document(existingId)
            docPath = docRef.path

            val resolvedInvoiceValue = if (invoiceValue > 0.0) invoiceValue else (taxableValue + igstAmount + cgstAmount + sgstAmount)

            val payload = linkedMapOf<String, Any>(
                "userId" to uid,
                "monthKey" to cleanMonth,
                "supplierGstin" to cleanGstin,
                "supplierName" to cleanSupplier,
                "invoiceNo" to cleanInvNo,
                "invoiceDate" to cleanDate,
                "invoiceType" to invoiceType.trim().ifEmpty { "Regular" }.take(30),
                "placeOfSupply" to placeOfSupply.trim().ifEmpty { "Jharkhand" }.take(50),
                "taxableValue" to taxableValue,
                "igstAmount" to igstAmount,
                "cgstAmount" to cgstAmount,
                "sgstAmount" to sgstAmount,
                "invoiceValue" to resolvedInvoiceValue,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePurchase(purchaseId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/purchases/$purchaseId"
        return try {
            val uid = requireUserId()
            require(purchaseId.isNotBlank()) { "Purchase ID missing." }
            val docRef = db.collection("users").document(uid).collection("purchases").document(purchaseId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val MONTH_REGEX = Regex("^\\d{4}-(0[1-9]|1[0-2])$")
        val DATE_REGEX = Regex("^\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$")
    }
}

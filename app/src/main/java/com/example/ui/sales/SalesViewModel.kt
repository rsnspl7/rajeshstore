package com.example.ui.sales

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GstCalculator
import com.example.data.ItcMonthRecord
import com.example.data.ItcReconciliation
import com.example.data.MonthSummary
import com.example.data.PurchaseItcEntry
import com.example.data.SaleEntry
import com.example.data.SalesRepository
import com.example.data.SellerProfile
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RegisterViewMode { TABLE, CARDS }

@OptIn(ExperimentalCoroutinesApi::class)
class SalesViewModel(
    private val repository: SalesRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _selectedMonthKey = MutableStateFlow(GstCalculator.currentMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _viewMode = MutableStateFlow(RegisterViewMode.TABLE)
    val viewMode: StateFlow<RegisterViewMode> = _viewMode.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _retryTrigger = MutableStateFlow(0)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val sellerProfile: StateFlow<SellerProfile?> = _retryTrigger
        .flatMapLatest {
            repository.observeSellerProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Unable to observe seller profile", firestoreError ?: error)
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )

    val salesState: StateFlow<UiState<List<SaleEntry>>> =
        combine(_selectedMonthKey, _retryTrigger) { monthKey, _ -> monthKey }
            .flatMapLatest { monthKey ->
                repository.observeSalesForMonth(currentUserId, monthKey)
                    .map<List<SaleEntry>, UiState<List<SaleEntry>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing sales for $monthKey", rootError)
                        emit(UiState.Error(rootError.message ?: "Unable to load sales register."))
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val itcMonthRecord: StateFlow<ItcMonthRecord?> =
        combine(_selectedMonthKey, _retryTrigger) { monthKey, _ -> monthKey }
            .flatMapLatest { monthKey ->
                repository.observeItcMonth(currentUserId, monthKey)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing ITC record for $monthKey", firestoreError ?: error)
                        emit(null)
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null,
            )

    val purchases: StateFlow<List<PurchaseItcEntry>> =
        combine(_selectedMonthKey, _retryTrigger) { monthKey, _ -> monthKey }
            .flatMapLatest { monthKey ->
                repository.observePurchasesForMonth(currentUserId, monthKey)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing purchases for $monthKey", firestoreError ?: error)
                        emit(emptyList())
                    }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    val filteredSales: StateFlow<List<SaleEntry>> =
        combine(salesState, _searchQuery) { state, query ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            val q = query.trim().lowercase()
            if (q.isEmpty()) {
                list
            } else {
                list.filter { entry ->
                    entry.billNo.lowercase().contains(q) ||
                        entry.buyerName.lowercase().contains(q) ||
                        GstCalculator.formatDisplayDate(entry.date).contains(q)
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    val monthSummary: StateFlow<MonthSummary> = salesState
        .map { state ->
            val entries = (state as? UiState.Success)?.data.orEmpty()
            GstCalculator.computeSummary(entries)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = MonthSummary(),
        )

    val itcReconciliation: StateFlow<ItcReconciliation> =
        combine(monthSummary, itcMonthRecord, purchases) { summary, itcRec, purchaseList ->
            GstCalculator.computeItcReconciliation(summary, itcRec, purchaseList)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ItcReconciliation(),
        )

    fun shiftMonth(delta: Int) {
        _selectedMonthKey.value = GstCalculator.shiftMonth(_selectedMonthKey.value, delta)
    }

    fun jumpToCurrentMonth() {
        _selectedMonthKey.value = GstCalculator.currentMonthKey()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleViewMode() {
        _viewMode.value = if (_viewMode.value == RegisterViewMode.TABLE) {
            RegisterViewMode.CARDS
        } else {
            RegisterViewMode.TABLE
        }
    }

    fun retry() {
        _retryTrigger.value += 1
    }

    fun suggestNextBillNo(): String {
        val currentEntries = (salesState.value as? UiState.Success)?.data.orEmpty()
        val prefix = sellerProfile.value?.billPrefix ?: "RS/26-27/"
        return GstCalculator.suggestNextBillNo(currentEntries, prefix)
    }

    /** Always defaults to today's date when working in the current month (editable via date picker). */
    fun defaultDateForNewEntry(): String {
        return GstCalculator.defaultDateForMonth(_selectedMonthKey.value)
    }

    fun saveSale(
        existingId: String?,
        date: String,
        billNo: String,
        buyerName: String,
        qtyKg: Double,
        rate: Double,
        onComplete: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (existingId == null) {
                repository.addSale(date, billNo, buyerName, qtyKg, rate)
            } else {
                repository.updateSale(existingId, date, billNo, buyerName, qtyKg, rate)
            }
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val savedMonth = date.trim().take(7)
                    if (savedMonth.matches(Regex("^\\d{4}-(0[1-9]|1[0-2])$")) && savedMonth != _selectedMonthKey.value) {
                        _selectedMonthKey.value = savedMonth
                    }
                    _snackbarEvents.tryEmit(
                        if (existingId == null) "Invoice $billNo added." else "Invoice $billNo updated."
                    )
                    onComplete(true, null)
                },
                onFailure = { error ->
                    val msg = error.message ?: "Failed to save invoice."
                    onComplete(false, msg)
                },
            )
        }
    }

    fun deleteSale(entry: SaleEntry, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteSale(entry.id)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Invoice ${entry.billNo} deleted.")
                    onComplete(true)
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.message ?: "Unable to delete invoice.")
                    onComplete(false)
                },
            )
        }
    }

    fun saveItcAndRcm(
        openingIgst: Double,
        openingCgst: Double,
        openingSgst: Double,
        rcmDate: String,
        rcmBillNo: String,
        rcmSupplierName: String,
        rcmTaxableAmount: Double,
        rcmIgstAmount: Double,
        rcmNotes: String,
        onComplete: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveItcMonth(
                monthKey = _selectedMonthKey.value,
                openingIgst = openingIgst,
                openingCgst = openingCgst,
                openingSgst = openingSgst,
                rcmDate = rcmDate,
                rcmBillNo = rcmBillNo,
                rcmSupplierName = rcmSupplierName,
                rcmTaxableAmount = rcmTaxableAmount,
                rcmIgstAmount = rcmIgstAmount,
                rcmNotes = rcmNotes,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("ITC & RCM updated.")
                    onComplete(true, null)
                },
                onFailure = { error ->
                    onComplete(false, error.message ?: "Failed to save ITC details.")
                },
            )
        }
    }

    fun saveOpeningItc(
        openingCgst: Double,
        openingSgst: Double,
        openingIgst: Double,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val current = itcMonthRecord.value
        saveItcAndRcm(
            openingIgst = openingIgst.coerceAtLeast(0.0),
            openingCgst = openingCgst.coerceAtLeast(0.0),
            openingSgst = openingSgst.coerceAtLeast(0.0),
            rcmDate = current?.rcmDate.orEmpty(),
            rcmBillNo = current?.rcmBillNo.orEmpty(),
            rcmSupplierName = current?.rcmSupplierName.orEmpty(),
            rcmTaxableAmount = current?.rcmTaxableAmount ?: 0.0,
            rcmIgstAmount = current?.rcmIgstAmount ?: 0.0,
            rcmNotes = current?.rcmNotes.orEmpty(),
            onComplete = onComplete,
        )
    }

    fun saveRcmTaxable(
        rcmTaxable: Double,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val current = itcMonthRecord.value
        val safeTaxable = rcmTaxable.coerceAtLeast(0.0)
        val igst = GstCalculator.calculateRcmIgst(safeTaxable, 5.0)
        saveItcAndRcm(
            openingIgst = current?.openingIgst ?: 0.0,
            openingCgst = current?.openingCgst ?: 0.0,
            openingSgst = current?.openingSgst ?: 0.0,
            rcmDate = current?.rcmDate?.ifBlank { defaultDateForNewEntry() } ?: defaultDateForNewEntry(),
            rcmBillNo = current?.rcmBillNo?.ifBlank { "RCM-GTA" } ?: "RCM-GTA",
            rcmSupplierName = current?.rcmSupplierName?.ifBlank { "Freight Service (GTA)" } ?: "Freight Service (GTA)",
            rcmTaxableAmount = safeTaxable,
            rcmIgstAmount = igst,
            rcmNotes = current?.rcmNotes.orEmpty(),
            onComplete = onComplete,
        )
    }

    fun saveMonthItcDirect(
        cgstAmount: Double,
        sgstAmount: Double,
        igstAmount: Double,
        onComplete: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val monthKey = _selectedMonthKey.value
        val directId = "direct_$monthKey"
        val safeCgst = cgstAmount.coerceAtLeast(0.0)
        val safeSgst = sgstAmount.coerceAtLeast(0.0)
        val safeIgst = igstAmount.coerceAtLeast(0.0)
        val staleIds = purchases.value.map { it.id }.filter { it.isNotBlank() && it != directId }
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.savePurchase(
                existingId = directId,
                monthKey = monthKey,
                supplierGstin = "",
                supplierName = "ITC during month",
                invoiceNo = "MONTH-ITC",
                invoiceDate = "$monthKey-01",
                invoiceType = "Direct",
                placeOfSupply = "",
                taxableValue = 0.0,
                igstAmount = safeIgst,
                cgstAmount = safeCgst,
                sgstAmount = safeSgst,
                invoiceValue = safeIgst + safeCgst + safeSgst,
            )
            if (result.isSuccess && staleIds.isNotEmpty()) {
                staleIds.forEach { staleId ->
                    repository.deletePurchase(staleId)
                }
            }
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("ITC during month updated.")
                    onComplete(true, null)
                },
                onFailure = { error ->
                    onComplete(false, error.message ?: "Failed to save ITC during month.")
                },
            )
        }
    }

    fun savePurchase(
        existingId: String?,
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
        onComplete: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.savePurchase(
                existingId = existingId,
                monthKey = _selectedMonthKey.value,
                supplierGstin = supplierGstin,
                supplierName = supplierName,
                invoiceNo = invoiceNo,
                invoiceDate = invoiceDate,
                invoiceType = invoiceType,
                placeOfSupply = placeOfSupply,
                taxableValue = taxableValue,
                igstAmount = igstAmount,
                cgstAmount = cgstAmount,
                sgstAmount = sgstAmount,
                invoiceValue = invoiceValue,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit(
                        if (existingId == null) "Purchase ITC bill added." else "Purchase ITC bill updated."
                    )
                    onComplete(true, null)
                },
                onFailure = { error ->
                    onComplete(false, error.message ?: "Failed to save purchase bill.")
                },
            )
        }
    }

    fun deletePurchase(entry: PurchaseItcEntry, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deletePurchase(entry.id)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Purchase bill ${entry.invoiceNo} removed.")
                    onComplete(true)
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.message ?: "Unable to delete purchase bill.")
                    onComplete(false)
                },
            )
        }
    }

    fun saveProfile(
        businessName: String,
        gstin: String,
        address: String,
        defaultRate: Double,
        billPrefix: String,
        hsnCode: String,
        onComplete: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveSellerProfile(
                existingProfile = sellerProfile.value,
                businessName = businessName,
                gstin = gstin,
                address = address,
                defaultRate = defaultRate,
                billPrefix = billPrefix,
                hsnCode = hsnCode,
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Seller profile saved.")
                    onComplete(true, null)
                },
                onFailure = { error ->
                    onComplete(false, error.message ?: "Failed to save profile.")
                },
            )
        }
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private companion object {
        const val TAG = "SalesViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

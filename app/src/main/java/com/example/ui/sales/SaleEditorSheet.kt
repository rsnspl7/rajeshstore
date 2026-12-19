package com.example.ui.sales

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GstCalculator
import com.example.data.MonthSummary
import com.example.data.SaleEntry
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.TeaGstThemeDefaults
import kotlinx.coroutines.delay

private val QUICK_WEIGHTS_KG = listOf("10", "20", "26", "30", "38", "52", "60")
private val QUICK_RATES_INR = listOf("160", "180", "200", "220", "360", "560")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleEditorSheet(
    editingEntry: SaleEntry?,
    monthSummary: MonthSummary,
    defaultDate: String,
    suggestedBillNo: String,
    defaultRate: Double,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        date: String,
        billNo: String,
        buyerName: String,
        qtyKg: Double,
        rate: Double,
        keepOpenForNext: Boolean,
        onError: (String) -> Unit,
    ) -> Unit,
    onDelete: ((SaleEntry) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboardController = LocalSoftwareKeyboardController.current
    val qtyFocusRequester = remember { FocusRequester() }
    val rateFocusRequester = remember { FocusRequester() }

    var date by remember(editingEntry, defaultDate) {
        mutableStateOf(editingEntry?.date ?: defaultDate)
    }
    var billNo by remember(editingEntry, suggestedBillNo) {
        mutableStateOf(editingEntry?.billNo ?: suggestedBillNo)
    }
    var isEditingBillNo by remember(editingEntry) {
        mutableStateOf(editingEntry != null)
    }
    var buyerName by remember(editingEntry) {
        mutableStateOf(editingEntry?.buyerName.orEmpty())
    }
    var qtyText by remember(editingEntry) {
        mutableStateOf(
            if (editingEntry != null) {
                GstCalculator.formatQty(editingEntry.qtyKg).replace(",", "")
            } else ""
        )
    }
    var rateText by remember(editingEntry, defaultRate) {
        mutableStateOf(
            when {
                editingEntry != null -> GstCalculator.formatRateClean(editingEntry.rate).replace(",", "")
                defaultRate > 0.0 -> GstCalculator.formatRateClean(defaultRate).replace(",", "")
                else -> ""
            }
        )
    }
    var formError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var focusQtyTrigger by remember { mutableStateOf(0) }
    var focusRateTrigger by remember { mutableStateOf(0) }

    // Automatically jump to Qty when opening a new invoice entry sheet
    LaunchedEffect(editingEntry) {
        if (editingEntry == null) {
            delay(150L)
            runCatching {
                qtyFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    // Move focus to Qty right after picking a Date or tapping Save & Next
    LaunchedEffect(focusQtyTrigger) {
        if (focusQtyTrigger > 0) {
            delay(140L)
            runCatching {
                qtyFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    // Move focus to Rate right after choosing a quick weight chip
    LaunchedEffect(focusRateTrigger) {
        if (focusRateTrigger > 0) {
            delay(60L)
            runCatching {
                rateFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    val parsedQty = qtyText.trim().toDoubleOrNull() ?: 0.0
    val parsedRate = rateText.trim().toDoubleOrNull() ?: 0.0
    val preview = remember(parsedQty, parsedRate) {
        GstCalculator.calculateInvoice(parsedQty, parsedRate)
    }

    fun submit(keepOpenForNext: Boolean) {
        when {
            billNo.trim().isEmpty() -> formError = "Enter a bill / invoice number."
            parsedQty <= 0.0 -> {
                formError = "Enter quantity in Kg greater than 0."
                focusQtyTrigger++
            }
            parsedQty > 1_000_000.0 -> formError = "Quantity must be under 10,00,000 Kg."
            parsedRate <= 0.0 -> {
                formError = "Enter rate per Kg greater than ₹0."
                focusRateTrigger++
            }
            parsedRate > 1_000_000.0 -> formError = "Rate must be under ₹10,00,000."
            else -> {
                formError = null
                val savedBillNo = billNo
                onSave(date, savedBillNo, buyerName, parsedQty, parsedRate, keepOpenForNext) { msg ->
                    formError = msg
                }
                if (keepOpenForNext && editingEntry == null) {
                    billNo = GstCalculator.suggestNextBillNo(listOf(SaleEntry(billNo = savedBillNo)), "RS/26-27/")
                    isEditingBillNo = false
                    qtyText = ""
                    buyerName = ""
                    focusQtyTrigger++
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime)
                .navigationBarsPadding(),
        ) {
            // PINNED one-line summary strip so Taxable, Total GST, Qty & Invoices NEVER hide during entry
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactOneLineSummaryStrip(
                    summary = monthSummary,
                    modifier = Modifier.testTag("editor_live_month_summary"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = if (editingEntry == null) {
                                stringResource(R.string.add_sale)
                            } else {
                                stringResource(R.string.edit_sale)
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "GST 5% (CGST 2.5% + SGST 2.5%) · Enter on Rate saves & next",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (editingEntry != null && onDelete != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("delete_sale_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.delete_sale),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Scrollable entry fields below the pinned summary
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Row 1: Date picker + Auto-numbered Bill No pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(0.95f)) {
                        OutlinedTextField(
                            value = GstCalculator.formatDisplayDate(date),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Date") },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = stringResource(R.string.cd_pick_date),
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sale_date_input"),
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showDatePicker = true },
                        )
                    }

                    if (!isEditingBillNo) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .weight(1.05f)
                                .testTag("sale_bill_no_auto_badge"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Bill No (Auto)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = billNo,
                                        style = LedgerNumberStyle.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { isEditingBillNo = true },
                                    modifier = Modifier.testTag("edit_bill_no_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit auto bill number",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = billNo,
                            onValueChange = { if (it.length <= 40) billNo = it; formError = null },
                            label = { Text("Bill No") },
                            placeholder = { Text("RS/26-27/188") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { qtyFocusRequester.requestFocus() },
                            ),
                            modifier = Modifier
                                .weight(1.05f)
                                .testTag("sale_bill_no_input"),
                        )
                    }
                }

                // Row 2: Qty (Kg) -> Next jumps straight to Rate -> Enter saves & next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { raw ->
                            if (raw.matches(Regex("^\\d*\\.?\\d{0,3}$"))) {
                                qtyText = raw
                                formError = null
                            }
                        },
                        label = { Text("Qty (Kg)") },
                        placeholder = { Text("26") },
                        suffix = { Text("Kg", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                rateFocusRequester.requestFocus()
                                keyboardController?.show()
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(qtyFocusRequester)
                            .testTag("sale_qty_input"),
                    )
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { raw ->
                            if (raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                rateText = raw
                                formError = null
                            }
                        },
                        label = { Text("Rate (₹/Kg)") },
                        placeholder = { Text("200") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!isSaving) {
                                    submit(keepOpenForNext = editingEntry == null)
                                }
                            },
                            onNext = {
                                if (!isSaving) {
                                    submit(keepOpenForNext = editingEntry == null)
                                }
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(rateFocusRequester)
                            .testTag("sale_rate_input"),
                    )
                }

                // One-tap tea bag weight chips — tapping jumps straight to Rate
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Kg:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    QUICK_WEIGHTS_KG.forEach { w ->
                        FilterChip(
                            selected = qtyText == w,
                            onClick = {
                                qtyText = w
                                formError = null
                                focusRateTrigger++
                            },
                            label = { Text("${w} Kg", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                // One-tap rate chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "₹:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    QUICK_RATES_INR.forEach { r ->
                        FilterChip(
                            selected = rateText == r,
                            onClick = {
                                rateText = r
                                formError = null
                            },
                            label = { Text("₹$r", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                // Compact live single-bill preview (HSN hidden during data entry)
                val ledger = TeaGstThemeDefaults.ledgerColors
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ledger.summaryStrip,
                    border = BorderStroke(1.dp, ledger.summaryStripBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Taxable ${GstCalculator.formatInrSmart(preview.taxableAmount)}",
                                style = LedgerNumberStyle.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "C ${GstCalculator.formatInrSmart(preview.cgstAmount, false)} + S ${GstCalculator.formatInrSmart(preview.sgstAmount, false)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Text(
                            text = "TOTAL ${GstCalculator.formatInrSmart(preview.totalAmount)}",
                            style = LedgerNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleSmall.fontSize,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                OutlinedTextField(
                    value = buyerName,
                    onValueChange = { if (it.length <= 100) buyerName = it },
                    label = { Text("Party / Buyer (optional)") },
                    placeholder = { Text("Leave blank if cash / retail") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { keyboardController?.hide() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sale_buyer_input"),
                )

                if (formError != null) {
                    Text(
                        text = formError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (editingEntry == null) {
                        OutlinedButton(
                            onClick = { submit(keepOpenForNext = true) },
                            enabled = !isSaving,
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("save_and_next_button"),
                        ) {
                            Text("Save & Next")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                    Button(
                        onClick = { submit(keepOpenForNext = false) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("save_sale_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                if (editingEntry == null) {
                                    stringResource(R.string.save_invoice)
                                } else {
                                    stringResource(R.string.update_invoice)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(date) { GstCalculator.isoDateToUtcMillis(date) }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            date = GstCalculator.utcMillisToIsoDate(millis)
                        }
                        showDatePicker = false
                        focusQtyTrigger++
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDeleteConfirm && editingEntry != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = {
                Text("Bill ${editingEntry.billNo} (${GstCalculator.formatInr(editingEntry.totalAmount)}) will be removed permanently.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingEntry)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

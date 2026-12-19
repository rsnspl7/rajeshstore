package com.example.ui.sales

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GstCalculator
import com.example.data.ItcReconciliation
import com.example.data.MonthSummary
import com.example.ui.theme.LedgerNumberStyle
import kotlin.math.abs

private val COL_LABEL_WEIGHT = 1.15f
private val COL_CGST_WEIGHT = 0.88f
private val COL_SGST_WEIGHT = 0.88f
private val COL_IGST_WEIGHT = 0.88f
private val COL_TOTAL_WEIGHT = 1.00f

private data class PlainMatrixPalette(
    val surface: Color,
    val headerBg: Color,
    val border: Color,
    val inputBorder: Color,
    val inputFocusBorder: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val outputRed: Color,
    val itcGreen: Color,
)

private fun lightPlainPalette() = PlainMatrixPalette(
    surface = Color(0xFFFFFFFF),
    headerBg = Color(0xFFF3F4F3),
    border = Color(0xFFCFD4D0),
    inputBorder = Color(0xFFB8BFB9),
    inputFocusBorder = Color(0xFF146C38),
    textPrimary = Color(0xFF1A1E1B),
    textMuted = Color(0xFF5A625C),
    outputRed = Color(0xFFB3261E),
    itcGreen = Color(0xFF146C38),
)

private fun darkPlainPalette() = PlainMatrixPalette(
    surface = Color(0xFF171B18),
    headerBg = Color(0xFF212622),
    border = Color(0xFF39413B),
    inputBorder = Color(0xFF4B554E),
    inputFocusBorder = Color(0xFF81C995),
    textPrimary = Color(0xFFECEFEC),
    textMuted = Color(0xFF9EA8A0),
    outputRed = Color(0xFFFF8A80),
    itcGreen = Color(0xFF81C995),
)

/**
 * Clean, plain summary & ITC matrix with inline editable boxes for:
 * - RCM taxable amount (auto-calculates 5% IGST)
 * - Opening ITC (CGST, SGST, IGST)
 * - ITC during month (CGST, SGST, IGST)
 * Plus a Total (C + S + I) column on every row for easy calculation checking.
 */
@Composable
internal fun TopTaxAndItcMatrixCard(
    monthKey: String,
    summary: MonthSummary,
    reconciliation: ItcReconciliation,
    rcmFocusRequester: FocusRequester,
    onSaveRcmTaxable: (Double) -> Unit,
    onSaveOpeningItc: (cgst: Double, sgst: Double, igst: Double) -> Unit,
    onSaveMonthItc: (cgst: Double, sgst: Double, igst: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val p = if (isDark) darkPlainPalette() else lightPlainPalette()
    val focusManager = LocalFocusManager.current

    // --- RCM inline draft ---
    val savedRcmTaxable = reconciliation.rcmTaxable
    var rcmText by remember(monthKey, savedRcmTaxable) {
        mutableStateOf(formatInputValue(savedRcmTaxable))
    }
    var rcmHadFocus by remember { mutableStateOf(false) }
    val draftRcmTaxable = rcmText.trim().toDoubleOrNull() ?: 0.0
    val rcmDirty = abs(draftRcmTaxable - savedRcmTaxable) > 0.005
    val displayRcmIgst = if (rcmDirty) {
        GstCalculator.calculateRcmIgst(draftRcmTaxable, 5.0)
    } else {
        reconciliation.outputRcmIgst
    }
    fun commitRcm() {
        if (rcmDirty) {
            onSaveRcmTaxable(draftRcmTaxable.coerceAtLeast(0.0))
        }
    }

    // --- Opening ITC inline row draft ---
    val savedOpenC = reconciliation.openingCgst
    val savedOpenS = reconciliation.openingSgst
    val savedOpenI = reconciliation.openingIgst
    var openCText by remember(monthKey, savedOpenC) { mutableStateOf(formatInputValue(savedOpenC)) }
    var openSText by remember(monthKey, savedOpenS) { mutableStateOf(formatInputValue(savedOpenS)) }
    var openIText by remember(monthKey, savedOpenI) { mutableStateOf(formatInputValue(savedOpenI)) }
    val draftOpenC = openCText.trim().toDoubleOrNull() ?: 0.0
    val draftOpenS = openSText.trim().toDoubleOrNull() ?: 0.0
    val draftOpenI = openIText.trim().toDoubleOrNull() ?: 0.0
    val openDirty = abs(draftOpenC - savedOpenC) > 0.005 ||
        abs(draftOpenS - savedOpenS) > 0.005 ||
        abs(draftOpenI - savedOpenI) > 0.005
    fun commitOpening() {
        if (openDirty) {
            onSaveOpeningItc(
                draftOpenC.coerceAtLeast(0.0),
                draftOpenS.coerceAtLeast(0.0),
                draftOpenI.coerceAtLeast(0.0),
            )
        }
    }
    val openSFocus = remember { FocusRequester() }
    val openIFocus = remember { FocusRequester() }

    // --- ITC during month inline row draft ---
    val savedMonthC = reconciliation.purchaseCgst
    val savedMonthS = reconciliation.purchaseSgst
    val savedMonthI = reconciliation.purchaseIgst
    var monthCText by remember(monthKey, savedMonthC) { mutableStateOf(formatInputValue(savedMonthC)) }
    var monthSText by remember(monthKey, savedMonthS) { mutableStateOf(formatInputValue(savedMonthS)) }
    var monthIText by remember(monthKey, savedMonthI) { mutableStateOf(formatInputValue(savedMonthI)) }
    val draftMonthC = monthCText.trim().toDoubleOrNull() ?: 0.0
    val draftMonthS = monthSText.trim().toDoubleOrNull() ?: 0.0
    val draftMonthI = monthIText.trim().toDoubleOrNull() ?: 0.0
    val monthDirty = abs(draftMonthC - savedMonthC) > 0.005 ||
        abs(draftMonthS - savedMonthS) > 0.005 ||
        abs(draftMonthI - savedMonthI) > 0.005
    fun commitMonth() {
        if (monthDirty) {
            onSaveMonthItc(
                draftMonthC.coerceAtLeast(0.0),
                draftMonthS.coerceAtLeast(0.0),
                draftMonthI.coerceAtLeast(0.0),
            )
        }
    }
    val monthSFocus = remember { FocusRequester() }
    val monthIFocus = remember { FocusRequester() }

    // Live totals so every C + S + I sum updates instantaneously
    val salesTotalTax = summary.totalCgst + summary.totalSgst + reconciliation.outputForwardIgst
    val liveOutputCgst = reconciliation.outputForwardCgst
    val liveOutputSgst = reconciliation.outputForwardSgst
    val liveOutputIgst = reconciliation.outputForwardIgst + displayRcmIgst
    val liveOutputTotal = liveOutputCgst + liveOutputSgst + liveOutputIgst

    val liveOpenTotal = draftOpenC + draftOpenS + draftOpenI
    val liveMonthTotal = draftMonthC + draftMonthS + draftMonthI
    val liveTotalItcCgst = draftOpenC + draftMonthC
    val liveTotalItcSgst = draftOpenS + draftMonthS
    val liveTotalItcIgst = draftOpenI + draftMonthI + displayRcmIgst
    val liveTotalItcAll = liveTotalItcCgst + liveTotalItcSgst + liveTotalItcIgst

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 600.dp
        val dataFont = if (isWide) 17.sp else 14.sp
        val labelFont = if (isWide) 14.5.sp else 12.sp
        val headerFont = if (isWide) 15.sp else 12.5.sp

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = p.surface,
            border = BorderStroke(1.dp, p.border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("top_tax_itc_matrix_card"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Clean plain top strip: Qty  |  Invoices
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(p.headerBg)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Qty: ${GstCalculator.formatQtyWithUnit(summary.totalQtyKg)}",
                        style = LedgerNumberStyle.copy(
                            fontSize = if (isWide) 17.sp else 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Inv: ${summary.invoiceCount}",
                        style = LedgerNumberStyle.copy(
                            fontSize = if (isWide) 17.sp else 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = p.textPrimary,
                        maxLines = 1,
                    )
                }
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // Column header row: Taxable | CGST | SGST | IGST | Total
                MatrixStaticRow(
                    col1 = "Taxable",
                    col2 = "CGST",
                    col3 = "SGST",
                    col4 = "IGST",
                    col5 = "Total",
                    labelFont = headerFont,
                    valueFont = headerFont,
                    bg = p.headerBg,
                    borderColor = p.border,
                    col1Color = p.textPrimary,
                    valueColor = p.textPrimary,
                    totalColor = p.textPrimary,
                    col1Align = TextAlign.Start,
                )
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // Sales output row (red text, plain background)
                MatrixStaticRow(
                    col1 = fmtCompact(summary.totalTaxable),
                    col2 = fmtCompact(summary.totalCgst),
                    col3 = fmtCompact(summary.totalSgst),
                    col4 = if (reconciliation.outputForwardIgst > 0.0) fmtCompact(reconciliation.outputForwardIgst) else "",
                    col5 = fmtCompact(salesTotalTax),
                    labelFont = dataFont,
                    valueFont = dataFont,
                    bg = p.surface,
                    borderColor = p.border,
                    col1Color = p.outputRed,
                    valueColor = p.outputRed,
                    totalColor = p.outputRed,
                    col1Align = TextAlign.End,
                )
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // Inline RCM taxable entry row (CGST & SGST blank, IGST auto 5%, Total = IGST)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .background(p.surface),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(COL_LABEL_WEIGHT)
                            .padding(horizontal = 2.dp, vertical = 3.dp)
                            .border(
                                width = 1.dp,
                                color = if (rcmDirty) p.outputRed else p.inputBorder,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 3.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "RCM",
                            style = LedgerNumberStyle.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = p.textMuted,
                        )
                        BasicTextField(
                            value = rcmText,
                            onValueChange = { raw ->
                                if (isValidDecimalInput(raw)) rcmText = raw
                            },
                            singleLine = true,
                            textStyle = LedgerNumberStyle.copy(
                                fontSize = dataFont,
                                fontWeight = FontWeight.Bold,
                                color = p.outputRed,
                                textAlign = TextAlign.End,
                            ),
                            cursorBrush = SolidColor(p.outputRed),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    commitRcm()
                                    focusManager.clearFocus()
                                },
                            ),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxWidth()) {
                                    if (rcmText.isEmpty()) {
                                        Text(
                                            text = "0",
                                            style = LedgerNumberStyle.copy(
                                                fontSize = dataFont,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = p.outputRed.copy(alpha = 0.4f),
                                            textAlign = TextAlign.End,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 2.dp)
                                .focusRequester(rcmFocusRequester)
                                .onFocusChanged { fs ->
                                    if (rcmHadFocus && !fs.isFocused) commitRcm()
                                    rcmHadFocus = fs.isFocused
                                }
                                .testTag("rcm_taxable_inline_input"),
                        )
                        if (rcmDirty) {
                            MiniCheckButton(
                                color = p.itcGreen,
                                contentDescription = "Save RCM taxable amount",
                                testTag = "save_rcm_inline_button",
                                onClick = {
                                    commitRcm()
                                    focusManager.clearFocus()
                                },
                            )
                        }
                    }
                    CellDiv(p.border)
                    MatrixValCell("", dataFont, p.outputRed, Modifier.weight(COL_CGST_WEIGHT))
                    CellDiv(p.border)
                    MatrixValCell("", dataFont, p.outputRed, Modifier.weight(COL_SGST_WEIGHT))
                    CellDiv(p.border)
                    MatrixValCell(
                        text = if (displayRcmIgst > 0.0) fmtCompact(displayRcmIgst) else "0",
                        fontSize = dataFont,
                        color = p.outputRed,
                        modifier = Modifier.weight(COL_IGST_WEIGHT),
                    )
                    CellDiv(p.border)
                    MatrixValCell(
                        text = if (displayRcmIgst > 0.0) fmtCompact(displayRcmIgst) else "0",
                        fontSize = dataFont,
                        color = p.outputRed,
                        modifier = Modifier.weight(COL_TOTAL_WEIGHT),
                    )
                }
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // TOTAL output tax row
                MatrixStaticRow(
                    col1 = "TOTAL",
                    col2 = fmtCompact(liveOutputCgst),
                    col3 = fmtCompact(liveOutputSgst),
                    col4 = fmtCompact(liveOutputIgst),
                    col5 = fmtCompact(liveOutputTotal),
                    labelFont = labelFont,
                    valueFont = dataFont,
                    bg = p.headerBg,
                    borderColor = p.border,
                    col1Color = p.outputRed,
                    valueColor = p.outputRed,
                    totalColor = p.outputRed,
                    col1Align = TextAlign.Start,
                )
                HorizontalDivider(thickness = 1.dp, color = p.border)

                // Editable Row: Opening ITC (CGST, SGST, IGST + auto Total)
                EditableItcRow(
                    label = "Opening\nITC",
                    labelFont = labelFont,
                    valueFont = dataFont,
                    cgstText = openCText,
                    sgstText = openSText,
                    igstText = openIText,
                    rowTotal = liveOpenTotal,
                    onCgstChange = { if (isValidDecimalInput(it)) openCText = it },
                    onSgstChange = { if (isValidDecimalInput(it)) openSText = it },
                    onIgstChange = { if (isValidDecimalInput(it)) openIText = it },
                    sgstFocus = openSFocus,
                    igstFocus = openIFocus,
                    isDirty = openDirty,
                    onCommit = { commitOpening() },
                    palette = p,
                    cgstTag = "opening_itc_cgst_input",
                    sgstTag = "opening_itc_sgst_input",
                    igstTag = "opening_itc_igst_input",
                    saveTag = "save_opening_itc_button",
                )
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // Editable Row: ITC during month (CGST, SGST, IGST + auto Total)
                EditableItcRow(
                    label = "ITC during\nmonth",
                    labelFont = labelFont,
                    valueFont = dataFont,
                    cgstText = monthCText,
                    sgstText = monthSText,
                    igstText = monthIText,
                    rowTotal = liveMonthTotal,
                    onCgstChange = { if (isValidDecimalInput(it)) monthCText = it },
                    onSgstChange = { if (isValidDecimalInput(it)) monthSText = it },
                    onIgstChange = { if (isValidDecimalInput(it)) monthIText = it },
                    sgstFocus = monthSFocus,
                    igstFocus = monthIFocus,
                    isDirty = monthDirty,
                    onCommit = { commitMonth() },
                    palette = p,
                    cgstTag = "month_itc_cgst_input",
                    sgstTag = "month_itc_sgst_input",
                    igstTag = "month_itc_igst_input",
                    saveTag = "save_month_itc_button",
                )
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // + RCM ITC row (kept separate; not used against normal output tax liability)
                MatrixStaticRow(
                    col1 = "+ RCM ITC",
                    col2 = "",
                    col3 = "",
                    col4 = if (displayRcmIgst > 0.0) fmtCompact(displayRcmIgst) else "",
                    col5 = if (displayRcmIgst > 0.0) fmtCompact(displayRcmIgst) else "",
                    labelFont = labelFont,
                    valueFont = dataFont,
                    bg = p.surface,
                    borderColor = p.border,
                    col1Color = p.textMuted,
                    valueColor = p.itcGreen,
                    totalColor = p.itcGreen,
                    col1Align = TextAlign.Start,
                )
                HorizontalDivider(thickness = 0.8.dp, color = p.border)

                // TOTAL ITC row
                MatrixStaticRow(
                    col1 = "TOTAL ITC",
                    col2 = fmtCompact(liveTotalItcCgst),
                    col3 = fmtCompact(liveTotalItcSgst),
                    col4 = fmtCompact(liveTotalItcIgst),
                    col5 = fmtCompact(liveTotalItcAll),
                    labelFont = labelFont,
                    valueFont = dataFont,
                    bg = p.headerBg,
                    borderColor = p.border,
                    col1Color = p.itcGreen,
                    valueColor = p.itcGreen,
                    totalColor = p.itcGreen,
                    col1Align = TextAlign.Start,
                )
                HorizontalDivider(thickness = 1.dp, color = p.border)

                // Bottom row: Tax Payable (red P) / ITC C/F (green) + Total column
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .background(p.surface),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pay / CF",
                        style = LedgerNumberStyle.copy(
                            fontSize = labelFont,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(COL_LABEL_WEIGHT)
                            .padding(horizontal = 3.dp, vertical = 5.dp),
                    )
                    CellDiv(p.border)
                    NetHeadCell(
                        cashPayable = reconciliation.cashForwardCgst,
                        itcCf = reconciliation.closingItcCgst,
                        fontSize = dataFont,
                        redColor = p.outputRed,
                        greenColor = p.itcGreen,
                        neutralColor = p.textMuted,
                        modifier = Modifier.weight(COL_CGST_WEIGHT),
                    )
                    CellDiv(p.border)
                    NetHeadCell(
                        cashPayable = reconciliation.cashForwardSgst,
                        itcCf = reconciliation.closingItcSgst,
                        fontSize = dataFont,
                        redColor = p.outputRed,
                        greenColor = p.itcGreen,
                        neutralColor = p.textMuted,
                        modifier = Modifier.weight(COL_SGST_WEIGHT),
                    )
                    CellDiv(p.border)
                    NetHeadCell(
                        cashPayable = reconciliation.cashForwardIgst + reconciliation.cashRcmIgst,
                        itcCf = reconciliation.closingItcIgst,
                        fontSize = dataFont,
                        redColor = p.outputRed,
                        greenColor = p.itcGreen,
                        neutralColor = p.textMuted,
                        modifier = Modifier.weight(COL_IGST_WEIGHT),
                    )
                    CellDiv(p.border)
                    NetHeadCell(
                        cashPayable = reconciliation.totalCashPayable,
                        itcCf = reconciliation.closingItcTotal,
                        fontSize = dataFont,
                        redColor = p.outputRed,
                        greenColor = p.itcGreen,
                        neutralColor = p.textMuted,
                        modifier = Modifier.weight(COL_TOTAL_WEIGHT),
                    )
                }
            }
        }
    }
}

@Composable
private fun EditableItcRow(
    label: String,
    labelFont: TextUnit,
    valueFont: TextUnit,
    cgstText: String,
    sgstText: String,
    igstText: String,
    rowTotal: Double,
    onCgstChange: (String) -> Unit,
    onSgstChange: (String) -> Unit,
    onIgstChange: (String) -> Unit,
    sgstFocus: FocusRequester,
    igstFocus: FocusRequester,
    isDirty: Boolean,
    onCommit: () -> Unit,
    palette: PlainMatrixPalette,
    cgstTag: String,
    sgstTag: String,
    igstTag: String,
    saveTag: String,
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(palette.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(COL_LABEL_WEIGHT)
                .padding(horizontal = 3.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = LedgerNumberStyle.copy(
                    fontSize = labelFont,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (labelFont.value + 1.5f).sp,
                ),
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isDirty) {
                MiniCheckButton(
                    color = palette.itcGreen,
                    contentDescription = "Save $label",
                    testTag = saveTag,
                    onClick = {
                        onCommit()
                        focusManager.clearFocus()
                    },
                )
            }
        }
        CellDiv(palette.border)
        InlineAmountBox(
            value = cgstText,
            onValueChange = onCgstChange,
            fontSize = valueFont,
            palette = palette,
            imeAction = ImeAction.Next,
            onImeAction = { sgstFocus.requestFocus() },
            onBlur = { onCommit() },
            testTag = cgstTag,
            modifier = Modifier.weight(COL_CGST_WEIGHT),
        )
        CellDiv(palette.border)
        InlineAmountBox(
            value = sgstText,
            onValueChange = onSgstChange,
            fontSize = valueFont,
            palette = palette,
            imeAction = ImeAction.Next,
            onImeAction = { igstFocus.requestFocus() },
            onBlur = { onCommit() },
            focusRequester = sgstFocus,
            testTag = sgstTag,
            modifier = Modifier.weight(COL_SGST_WEIGHT),
        )
        CellDiv(palette.border)
        InlineAmountBox(
            value = igstText,
            onValueChange = onIgstChange,
            fontSize = valueFont,
            palette = palette,
            imeAction = ImeAction.Done,
            onImeAction = {
                onCommit()
                focusManager.clearFocus()
            },
            onBlur = { onCommit() },
            focusRequester = igstFocus,
            testTag = igstTag,
            modifier = Modifier.weight(COL_IGST_WEIGHT),
        )
        CellDiv(palette.border)
        MatrixValCell(
            text = fmtCompact(rowTotal),
            fontSize = valueFont,
            color = palette.itcGreen,
            modifier = Modifier.weight(COL_TOTAL_WEIGHT),
        )
    }
}

@Composable
private fun InlineAmountBox(
    value: String,
    onValueChange: (String) -> Unit,
    fontSize: TextUnit,
    palette: PlainMatrixPalette,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    onBlur: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }
    val boxModifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 2.dp, vertical = 4.dp)
        .border(
            width = if (focused) 1.4.dp else 0.9.dp,
            color = if (focused) palette.inputFocusBorder else palette.inputBorder,
            shape = RoundedCornerShape(6.dp),
        )
        .padding(horizontal = 3.dp, vertical = 5.dp)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = LedgerNumberStyle.copy(
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = palette.itcGreen,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(palette.itcGreen),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onNext = { onImeAction() },
                onDone = { onImeAction() },
            ),
            decorationBox = { innerTextField ->
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = boxModifier,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = "0",
                            style = LedgerNumberStyle.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.itcGreen.copy(alpha = 0.38f),
                            textAlign = TextAlign.End,
                        )
                    }
                    innerTextField()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { fs ->
                    if (hadFocus && !fs.isFocused) onBlur()
                    focused = fs.isFocused
                    hadFocus = fs.isFocused
                }
                .testTag(testTag),
        )
    }
}

@Composable
private fun MiniCheckButton(
    color: Color,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .size(20.dp)
            .background(color, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun MatrixStaticRow(
    col1: String,
    col2: String,
    col3: String,
    col4: String,
    col5: String,
    labelFont: TextUnit,
    valueFont: TextUnit,
    bg: Color,
    borderColor: Color,
    col1Color: Color,
    valueColor: Color,
    totalColor: Color,
    col1Align: TextAlign,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = col1,
            style = LedgerNumberStyle.copy(
                fontSize = labelFont,
                fontWeight = FontWeight.Bold,
            ),
            color = col1Color,
            textAlign = col1Align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(COL_LABEL_WEIGHT)
                .padding(horizontal = 3.dp, vertical = 4.dp),
        )
        CellDiv(borderColor)
        MatrixValCell(col2, valueFont, valueColor, Modifier.weight(COL_CGST_WEIGHT))
        CellDiv(borderColor)
        MatrixValCell(col3, valueFont, valueColor, Modifier.weight(COL_SGST_WEIGHT))
        CellDiv(borderColor)
        MatrixValCell(col4, valueFont, valueColor, Modifier.weight(COL_IGST_WEIGHT))
        CellDiv(borderColor)
        MatrixValCell(col5, valueFont, totalColor, Modifier.weight(COL_TOTAL_WEIGHT))
    }
}

@Composable
private fun MatrixValCell(
    text: String,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier,
) {
    Text(
        text = text,
        style = LedgerNumberStyle.copy(
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
        ),
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 3.dp, vertical = 4.dp),
    )
}

@Composable
private fun NetHeadCell(
    cashPayable: Double,
    itcCf: Double,
    fontSize: TextUnit,
    redColor: Color,
    greenColor: Color,
    neutralColor: Color,
    modifier: Modifier,
) {
    val subFont = (fontSize.value - 2f).coerceAtLeast(11f).sp
    Box(
        modifier = modifier.padding(horizontal = 3.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        when {
            cashPayable > 0.0 && itcCf > 0.0 -> {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${fmtCompact(cashPayable)}P",
                        style = LedgerNumberStyle.copy(
                            fontSize = subFont,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (subFont.value + 1.5f).sp,
                        ),
                        color = redColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${fmtCompact(itcCf)}CF",
                        style = LedgerNumberStyle.copy(
                            fontSize = subFont,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (subFont.value + 1.5f).sp,
                        ),
                        color = greenColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            cashPayable > 0.0 -> {
                Text(
                    text = "${fmtCompact(cashPayable)}P",
                    style = LedgerNumberStyle.copy(fontSize = fontSize, fontWeight = FontWeight.Bold),
                    color = redColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            itcCf > 0.0 -> {
                Text(
                    text = fmtCompact(itcCf),
                    style = LedgerNumberStyle.copy(fontSize = fontSize, fontWeight = FontWeight.Bold),
                    color = greenColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            else -> {
                Text(
                    text = "0",
                    style = LedgerNumberStyle.copy(fontSize = fontSize, fontWeight = FontWeight.Bold),
                    color = neutralColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CellDiv(color: Color) {
    VerticalDivider(
        thickness = 0.7.dp,
        color = color,
        modifier = Modifier.fillMaxHeight(),
    )
}

private fun isValidDecimalInput(raw: String): Boolean =
    raw.matches(Regex("^\\d*\\.?\\d{0,2}$")) && raw.length <= 10

private fun formatInputValue(value: Double): String =
    if (value == 0.0) "" else GstCalculator.formatRateClean(value).replace(",", "")

private fun fmtCompact(value: Double): String =
    if (value == 0.0) "0" else GstCalculator.formatInrSmart(value, includeSymbol = false)

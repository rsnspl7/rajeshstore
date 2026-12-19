package com.example.ui.sales

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GstCalculator
import com.example.data.ItcMonthRecord
import com.example.data.SaleEntry
import com.example.ui.theme.LedgerNumberStyle

// Extra columns revealed by horizontal scrolling (while SL..TAXABLE ALWAYS fit full mobile width!)
private val COL_CGST_W = 86.dp
private val COL_SGST_W = 86.dp
private val COL_IGST_W = 90.dp
private val COL_TOTAL_W = 108.dp
private val COL_ACTIONS_W = 98.dp

private data class SheetPalette(
    val headerBg: Color,
    val headerText: Color,
    val rowEven: Color,
    val rowOdd: Color,
    val gridBorder: Color,
    val dataText: Color,
    val mutedText: Color,
    val accentText: Color,
    val rcmText: Color,
)

private fun lightSheetPalette() = SheetPalette(
    headerBg = Color(0xFFF3F4F3),
    headerText = Color(0xFF1A1E1B),
    rowEven = Color(0xFFFFFFFF),
    rowOdd = Color(0xFFF8F9F8),
    gridBorder = Color(0xFFD0D5D1),
    dataText = Color(0xFF1A1E1B),
    mutedText = Color(0xFF5A625C),
    accentText = Color(0xFF145334),
    rcmText = Color(0xFFB3261E),
)

private fun darkSheetPalette() = SheetPalette(
    headerBg = Color(0xFF212622),
    headerText = Color(0xFFECEFEC),
    rowEven = Color(0xFF171B18),
    rowOdd = Color(0xFF1D221E),
    gridBorder = Color(0xFF39413B),
    dataText = Color(0xFFECEFEC),
    mutedText = Color(0xFF9EA8A0),
    accentText = Color(0xFF81C995),
    rcmText = Color(0xFFFF8A80),
)

@Composable
fun RegisterSpreadsheetTable(
    entries: List<SaleEntry>,
    itcRecord: ItcMonthRecord?,
    onEditRcm: () -> Unit,
    onEditSale: (SaleEntry) -> Unit,
    onDeleteSale: (SaleEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hScroll = rememberScrollState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sp = if (isDark) darkSheetPalette() else lightSheetPalette()

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 600.dp
        val fitWidth = (maxWidth - 2.dp).coerceAtLeast(330.dp)
        // Matched large font across BOTH the top ITC matrix and entered register data!
        val cellFont = if (isWide) 18.sp else 16.sp
        val headerFont = if (isWide) 13.5.sp else 11.sp
        val cellPad = 2.dp

        // Tight proportional widths so SL, DATE, INV NO, QTY, RATE, and TAXABLE ALL fit 100% on phone!
        val colSlW = fitWidth * 0.085f
        val colDateW = fitWidth * 0.165f
        val colBillW = fitWidth * 0.185f
        val colQtyW = fitWidth * 0.12f
        val colRateW = fitWidth * 0.125f
        val colTaxableW = (fitWidth - colSlW - colDateW - colBillW - colQtyW - colRateW - 5.dp)
            .coerceAtLeast(88.dp)

        val colCgstW = COL_CGST_W
        val colSgstW = COL_SGST_W
        val colIgstW = COL_IGST_W

        val totalTableWidth = colSlW + colDateW + colBillW + colQtyW + colRateW +
            colTaxableW + colCgstW + colSgstW + colIgstW + COL_TOTAL_W + COL_ACTIONS_W + 10.dp

        val rcmTaxable = itcRecord?.rcmTaxableAmount ?: 0.0
        val rcmIgst = itcRecord?.rcmIgstAmount ?: 0.0
        val rcmDate = itcRecord?.rcmDate.orEmpty()
        val rcmBill = itcRecord?.rcmBillNo?.ifBlank { "RCM" } ?: "RCM"
        val rcmTotal = rcmTaxable + rcmIgst

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .border(1.dp, sp.gridBorder, MaterialTheme.shapes.medium)
                .testTag("sales_register_table"),
            color = sp.rowEven,
        ) {
            Box(modifier = Modifier.horizontalScroll(hScroll)) {
                Column {
                    // Clean plain neutral header row
                    Row(
                        modifier = Modifier
                            .width(totalTableWidth)
                            .height(44.dp)
                            .background(sp.headerBg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeaderCell("SL", colSlW, TextAlign.Center, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("DATE", colDateW, TextAlign.Center, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("INV NO", colBillW, TextAlign.Start, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("QTY", colQtyW, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("RATE", colRateW, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("TAXABLE", colTaxableW, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("CGST\n2.5%", colCgstW, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("SGST\n2.5%", colSgstW, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("OUTPUT\nIGST", colIgstW, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("TOTAL", COL_TOTAL_W, TextAlign.End, headerFont, cellPad, sp.headerText)
                        HeaderDivider(sp.gridBorder)
                        HeaderCell("EDIT /\nDEL", COL_ACTIONS_W, TextAlign.Center, headerFont, cellPad, sp.headerText)
                    }
                    HorizontalDivider(thickness = 1.dp, color = sp.gridBorder)

                    // Scrollable rows starting with Sl No 0 (RCM Freight GTA)
                    LazyColumn(
                        modifier = Modifier.width(totalTableWidth),
                        contentPadding = PaddingValues(bottom = 12.dp),
                    ) {
                        item(key = "rcm_sl_0") {
                            Row(
                                modifier = Modifier
                                    .width(totalTableWidth)
                                    .heightIn(min = 54.dp)
                                    .background(sp.rowOdd)
                                    .clickable { onEditRcm() }
                                    .testTag("rcm_row_0"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MonoDataCell("0", colSlW, TextAlign.Center, cellFont, cellPad, bold = true, color = sp.rcmText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = if (rcmDate.isNotBlank()) GstCalculator.formatCompactDate(rcmDate) else "RCM",
                                    width = colDateW,
                                    align = TextAlign.Center,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.rcmText,
                                )
                                RowDivider(sp.gridBorder)
                                TextDataCell(
                                    text = if (rcmTaxable > 0.0 || rcmIgst > 0.0) rcmBill else "GTA",
                                    width = colBillW,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.rcmText,
                                )
                                RowDivider(sp.gridBorder)
                                MonoDataCell("GTA", colQtyW, TextAlign.End, cellFont, cellPad, color = sp.mutedText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell("5%", colRateW, TextAlign.End, cellFont, cellPad, color = sp.mutedText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = if (rcmTaxable > 0.0) GstCalculator.formatInrSmart(rcmTaxable, false) else "Enter",
                                    width = colTaxableW,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.rcmText,
                                )
                                RowDivider(sp.gridBorder)
                                MonoDataCell("—", colCgstW, TextAlign.End, cellFont, cellPad, color = sp.mutedText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell("—", colSgstW, TextAlign.End, cellFont, cellPad, color = sp.mutedText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = if (rcmIgst > 0.0) GstCalculator.formatInrSmart(rcmIgst, false) else "0",
                                    width = colIgstW,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = rcmIgst > 0.0,
                                    color = sp.rcmText,
                                )
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = GstCalculator.formatInrSmart(rcmTotal, false),
                                    width = COL_TOTAL_W,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.dataText,
                                )
                                RowDivider(sp.gridBorder)
                                Box(
                                    modifier = Modifier.width(COL_ACTIONS_W),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    IconButton(
                                        onClick = onEditRcm,
                                        modifier = Modifier.testTag("edit_rcm_row_0"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit RCM taxable amount",
                                            tint = sp.mutedText,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = sp.gridBorder)
                        }

                        itemsIndexed(
                            items = entries,
                            key = { _, item -> item.id.ifBlank { "${item.date}_${item.billNo}" } },
                        ) { index, entry ->
                            val rowBg = if (index % 2 == 1) sp.rowOdd else sp.rowEven
                            Row(
                                modifier = Modifier
                                    .width(totalTableWidth)
                                    .heightIn(min = 54.dp)
                                    .background(rowBg)
                                    .clickable { onEditSale(entry) }
                                    .testTag("sale_row_$index"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MonoDataCell((index + 1).toString(), colSlW, TextAlign.Center, cellFont, cellPad, bold = true, color = sp.mutedText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(GstCalculator.formatCompactDate(entry.date), colDateW, TextAlign.Center, cellFont, cellPad, color = sp.dataText)
                                RowDivider(sp.gridBorder)
                                TextDataCell(GstCalculator.formatCompactBillNo(entry.billNo), colBillW, cellFont, cellPad, bold = true, color = sp.dataText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(GstCalculator.formatQty(entry.qtyKg), colQtyW, TextAlign.End, cellFont, cellPad, bold = true, color = sp.dataText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(GstCalculator.formatRateClean(entry.rate), colRateW, TextAlign.End, cellFont, cellPad, color = sp.dataText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = GstCalculator.formatInrSmart(entry.taxableAmount, false),
                                    width = colTaxableW,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.accentText,
                                )
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = GstCalculator.formatInrSmart(entry.cgstAmount, false),
                                    width = colCgstW,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.dataText,
                                )
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = GstCalculator.formatInrSmart(entry.sgstAmount, false),
                                    width = colSgstW,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.dataText,
                                )
                                RowDivider(sp.gridBorder)
                                MonoDataCell("—", colIgstW, TextAlign.End, cellFont, cellPad, color = sp.mutedText)
                                RowDivider(sp.gridBorder)
                                MonoDataCell(
                                    text = GstCalculator.formatInr(entry.totalAmount, false),
                                    width = COL_TOTAL_W,
                                    align = TextAlign.End,
                                    fontSize = cellFont,
                                    hPad = cellPad,
                                    bold = true,
                                    color = sp.accentText,
                                )
                                RowDivider(sp.gridBorder)
                                Row(
                                    modifier = Modifier.width(COL_ACTIONS_W),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = { onEditSale(entry) },
                                        modifier = Modifier.testTag("edit_sale_row_$index"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit ${entry.billNo}",
                                            tint = sp.accentText,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteSale(entry) },
                                        modifier = Modifier.testTag("delete_sale_row_$index"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete ${entry.billNo}",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = sp.gridBorder)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    width: Dp,
    align: TextAlign,
    fontSize: TextUnit,
    hPad: Dp,
    color: Color,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 2f).sp,
        ),
        color = color,
        textAlign = align,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = hPad),
    )
}

@Composable
private fun HeaderDivider(color: Color) {
    VerticalDivider(
        color = color,
        modifier = Modifier.fillMaxHeight(),
    )
}

@Composable
private fun RowDivider(color: Color) {
    VerticalDivider(
        color = color,
        modifier = Modifier.height(54.dp),
    )
}

@Composable
private fun MonoDataCell(
    text: String,
    width: Dp,
    align: TextAlign,
    fontSize: TextUnit,
    hPad: Dp,
    color: Color,
    bold: Boolean = false,
) {
    Text(
        text = text,
        style = LedgerNumberStyle.copy(
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = fontSize,
        ),
        color = color,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = hPad),
    )
}

@Composable
private fun TextDataCell(
    text: String,
    width: Dp,
    fontSize: TextUnit,
    hPad: Dp,
    color: Color,
    bold: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            fontSize = fontSize,
        ),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = hPad),
    )
}

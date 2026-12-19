package com.example.ui.sales

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.GstCalculator
import com.example.data.ItcMonthRecord
import com.example.data.MonthSummary
import com.example.data.SaleEntry
import com.example.data.SalesRepository
import com.example.data.UiState
import com.example.export.ExcelExportWriter
import com.example.export.GoogleSheetUploadResult
import com.example.export.GoogleSheetsUploader
import com.example.export.UploadedSheetInfo
import com.example.export.UploadedSheetsStore
import com.example.ui.auth.findActivity
import com.example.ui.auth.signOut
import com.example.ui.theme.LedgerNumberStyle
import com.example.ui.theme.TeaGstThemeDefaults
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SalesRegisterRoute(currentUserId: String) {
    val vm: SalesViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SalesViewModel(SalesRepository(db), currentUserId)
            }
        },
    )
    SalesRegisterScreen(viewModel = vm)
}

@Composable
private fun SalesRegisterScreen(viewModel: SalesViewModel) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val rcmFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val salesState by viewModel.salesState.collectAsStateWithLifecycle()
    val filteredSales by viewModel.filteredSales.collectAsStateWithLifecycle()
    val summary by viewModel.monthSummary.collectAsStateWithLifecycle()
    val itcMonthRecord by viewModel.itcMonthRecord.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val itcReconciliation by viewModel.itcReconciliation.collectAsStateWithLifecycle()
    val profile by viewModel.sellerProfile.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    var showEditorSheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<SaleEntry?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<SaleEntry?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    fun focusInlineRcm() {
        runCatching {
            rcmFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val currentUser = Firebase.auth.currentUser
    val currentUserId = currentUser?.uid.orEmpty()
    val currentUserEmail = currentUser?.email.orEmpty()

    var lastUploadedSheet by remember(currentUserId, selectedMonthKey) {
        mutableStateOf(UploadedSheetsStore.get(context, currentUserId, selectedMonthKey))
    }
    var sheetUploadState by remember { mutableStateOf<SheetUploadUiState>(SheetUploadUiState.Idle) }
    var pendingUpdateExisting by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Zero-permission Storage Access Framework launcher for saving Excel (.xlsx)
    val saveXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelExportWriter.XLSX_MIME_TYPE),
    ) { uri ->
        if (uri != null) {
            val entries = (salesState as? UiState.Success)?.data.orEmpty()
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ExcelExportWriter.writeXlsx(
                                outputStream = out,
                                monthKey = selectedMonthKey,
                                entries = entries,
                                profile = profile,
                                itcRecord = itcMonthRecord,
                                purchases = purchases,
                            )
                        } ?: error("Unable to open destination file.")
                    }
                    viewModel.notifyMessage("Excel (.xlsx) saved successfully.")
                } catch (e: Exception) {
                    viewModel.notifyMessage("Export failed: ${e.localizedMessage ?: "try again"}")
                }
            }
        }
    }

    fun executeUploadWithToken(accessToken: String, updateExisting: Boolean) {
        val entries = (salesState as? UiState.Success)?.data.orEmpty()
        if (entries.isEmpty()) {
            sheetUploadState = SheetUploadUiState.Error("Add at least one invoice before uploading.")
            return
        }
        val targetId = if (updateExisting) lastUploadedSheet?.spreadsheetId else null
        sheetUploadState = SheetUploadUiState.InProgress(
            if (targetId != null) "Updating Google Sheet…" else "Creating Google Sheet…"
        )
        scope.launch {
            val result = GoogleSheetsUploader.uploadMonthRegister(
                accessToken = accessToken,
                monthKey = selectedMonthKey,
                entries = entries,
                profile = profile,
                existingSpreadsheetId = targetId,
                itcRecord = itcMonthRecord,
                purchases = purchases,
            )
            when (result) {
                is GoogleSheetUploadResult.Success -> {
                    UploadedSheetsStore.save(context, currentUserId, selectedMonthKey, result.sheet)
                    lastUploadedSheet = result.sheet
                    sheetUploadState = SheetUploadUiState.Success(result.sheet, result.wasUpdated)
                    viewModel.notifyMessage(
                        if (result.wasUpdated) "Google Sheet updated!" else "Uploaded to Google Sheets!"
                    )
                }
                is GoogleSheetUploadResult.AuthError -> {
                    sheetUploadState = SheetUploadUiState.Error(result.message)
                }
                is GoogleSheetUploadResult.Failure -> {
                    sheetUploadState = SheetUploadUiState.Error(result.message)
                }
            }
        }
    }

    val authResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            sheetUploadState = SheetUploadUiState.Error("Google Drive permission was cancelled.")
            return@rememberLauncherForActivityResult
        }
        val activity = context.findActivity()
        if (activity == null) {
            sheetUploadState = SheetUploadUiState.Error("Unable to complete authorization without an Activity.")
            return@rememberLauncherForActivityResult
        }
        try {
            val authResult = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(result.data)
            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                sheetUploadState = SheetUploadUiState.Error("Google did not return an access token. Please retry.")
            } else {
                executeUploadWithToken(token, pendingUpdateExisting)
            }
        } catch (e: Exception) {
            sheetUploadState = SheetUploadUiState.Error(
                e.localizedMessage ?: "Google authorization failed. Please try again."
            )
        }
    }

    fun startGoogleSheetUpload(updateExisting: Boolean) {
        val entries = (salesState as? UiState.Success)?.data.orEmpty()
        if (entries.isEmpty()) {
            sheetUploadState = SheetUploadUiState.Error("Add at least one invoice before uploading.")
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            sheetUploadState = SheetUploadUiState.Error("Unable to authorize without an active screen.")
            return
        }
        pendingUpdateExisting = updateExisting
        sheetUploadState = SheetUploadUiState.InProgress("Connecting to Google Drive…")

        val requestBuilder = AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(GoogleSheetsUploader.DRIVE_FILE_SCOPE)))
        if (currentUserEmail.isNotBlank()) {
            requestBuilder.setAccount(android.accounts.Account(currentUserEmail, "com.google"))
        }

        Identity.getAuthorizationClient(activity)
            .authorize(requestBuilder.build())
            .addOnSuccessListener { authResult ->
                val pendingIntent = authResult.pendingIntent
                if (authResult.hasResolution() && pendingIntent != null) {
                    try {
                        authResolutionLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } catch (e: Exception) {
                        sheetUploadState = SheetUploadUiState.Error(
                            e.localizedMessage ?: "Could not open Google permission dialog."
                        )
                    }
                } else {
                    val token = authResult.accessToken
                    if (token.isNullOrBlank()) {
                        sheetUploadState = SheetUploadUiState.Error("Unable to get Google Drive token. Please retry.")
                    } else {
                        executeUploadWithToken(token, updateExisting)
                    }
                }
            }
            .addOnFailureListener { e ->
                sheetUploadState = SheetUploadUiState.Error(
                    e.localizedMessage ?: "Google Drive authorization failed. Check Play Services and retry."
                )
            }
    }

    fun openSheetInBrowser(sheet: UploadedSheetInfo) {
        val safeUrl = UploadedSheetsStore.sanitizeSheetUrl(sheet.webViewLink, sheet.spreadsheetId)
        if (safeUrl.isBlank()) {
            viewModel.notifyMessage("Invalid Google Sheet link.")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.notifyMessage("No browser or Google Sheets app found to open this link.")
        }
    }

    fun shareSheetLink(sheet: UploadedSheetInfo) {
        val safeUrl = UploadedSheetsStore.sanitizeSheetUrl(sheet.webViewLink, sheet.spreadsheetId)
        if (safeUrl.isBlank()) {
            viewModel.notifyMessage("Invalid Google Sheet link.")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_SUBJECT,
                "GST Sales Register - ${GstCalculator.formatMonthTitle(selectedMonthKey)}",
            )
            putExtra(
                Intent.EXTRA_TEXT,
                "${sheet.title}\n$safeUrl",
            )
        }
        context.startActivity(Intent.createChooser(intent, "Share Google Sheet link"))
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            // Bottom action bar: Search + View Toggle + Add Sale
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            placeholder = {
                                Text(
                                    text = "Search bill…",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = "Search bills",
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(R.string.cd_clear_search),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_sales_input"),
                        )

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleViewMode() },
                                modifier = Modifier.testTag("toggle_view_mode_button"),
                            ) {
                                Icon(
                                    imageVector = if (viewMode == RegisterViewMode.TABLE) {
                                        Icons.Outlined.ViewAgenda
                                    } else {
                                        Icons.Outlined.TableChart
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_view),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        Button(
                            onClick = {
                                editingEntry = null
                                showEditorSheet = true
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_sale_fab"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_add_sale),
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isWide = maxWidth >= 840.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isWide) Modifier.widthIn(max = 1280.dp) else Modifier.fillMaxWidth())
                    .align(Alignment.TopCenter)
                    .padding(horizontal = if (isWide) 20.dp else 5.dp),
            ) {
                // Centered Tata-Tea-inspired Brand Header: RAJESH [🌿] STORE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("open_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    // Prominent centered wordmark with fresh green tea leaf logo between RAJESH and STORE
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "RAJESH",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (isWide) 24.sp else 20.sp,
                                letterSpacing = 1.6.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(7.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF18432F),
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.5.dp, Color(0xFFC9A44C)),
                            modifier = Modifier.size(if (isWide) 46.dp else 40.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.img_rajesh_tea_leaf_1797616788070),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = 1.42f
                                        scaleY = 1.42f
                                    },
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "STORE",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (isWide) 24.sp else 20.sp,
                                letterSpacing = 1.6.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }

                    IconButton(
                        onClick = {
                            sheetUploadState = SheetUploadUiState.Idle
                            showExportSheet = true
                        },
                        modifier = Modifier.testTag("open_export_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = stringResource(R.string.cd_export_excel),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // Compact Month Selector Strip
                MonthSelectorStrip(
                    monthKey = selectedMonthKey,
                    onPrev = { viewModel.shiftMonth(-1) },
                    onNext = { viewModel.shiftMonth(1) },
                    onJumpToday = { viewModel.jumpToCurrentMonth() },
                )

                Spacer(Modifier.height(6.dp))

                // Clean plain Top Tax & ITC Matrix with inline editable Opening ITC, ITC during month, and RCM
                TopTaxAndItcMatrixCard(
                    monthKey = selectedMonthKey,
                    summary = summary,
                    reconciliation = itcReconciliation,
                    rcmFocusRequester = rcmFocusRequester,
                    onSaveRcmTaxable = { taxable ->
                        viewModel.saveRcmTaxable(taxable) { ok, err ->
                            if (!ok) viewModel.notifyMessage(err ?: "Unable to save RCM amount.")
                        }
                    },
                    onSaveOpeningItc = { cgst, sgst, igst ->
                        viewModel.saveOpeningItc(cgst, sgst, igst) { ok, err ->
                            if (!ok) viewModel.notifyMessage(err ?: "Unable to save Opening ITC.")
                        }
                    },
                    onSaveMonthItc = { cgst, sgst, igst ->
                        viewModel.saveMonthItcDirect(cgst, sgst, igst) { ok, err ->
                            if (!ok) viewModel.notifyMessage(err ?: "Unable to save ITC during month.")
                        }
                    },
                )

                Spacer(Modifier.height(6.dp))

                // Main Content Area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 6.dp),
                ) {
                    when (val state = salesState) {
                        is UiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        is UiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Couldn't load monthly register",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(onClick = { viewModel.retry() }) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                        }

                        is UiState.Success -> {
                            if (state.data.isEmpty()) {
                                EmptyMonthState(
                                    onAddClick = {
                                        editingEntry = null
                                        showEditorSheet = true
                                    },
                                )
                            } else if (filteredSales.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "No matching invoices",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    TextButton(onClick = { viewModel.setSearchQuery("") }) {
                                        Text("Clear search")
                                    }
                                }
                            } else if (viewMode == RegisterViewMode.TABLE) {
                                RegisterSpreadsheetTable(
                                    entries = filteredSales,
                                    itcRecord = itcMonthRecord,
                                    onEditRcm = { focusInlineRcm() },
                                    onEditSale = { entry ->
                                        editingEntry = entry
                                        showEditorSheet = true
                                    },
                                    onDeleteSale = { entry ->
                                        pendingDeleteEntry = entry
                                    },
                                )
                            } else {
                                SalesCardList(
                                    entries = filteredSales,
                                    itcRecord = itcMonthRecord,
                                    onEditRcm = { focusInlineRcm() },
                                    onEditSale = { entry ->
                                        editingEntry = entry
                                        showEditorSheet = true
                                    },
                                    onDeleteSale = { entry ->
                                        pendingDeleteEntry = entry
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        SaleEditorSheet(
            editingEntry = editingEntry,
            monthSummary = summary,
            defaultDate = viewModel.defaultDateForNewEntry(),
            suggestedBillNo = viewModel.suggestNextBillNo(),
            defaultRate = profile?.defaultRate ?: 0.0,
            isSaving = isSaving,
            onDismiss = { showEditorSheet = false },
            onSave = { date, billNo, buyerName, qtyKg, rate, keepOpenForNext, onError ->
                viewModel.saveSale(
                    existingId = editingEntry?.id,
                    date = date,
                    billNo = billNo,
                    buyerName = buyerName,
                    qtyKg = qtyKg,
                    rate = rate,
                ) { ok, err ->
                    if (ok) {
                        if (!keepOpenForNext) showEditorSheet = false
                    } else {
                        onError(err ?: "Save failed.")
                    }
                }
            },
            onDelete = if (editingEntry != null) {
                { entry ->
                    viewModel.deleteSale(entry) { ok ->
                        if (ok) showEditorSheet = false
                    }
                }
            } else null,
        )
    }

    // Confirmation dialog for deleting any row directly from Table or Card view
    val deleteTarget = pendingDeleteEntry
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = {
                Text(
                    "Delete bill ${deleteTarget.billNo} (${GstCalculator.formatQtyWithUnit(deleteTarget.qtyKg)} · ${GstCalculator.formatInrSmart(deleteTarget.totalAmount)})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteEntry = null
                        viewModel.deleteSale(deleteTarget) {}
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_sale_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showExportSheet) {
        GoogleSheetUploadSheet(
            monthKey = selectedMonthKey,
            summary = summary,
            businessName = profile?.businessName.orEmpty(),
            hsnCode = profile?.hsnCode ?: "0902",
            userEmail = currentUserEmail,
            lastUploaded = lastUploadedSheet,
            uploadState = sheetUploadState,
            onDismiss = {
                showExportSheet = false
                sheetUploadState = SheetUploadUiState.Idle
            },
            onUploadNew = { startGoogleSheetUpload(updateExisting = false) },
            onUpdateExisting = { startGoogleSheetUpload(updateExisting = true) },
            onOpenSheet = { sheet -> openSheetInBrowser(sheet) },
            onShareLink = { sheet -> shareSheetLink(sheet) },
            onSaveXlsx = {
                showExportSheet = false
                sheetUploadState = SheetUploadUiState.Idle
                val fileName = ExcelExportWriter.buildFileName(
                    selectedMonthKey,
                    profile?.businessName.orEmpty(),
                    "xlsx",
                )
                saveXlsxLauncher.launch(fileName)
            },
            onShareXlsx = {
                showExportSheet = false
                sheetUploadState = SheetUploadUiState.Idle
                val entries = (salesState as? UiState.Success)?.data.orEmpty()
                scope.launch {
                    try {
                        val (_, uri) = withContext(Dispatchers.IO) {
                            ExcelExportWriter.writeXlsxToCache(
                                context = context,
                                monthKey = selectedMonthKey,
                                entries = entries,
                                profile = profile,
                                itcRecord = itcMonthRecord,
                                purchases = purchases,
                            )
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = ExcelExportWriter.XLSX_MIME_TYPE
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(
                                Intent.EXTRA_SUBJECT,
                                "GST Sales Register - ${GstCalculator.formatMonthTitle(selectedMonthKey)}",
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Excel (.xlsx)"))
                    } catch (e: Exception) {
                        viewModel.notifyMessage("Unable to share Excel file: ${e.localizedMessage ?: "error"}")
                    }
                }
            },
        )
    }

    if (showSettingsSheet) {
        BusinessSettingsSheet(
            profile = profile,
            userEmail = currentUserEmail,
            isSaving = isSaving,
            onDismiss = { showSettingsSheet = false },
            onSaveProfile = { name, gstin, address, defaultRate, prefix, hsn, onError ->
                viewModel.saveProfile(name, gstin, address, defaultRate, prefix, hsn) { ok, err ->
                    if (ok) showSettingsSheet = false else onError(err ?: "Save failed.")
                }
            },
            onSignOut = {
                showSettingsSheet = false
                signOut(credentialManager, scope)
            },
        )
    }
}

@Composable
internal fun CompactOneLineSummaryStrip(
    summary: MonthSummary,
    modifier: Modifier = Modifier,
) {
    val ledger = TeaGstThemeDefaults.ledgerColors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(ledger.heroCardStart, ledger.heroCardEnd),
                )
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("hero_summary_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineKpiCell(
                label = "TAXABLE",
                value = GstCalculator.formatInrSmart(summary.totalTaxable),
                valueColor = ledger.heroOnCard,
                modifier = Modifier.weight(1.22f),
            )
            StripDivider(ledger.heroOnCard)
            OneLineKpiCell(
                label = "TOTAL GST",
                value = GstCalculator.formatInrSmart(summary.totalGst),
                valueColor = ledger.heroGoldAccent,
                modifier = Modifier.weight(1.1f),
            )
            StripDivider(ledger.heroOnCard)
            OneLineKpiCell(
                label = "QTY",
                value = GstCalculator.formatQtyWithUnit(summary.totalQtyKg),
                valueColor = ledger.heroOnCard,
                modifier = Modifier.weight(0.95f),
            )
            StripDivider(ledger.heroOnCard)
            OneLineKpiCell(
                label = "INVOICES",
                value = summary.invoiceCount.toString(),
                valueColor = ledger.heroGoldAccent,
                modifier = Modifier.weight(0.72f),
            )
        }
    }
}

@Composable
private fun OneLineKpiCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val ledger = TeaGstThemeDefaults.ledgerColors
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                letterSpacing = 0.3.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = ledger.heroOnCardMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = LedgerNumberStyle.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StripDivider(tint: Color) {
    VerticalDivider(
        color = tint.copy(alpha = 0.18f),
        modifier = Modifier.height(26.dp),
    )
}

@Composable
private fun MonthSelectorStrip(
    monthKey: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onJumpToday: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrev,
                modifier = Modifier.testTag("prev_month_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_prev_month),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onJumpToday)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = GstCalculator.formatMonthTitle(monthKey),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = GstCalculator.formatFinancialYear(monthKey),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("next_month_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_month),
                )
            }
        }
    }
}

@Composable
private fun SalesCardList(
    entries: List<SaleEntry>,
    itcRecord: ItcMonthRecord?,
    onEditRcm: () -> Unit,
    onEditSale: (SaleEntry) -> Unit,
    onDeleteSale: (SaleEntry) -> Unit,
) {
    val rcmTaxable = itcRecord?.rcmTaxableAmount ?: 0.0
    val rcmIgst = itcRecord?.rcmIgstAmount ?: 0.0
    val rcmBill = itcRecord?.rcmBillNo?.ifBlank { "RCM-GTA" } ?: "RCM-GTA"
    val rcmDate = itcRecord?.rcmDate.orEmpty()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        // Sl No 0 — RCM Freight (GTA @ 5% IGST)
        item(key = "rcm_card_0") {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditRcm)
                    .testTag("rcm_card_0"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "#0",
                                style = LedgerNumberStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "$rcmBill · GTA Freight",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (rcmTaxable > 0.0 || rcmIgst > 0.0) {
                                    "Taxable ${GstCalculator.formatInrSmart(rcmTaxable, false)} · IGST ${GstCalculator.formatInrSmart(rcmIgst, false)}"
                                } else {
                                    "Tap to enter RCM taxable at top"
                                },
                                style = LedgerNumberStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = onEditRcm) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit RCM taxable amount",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        itemsIndexed(
            items = entries,
            key = { _, item -> item.id.ifBlank { "${item.date}_${item.billNo}" } },
        ) { index, entry ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditSale(entry) }
                    .testTag("sale_card_$index"),
            ) {
                Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = LedgerNumberStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = entry.billNo,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = GstCalculator.formatDisplayDate(entry.date),
                                    style = LedgerNumberStyle.copy(fontSize = 15.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onEditSale(entry) },
                                modifier = Modifier.testTag("edit_sale_card_$index"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit ${entry.billNo}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSale(entry) },
                                modifier = Modifier.testTag("delete_sale_card_$index"),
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
                    if (entry.buyerName.isNotBlank()) {
                        Text(
                            text = entry.buyerName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${GstCalculator.formatQty(entry.qtyKg)} Kg × ${GstCalculator.formatInrSmart(entry.rate)}",
                                style = LedgerNumberStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Tax ${GstCalculator.formatInrSmart(entry.taxableAmount, false)} · C ${GstCalculator.formatInrSmart(entry.cgstAmount, false)} · S ${GstCalculator.formatInrSmart(entry.sgstAmount, false)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = GstCalculator.formatInrSmart(entry.totalAmount),
                            style = LedgerNumberStyle.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMonthState(onAddClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_ledger_1797612032239),
            contentDescription = stringResource(R.string.cd_empty_ledger),
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .clip(MaterialTheme.shapes.large),
            contentScale = ContentScale.FillWidth,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.empty_month_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.empty_month_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        FilledTonalButton(
            onClick = onAddClick,
            modifier = Modifier.testTag("empty_add_sale_button"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.add_sale))
        }
    }
}

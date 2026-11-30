package com.example.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.annotation.StringRes
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationWithSchedules
import com.example.export.ReportExporter
import com.example.export.ReportFormat
import com.example.export.ReportRange
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.ui.components.AddEditMedicationSheet
import com.example.ui.components.AdjustDosageDialog
import com.example.ui.components.ConditionEditorDialog
import com.example.ui.components.ConditionManagerDialog
import com.example.ui.components.CustomDoseDialog
import com.example.ui.components.DelayDoseDialog
import com.example.ui.components.DeleteMedicationConfirmDialog
import com.example.ui.components.DoseCheckInDialog
import com.example.ui.components.DoubleDoseWarningDialog
import com.example.ui.components.ExportReportDialog
import com.example.ui.components.ExtraBoosterDoseDialog
import com.example.ui.components.ImportBackupConfirmDialog
import com.example.ui.components.LogRetroactiveDoseDialog
import com.example.ui.components.QuickDosePickerDialog
import com.example.ui.components.QuickRefillDialog
import com.example.ui.components.ReconcileSupplyDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MedsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.state.TodayDoseItem
import com.example.util.DateTimeFormatters

const val ROUTE_TODAY = "today"
const val ROUTE_MEDS = "meds"
const val ROUTE_HISTORY = "history"
const val ROUTE_SETTINGS = "settings"

private data class NavDestinationItem(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NavDestinations = listOf(
    NavDestinationItem(ROUTE_TODAY, R.string.nav_today, Icons.Rounded.Today, Icons.Outlined.Today),
    NavDestinationItem(ROUTE_MEDS, R.string.nav_meds, Icons.Rounded.Medication, Icons.Outlined.Medication),
    NavDestinationItem(ROUTE_HISTORY, R.string.nav_history, Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    NavDestinationItem(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun SageDoseRoot(viewModel: SageDoseViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { NavDestinations.size })
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = pagerState.currentPage != 0) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(0)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var canScheduleExactAlarms by remember {
        mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = NotificationHelper.hasNotificationPermission(context)
                val updatedExact = ReminderScheduler.canScheduleExactAlarms(context)
                if (!canScheduleExactAlarms && updatedExact) {
                    viewModel.rescheduleAllReminders()
                }
                canScheduleExactAlarms = updatedExact
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || NotificationHelper.hasNotificationPermission(context)
    }

    val needsExactAlarmPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms
    val launchExactAlarmSettings: () -> Unit = {
        runCatching {
            context.startActivity(ReminderScheduler.createExactAlarmSettingsIntent(context))
        }
    }

    // Modal state
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingMedication by remember { mutableStateOf<MedicationWithSchedules?>(null) }
    var adjustingMedication by remember { mutableStateOf<MedicationEntity?>(null) }
    var refillingMedication by remember { mutableStateOf<MedicationEntity?>(null) }
    var reconcilingMedication by remember { mutableStateOf<MedicationEntity?>(null) }
    var deletingMedication by remember { mutableStateOf<MedicationEntity?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showExtraBoosterDialog by remember { mutableStateOf(false) }
    var showConditionManager by remember { mutableStateOf(false) }
    var showCreateConditionEditor by remember { mutableStateOf(false) }
    var editingConditionProfile by remember { mutableStateOf<ConditionProfileEntity?>(null) }
    var retroactiveTargetDateIso by remember { mutableStateOf<String?>(null) }
    var customDoseTarget by remember { mutableStateOf<TodayDoseItem?>(null) }
    var checkInTarget by remember { mutableStateOf<Pair<IntakeLogEntity, String>?>(null) }

    // Pending SAF export selection
    var pendingExportRange by remember { mutableStateOf(ReportRange.LAST_30_DAYS) }
    var pendingExportConditionKey by remember { mutableStateOf<String?>(null) }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.exportReportToUri(uri, pendingExportRange, ReportFormat.PDF, pendingExportConditionKey)
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportReportToUri(uri, pendingExportRange, ReportFormat.CSV, pendingExportConditionKey)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadBackupPreviewFromUri(uri)
        }
    }

    // Snackbar with Undo for dose logging
    LaunchedEffect(state.pendingUndo) {
        val undoEvent = state.pendingUndo ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = undoEvent.message,
            actionLabel = context.getString(R.string.action_undo),
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoLastDose()
        } else {
            viewModel.clearPendingUndo()
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        viewModel.clearSnackbarMessage()
    }

    LaunchedEffect(state.pendingOpenExtraDose, state.medications) {
        if (state.pendingOpenExtraDose && state.medications.isNotEmpty()) {
            showExtraBoosterDialog = true
            viewModel.consumePendingExtraDose()
        }
    }

    fun navigateToPage(index: Int) {
        coroutineScope.launch {
            pagerState.animateScrollToPage(index)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = pagerState.currentPage == 0 && state.medications.isNotEmpty(),
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    FloatingActionButton(
                        onClick = {
                            editingMedication = null
                            showAddEditSheet = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("today_fab_add_medication")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Medication")
                    }
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp
                    ) {
                        NavDestinations.forEachIndexed { index, dest ->
                            val selected = pagerState.targetPage == index
                            val destLabel = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToPage(index) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = destLabel
                                    )
                                },
                                label = { Text(destLabel) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_item_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NavDestinations.forEachIndexed { index, dest ->
                            val selected = pagerState.targetPage == index
                            val destLabel = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToPage(index) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = destLabel
                                    )
                                },
                                label = { Text(destLabel) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("rail_item_${dest.route}")
                            )
                        }
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("main_tab_pager")
                ) { page ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 720.dp)
                        ) {
                            when (page) {
                                0 -> TodayScreen(
                                state = state,
                                needsNotificationPermission = !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                needsExactAlarmPermission = needsExactAlarmPermission,
                                onRequestExactAlarmPermission = launchExactAlarmSettings,
                                onTakeDose = { item, amount ->
                                    viewModel.markDose(item, IntakeStatus.TAKEN, actualDoseAmount = amount)
                                },
                                onSkipDose = { item -> viewModel.markDose(item, IntakeStatus.SKIPPED) },
                                onUndoDose = { item ->
                                    item.log?.let { viewModel.undoSpecificLog(it) }
                                },
                                onUndoBoosterLog = { log ->
                                    viewModel.undoSpecificLog(log)
                                },
                                onDelayDose = { item ->
                                    viewModel.requestOpenDelayForSchedule(item.schedule.id)
                                },
                                onOpenCustomDose = { item ->
                                    customDoseTarget = item
                                },
                                onOpenExtraBooster = {
                                    showExtraBoosterDialog = true
                                },
                                onOpenCheckIn = { log, medName ->
                                    checkInTarget = log to medName
                                },
                                onLogYesterdayTake = { item, amount ->
                                    viewModel.logYesterdayDose(item, IntakeStatus.TAKEN, actualDoseAmount = amount)
                                },
                                onLogYesterdaySkip = { item ->
                                    viewModel.logYesterdayDose(item, IntakeStatus.SKIPPED)
                                },
                                onOpenRefill = { med -> refillingMedication = med },
                                onAddMedication = {
                                    editingMedication = null
                                    showAddEditSheet = true
                                }
                            )

                                1 -> MedsScreen(
                                    state = state,
                                    onAddMedication = {
                                        editingMedication = null
                                        showAddEditSheet = true
                                    },
                                    onEditMedication = { medWithSchedules ->
                                        editingMedication = medWithSchedules
                                        showAddEditSheet = true
                                    },
                                    onAdjustDosage = { med -> adjustingMedication = med },
                                    onLogRefill = { med -> refillingMedication = med },
                                    onReconcileSupply = { med -> reconcilingMedication = med },
                                    onDeleteMedication = { med -> deletingMedication = med }
                                )

                                2 -> HistoryScreen(
                                    state = state,
                                    onSelectDate = { iso -> viewModel.selectHistoryDate(iso) },
                                    onSelectConditionFilter = { key -> viewModel.selectHistoryConditionFilter(key) },
                                    onSelectMedFilter = { medId -> viewModel.selectHistoryMedicationFilter(medId) },
                                    onOpenExportReport = { showExportDialog = true },
                                    onOpenLogMissedForDate = { iso -> retroactiveTargetDateIso = iso },
                                    onOpenCheckIn = { log, medName -> checkInTarget = log to medName },
                                    onDeleteHistoryLog = { log -> viewModel.undoSpecificLog(log) }
                                )

                                else -> SettingsScreen(
                                    state = state,
                                    needsExactAlarmPermission = needsExactAlarmPermission,
                                    onRequestExactAlarmPermission = launchExactAlarmSettings,
                                    onSelectTheme = { mode -> viewModel.setThemeMode(mode) },
                                    onSelectColorPalette = { palette -> viewModel.setColorPalette(palette) },
                                    onToggleUseDynamicColor = { enabled -> viewModel.setUseDynamicColor(enabled) },
                                    onToggleAmoledDark = { enabled -> viewModel.setAmoledDark(enabled) },
                                    onSelectHeadingStyle = { style -> viewModel.setHeadingStyle(style) },
                                    onSaveCustomPalette = { p, s, t -> viewModel.setCustomPaletteColors(p, s, t) },
                                    onSelectSound = { option -> viewModel.selectNotificationSound(option) },
                                    onSendTestReminder = {
                                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            viewModel.sendTestReminder()
                                        }
                                    },
                                    onToggleShowExactRandomizedTime = { show ->
                                        viewModel.setShowExactRandomizedTime(show)
                                    },
                                    onToggleStickyReminders = { enabled ->
                                        viewModel.setStickyRemindersEnabled(enabled)
                                    },
                                    onSelectRepeatNudgeMinutes = { mins ->
                                        viewModel.setRepeatNudgeMinutes(mins)
                                    },
                                    onSelectDoubleDoseGuardMinutes = { mins ->
                                        viewModel.setDoubleDoseGuardMinutes(mins)
                                    },
                                    onUpdateRefillAlertTime = { h, m ->
                                        viewModel.setRefillAlertTime(h, m)
                                    },
                                    onOpenConditionManager = { showConditionManager = true },
                                    onOpenDoctorReport = { showExportDialog = true },
                                    onExportJsonBackup = {
                                        val stamp = DateTimeFormatters.todayIsoDate().replace("-", "")
                                        exportBackupLauncher.launch("SageDose_Backup_$stamp.json")
                                    },
                                    onImportJsonBackup = {
                                        importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Medication Bottom Sheet
    if (showAddEditSheet) {
        AddEditMedicationSheet(
            existing = editingMedication,
            conditionProfiles = state.conditionProfiles,
            onCreateCondition = { condName, responses, triggers, onCreated ->
                viewModel.saveConditionProfile(
                    existingStableKey = null,
                    name = condName,
                    responseTags = responses,
                    triggerTags = triggers,
                    onSaved = onCreated
                )
            },
            onDismiss = {
                showAddEditSheet = false
                editingMedication = null
            },
            onSave = { entity, times ->
                viewModel.saveMedication(entity, times)
                showAddEditSheet = false
                editingMedication = null
            }
        )
    }

    // Adjust Dosage Dialog
    adjustingMedication?.let { med ->
        AdjustDosageDialog(
            medication = med,
            onDismiss = { adjustingMedication = null },
            onConfirm = { newAmt, newMaxAmt, newUnit, newStrength, newHalfSteps, newSupplyPerDose, reason ->
                viewModel.adjustDosage(
                    medication = med,
                    newAmount = newAmt,
                    newMaxAmount = newMaxAmt,
                    newUnit = newUnit,
                    newStrengthPerUnit = newStrength,
                    newAllowHalfSteps = newHalfSteps,
                    newSupplyPerDose = newSupplyPerDose,
                    reason = reason
                )
                adjustingMedication = null
            }
        )
    }

    // Quick Refill Dialog
    refillingMedication?.let { med ->
        QuickRefillDialog(
            medication = med,
            onDismiss = { refillingMedication = null },
            onConfirm = { added ->
                viewModel.logRefill(med, added)
                refillingMedication = null
            }
        )
    }

    // Delete Medication Confirm Dialog
    deletingMedication?.let { med ->
        DeleteMedicationConfirmDialog(
            medication = med,
            onDismiss = { deletingMedication = null },
            onConfirmDelete = {
                viewModel.deleteMedication(med)
                deletingMedication = null
            }
        )
    }

    // Doctor Report Export Dialog (PDF & CSV via SAF or Share Sheet, with optional Condition Scope)
    if (showExportDialog) {
        val activeConditionKeys = state.medications
            .flatMap { ConditionTagResolver.parseConditionKeys(it.medication.conditionKeysCsv) }
            .toSet()
        ExportReportDialog(
            conditionProfiles = state.conditionProfiles,
            activeConditionKeys = activeConditionKeys,
            initialConditionKey = state.historyDashboard.selectedConditionFilterKey,
            onDismiss = { showExportDialog = false },
            onSaveToFiles = { range, format, conditionKey ->
                pendingExportRange = range
                pendingExportConditionKey = conditionKey
                showExportDialog = false
                val condName = conditionKey?.let { key ->
                    state.conditionProfiles.firstOrNull { it.stableKey == key }?.name
                }
                val fileName = ReportExporter.suggestedFileName(range, format, condName)
                when (format) {
                    ReportFormat.PDF -> createPdfLauncher.launch(fileName)
                    ReportFormat.CSV -> createCsvLauncher.launch(fileName)
                }
            },
            onShareReport = { range, format, conditionKey ->
                showExportDialog = false
                viewModel.prepareShareReportIntent(range, format, conditionKey) { shareIntent ->
                    context.startActivity(Intent.createChooser(shareIntent, "Share Doctor Visit Report"))
                }
            }
        )
    }

    // Backup Import Confirmation Dialog
    state.pendingImportPreview?.let { preview ->
        ImportBackupConfirmDialog(
            preview = preview,
            onDismiss = { viewModel.dismissImportPreview() },
            onConfirmRestore = { viewModel.confirmImportBackup() }
        )
    }

    // Retroactive Missed Dose Dialog (from History tab)
    retroactiveTargetDateIso?.let { targetIso ->
        LogRetroactiveDoseDialog(
            targetDateIso = targetIso,
            medications = state.medications,
            initialMedicationId = state.historyDashboard.selectedMedicationFilterId,
            onDismiss = { retroactiveTargetDateIso = null },
            onConfirm = { med, schedId, schedH, schedM, actH, actM, status, amount, deduct, note ->
                viewModel.logRetroactiveDose(
                    medication = med,
                    scheduleId = schedId,
                    scheduledDateIso = targetIso,
                    scheduledHour = schedH,
                    scheduledMinute = schedM,
                    actualHour = actH,
                    actualMinute = actM,
                    status = status,
                    actualDoseAmount = amount,
                    deductSupply = deduct,
                    note = note
                )
                retroactiveTargetDateIso = null
            }
        )
    }

    // Delay Dose Dialog (opened from Today card or notification "Delay..." action)
    val delayTargetItem = state.pendingDelayScheduleId?.let { targetSchedId ->
        state.todayDoses.firstOrNull { it.schedule.id == targetSchedId }
    }
    if (delayTargetItem != null) {
        DelayDoseDialog(
            item = delayTargetItem,
            onDismiss = { viewModel.dismissDelayDialog() },
            onConfirmDelay = { delayMinutes ->
                viewModel.delayDose(delayTargetItem, delayMinutes)
            },
            onClearDelay = {
                viewModel.clearDoseDelay(delayTargetItem)
            }
        )
    }

    // Custom Dose Amount Dialog (from Today card)
    customDoseTarget?.let { target ->
        CustomDoseDialog(
            medication = target.medication,
            onDismiss = { customDoseTarget = null },
            onConfirmAmount = { chosenAmount ->
                viewModel.markDose(target, IntakeStatus.TAKEN, actualDoseAmount = chosenAmount)
                customDoseTarget = null
            }
        )
    }

    // Quick Dose Picker Dialog (deep-linked from notification "Take..." on variable-dose meds)
    val quickTakeTargetItem = state.pendingQuickTakeScheduleId?.let { targetSchedId ->
        state.todayDoses.firstOrNull { it.schedule.id == targetSchedId }
    }
    if (quickTakeTargetItem != null) {
        val quickPromptConfig = remember(quickTakeTargetItem.medication, state.conditionProfiles) {
            ConditionTagResolver.resolveCheckInPrompt(quickTakeTargetItem.medication, state.conditionProfiles)
        }
        QuickDosePickerDialog(
            item = quickTakeTargetItem,
            promptConfig = quickPromptConfig,
            onDismiss = { viewModel.dismissQuickTakeDialog() },
            onTakeAmount = { chosenAmount, tags, triggers ->
                viewModel.markDose(
                    item = quickTakeTargetItem,
                    status = IntakeStatus.TAKEN,
                    actualDoseAmount = chosenAmount,
                    feelTags = tags,
                    triggerTags = triggers
                )
            },
            onOpenDelay = {
                viewModel.requestOpenDelayForSchedule(quickTakeTargetItem.schedule.id)
            },
            onSkip = {
                viewModel.markDose(quickTakeTargetItem, IntakeStatus.SKIPPED)
            }
        )
    }

    // Double-Dose Safety Guard Dialog
    state.pendingDoubleDoseWarning?.let { warning ->
        DoubleDoseWarningDialog(
            warning = warning,
            guardMinutes = state.preferences.doubleDoseGuardMinutes,
            onDismiss = { viewModel.dismissDoubleDoseWarning() },
            onConfirmAnyway = { viewModel.confirmDoubleDoseWarning() }
        )
    }

    // Bottle / Inhaler Puff Counter Check (Reconcile Supply) Dialog
    reconcilingMedication?.let { med ->
        ReconcileSupplyDialog(
            medication = med,
            forecast = state.refillForecastsByMed[med.id],
            onDismiss = { reconcilingMedication = null },
            onConfirmExactCount = { exactCount ->
                viewModel.reconcileSupply(med, exactCount)
                reconcilingMedication = null
            }
        )
    }

    // Quick Unscheduled Rescue / PRN / Extra Booster Dose Dialog
    if (showExtraBoosterDialog && state.medications.isNotEmpty()) {
        ExtraBoosterDoseDialog(
            medications = state.medications,
            conditionProfiles = state.conditionProfiles,
            onDismiss = { showExtraBoosterDialog = false },
            onConfirmBooster = { med, amount, tags, triggers, note ->
                viewModel.logExtraBoosterDose(
                    medication = med,
                    actualDoseAmount = amount,
                    tags = tags,
                    triggerTags = triggers,
                    note = note
                )
                showExtraBoosterDialog = false
            }
        )
    }

    // Dynamic Condition-Aware Check-In & Logged-Dose Modification Dialog
    val activeCheckInTarget = checkInTarget ?: state.pendingCheckInTarget
    activeCheckInTarget?.let { (log, medName) ->
        val med = state.medications.firstOrNull { it.medication.id == log.medicationId }?.medication
        val promptConfig = remember(med, state.conditionProfiles) {
            ConditionTagResolver.resolveCheckInPrompt(med, state.conditionProfiles)
        }
        DoseCheckInDialog(
            log = log,
            medicationName = medName,
            promptConfig = promptConfig,
            medication = med,
            onSaveCustomTagToCondition = { stableKey, tag, isTrigger ->
                viewModel.addQuickTagToCondition(stableKey, tag, isTrigger)
            },
            onDismiss = {
                checkInTarget = null
                viewModel.dismissPendingCheckIn()
            },
            onSaveCheckIn = { tags, triggers, note, modifiedDose ->
                viewModel.updateLogCheckIn(log.id, tags, triggers, note, modifiedDose)
                checkInTarget = null
            }
        )
    }

    // Conditions & Check-In Tag Manager Dialog
    if (showConditionManager) {
        ConditionManagerDialog(
            profiles = state.conditionProfiles,
            onDismiss = { showConditionManager = false },
            onCreateNew = { showCreateConditionEditor = true },
            onEditCondition = { profile -> editingConditionProfile = profile }
        )
    }

    // Create / Edit Condition Profile Dialog
    if (showCreateConditionEditor || editingConditionProfile != null) {
        val target = editingConditionProfile
        ConditionEditorDialog(
            existing = target,
            onDismiss = {
                showCreateConditionEditor = false
                editingConditionProfile = null
            },
            onSave = { existingKey, name, responses, triggers ->
                viewModel.saveConditionProfile(
                    existingStableKey = existingKey,
                    name = name,
                    responseTags = responses,
                    triggerTags = triggers
                )
                showCreateConditionEditor = false
                editingConditionProfile = null
            },
            onResetBuiltIn = if (target?.isBuiltIn == true) {
                { key ->
                    viewModel.resetBuiltInCondition(key)
                    editingConditionProfile = null
                }
            } else null,
            onDeleteCustom = if (target != null && !target.isBuiltIn) {
                { key ->
                    viewModel.deleteCustomCondition(key)
                    editingConditionProfile = null
                }
            } else null
        )
    }
}

package com.example.ui

import android.app.Application
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SageDoseApp
import com.example.data.local.UserPreferences
import com.example.data.model.AppColorPalette
import com.example.data.model.BuiltInConditions
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.HeadingStyle
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationWithSchedules
import com.example.data.model.ThemeMode
import com.example.data.repository.ScheduleTimeInput
import com.example.domain.DoubleDoseGuard
import com.example.domain.RefillForecastEngine
import com.example.domain.YesterdayCatchUpEvaluator
import com.example.export.BackupManager
import com.example.export.ClinicalReportData
import com.example.export.ParsedBackupPreview
import com.example.export.ReportExporter
import com.example.export.ReportFormat
import com.example.export.ReportRange
import com.example.notifications.NotificationHelper
import com.example.notifications.SoundOption
import com.example.ui.state.DailyAdherencePoint
import com.example.ui.state.DoseSlotState
import com.example.ui.state.DoubleDoseAction
import com.example.ui.state.GentleMomentumSummary
import com.example.ui.state.HeatmapLevel
import com.example.ui.state.HistoryLogRow
import com.example.ui.state.LowSupplyAlertItem
import com.example.ui.state.PendingDoubleDoseWarning
import com.example.ui.state.SageDoseUiState
import com.example.ui.state.ThirtyDayDashboardState
import com.example.ui.state.TodayDoseItem
import com.example.ui.state.TodayMedicationIntakeSummary
import com.example.ui.state.UndoEvent
import com.example.util.DateTimeFormatters
import com.example.util.DoseSlotMatcher
import com.example.util.DoseSupplyCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

class SageDoseViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SageDoseApp
    private val repository = app.medicationRepository
    private val prefsRepo = app.preferencesRepository
    private val scheduler = app.reminderScheduler
    private val refillForecastEngine = RefillForecastEngine()
    private val doubleDoseGuard = DoubleDoseGuard()
    private val yesterdayCatchUpEvaluator = YesterdayCatchUpEvaluator()

    private val selectedHistoryDate = MutableStateFlow(DateTimeFormatters.todayIsoDate())
    private val selectedMedFilterId = MutableStateFlow<Long?>(null)
    private val selectedConditionFilterKey = MutableStateFlow<String?>(null)
    private val availableSounds = MutableStateFlow<List<SoundOption>>(emptyList())
    private val pendingImportPreview = MutableStateFlow<ParsedBackupPreview?>(null)
    private val pendingDelayScheduleId = MutableStateFlow<Long?>(null)
    private val pendingQuickTakeScheduleId = MutableStateFlow<Long?>(null)
    private val pendingCheckInLogId = MutableStateFlow<Long?>(null)
    private val pendingOpenExtraDose = MutableStateFlow(false)
    private val pendingDoubleDoseWarning = MutableStateFlow<PendingDoubleDoseWarning?>(null)
    private val pendingUndo = MutableStateFlow<UndoEvent?>(null)
    private val snackbarMessage = MutableStateFlow<String?>(null)

    private var previewRingtone: Ringtone? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureBuiltInConditionsSeeded()
            repository.repairOrphanedScheduledLogs()
            availableSounds.value = NotificationHelper.loadSystemNotificationSounds(app)
        }
    }

    private data class CoreDataBundle(
        val meds: List<MedicationWithSchedules>,
        val logs: List<IntakeLogEntity>,
        val adjustments: List<DosageAdjustmentEntity>,
        val prefs: UserPreferences,
        val conditions: List<ConditionProfileEntity>
    )

    private data class EphemeralUiState(
        val selectedDate: String,
        val filterMedId: Long?,
        val filterConditionKey: String?,
        val sounds: List<SoundOption>,
        val importPreview: ParsedBackupPreview?,
        val delayScheduleId: Long?,
        val quickTakeScheduleId: Long?,
        val checkInLogId: Long?,
        val openExtraDose: Boolean,
        val doubleDoseWarning: PendingDoubleDoseWarning?,
        val undoEvent: UndoEvent?,
        val message: String?
    )

    private val coreFlow = combine(
        repository.activeMedications,
        repository.allIntakeLogs,
        repository.allDosageAdjustments,
        prefsRepo.preferencesFlow,
        repository.conditionProfiles
    ) { meds, logs, adjustments, prefs, conditions ->
        CoreDataBundle(
            meds = meds,
            logs = logs,
            adjustments = adjustments,
            prefs = prefs,
            conditions = conditions.ifEmpty { BuiltInConditions.defaults }
        )
    }

    private val ephemeralFlow = combine(
        selectedHistoryDate,
        selectedMedFilterId,
        availableSounds,
        pendingImportPreview,
        pendingUndo
    ) { selDate, filterId, sounds, preview, undo ->
        EphemeralUiState(selDate, filterId, null, sounds, preview, null, null, null, false, null, undo, null)
    }.combine(selectedConditionFilterKey) { state, condKey ->
        state.copy(filterConditionKey = condKey)
    }.combine(snackbarMessage) { state, msg ->
        state.copy(message = msg)
    }.combine(pendingDelayScheduleId) { state, delayId ->
        state.copy(delayScheduleId = delayId)
    }.combine(pendingQuickTakeScheduleId) { state, quickTakeId ->
        state.copy(quickTakeScheduleId = quickTakeId)
    }.combine(pendingCheckInLogId) { state, checkInId ->
        state.copy(checkInLogId = checkInId)
    }.combine(pendingOpenExtraDose) { state, openExtra ->
        state.copy(openExtraDose = openExtra)
    }.combine(pendingDoubleDoseWarning) { state, warning ->
        state.copy(doubleDoseWarning = warning)
    }

    val uiState: StateFlow<SageDoseUiState> = combine(coreFlow, ephemeralFlow) { core, eph ->
        val nowMillis = System.currentTimeMillis()
        val yesterdayCatchUp = yesterdayCatchUpEvaluator.evaluate(
            medications = core.meds,
            allLogs = core.logs,
            nowMillis = nowMillis
        )
        val todayIso = yesterdayCatchUp.todayIsoDate
        val yesterdayIso = yesterdayCatchUp.yesterdayIsoDate
        val todayLogs = core.logs.filter { it.scheduledDate == todayIso }
        val logsByMed = core.logs.groupBy { it.medicationId }
        val medLookup = core.meds.associateBy { it.medication.id }

        // Last Taken log per medication for live elapsed timer & Double-Dose Guard
        val lastTakenByMed = buildMap<Long, IntakeLogEntity> {
            for (medWithSchedules in core.meds) {
                val medId = medWithSchedules.medication.id
                val latest = logsByMed[medId]
                    .orEmpty()
                    .filter { it.status == IntakeStatus.TAKEN }
                    .maxByOrNull { it.actualTimestampMillis }
                if (latest != null) {
                    put(medId, latest)
                }
            }
        }

        // Consumption-Continuous Refill Forecasts (Typical 14d actual + Max-Dose worst case)
        val refillForecastsByMed = core.meds.associate { medWithSchedules ->
            val med = medWithSchedules.medication
            val enabledCount = medWithSchedules.schedules.count { it.isEnabled }.coerceAtLeast(1)
            val forecast = refillForecastEngine.forecast(
                medication = med,
                enabledScheduleCount = enabledCount,
                medicationLogs = logsByMed[med.id].orEmpty(),
                nowMillis = nowMillis
            )
            med.id to forecast
        }

        // Build Today's Dose Queue
        val todayDoses = mutableListOf<TodayDoseItem>()
        for (medWithSchedules in core.meds) {
            val med = medWithSchedules.medication
            val lastTakenTs = lastTakenByMed[med.id]?.actualTimestampMillis
            val validScheduleIds = medWithSchedules.schedules.map { it.id }.toSet()
            val medTodayLogs = todayLogs.filter { it.medicationId == med.id }
            for (schedule in medWithSchedules.schedules.filter { it.isEnabled }) {
                val matchingLog = DoseSlotMatcher.findMatchingLog(
                    dayLogsForMedication = medTodayLogs,
                    schedule = schedule,
                    validScheduleIds = validScheduleIds
                )
                val slotState = when (matchingLog?.status) {
                    IntakeStatus.TAKEN -> DoseSlotState.TAKEN
                    IntakeStatus.SKIPPED -> DoseSlotState.SKIPPED
                    else -> DoseSlotState.PENDING
                }
                val windowLabel = DateTimeFormatters.formatWindowRange(
                    schedule.hour,
                    schedule.minute,
                    med.jitterMinutes
                )
                val schedLabel = DateTimeFormatters.formatTime12h(schedule.hour, schedule.minute)
                val bucket = DateTimeFormatters.timeOfDayBucket(schedule.hour)
                todayDoses.add(
                    TodayDoseItem(
                        medication = med,
                        schedule = schedule,
                        state = slotState,
                        log = matchingLog,
                        bucket = bucket,
                        windowRangeLabel = windowLabel,
                        scheduledTimeLabel = schedLabel,
                        lastTakenMillis = lastTakenTs
                    )
                )
            }
        }
        todayDoses.sortWith(compareBy<TodayDoseItem> { it.schedule.hour }.thenBy { it.schedule.minute })

        // Map pure-domain Yesterday Catch-Up Queue into UI items
        val yesterdayUnloggedDoses = yesterdayCatchUp.unloggedSlots.map { slot ->
            val med = slot.medication
            val schedule = slot.schedule
            TodayDoseItem(
                medication = med,
                schedule = schedule,
                state = DoseSlotState.PENDING,
                log = null,
                bucket = DateTimeFormatters.timeOfDayBucket(schedule.hour),
                windowRangeLabel = DateTimeFormatters.formatWindowRange(
                    schedule.hour,
                    schedule.minute,
                    med.jitterMinutes
                ),
                scheduledTimeLabel = DateTimeFormatters.formatTime12h(schedule.hour, schedule.minute),
                lastTakenMillis = lastTakenByMed[med.id]?.actualTimestampMillis
            )
        }

        // Unscheduled PRN / Extra Booster doses logged today
        val todayExtraBoosters = todayLogs
            .filter { it.scheduleId == null && it.status == IntakeStatus.TAKEN }
            .sortedByDescending { it.actualTimestampMillis }
            .map { log ->
                val med = medLookup[log.medicationId]?.medication
                HistoryLogRow(
                    log = log,
                    medicationName = med?.name ?: "Medication",
                    medicationFormLabel = med?.form?.displayName ?: "Dose",
                    conditionLabels = med?.let {
                        ConditionTagResolver.resolveConditionNames(it, core.conditions)
                    }.orEmpty(),
                    medicationRole = med?.medicationRole ?: MedicationRole.STANDARD
                )
            }

        // Build Today's Intake Summary ("how much I've had today" + Time-Since-Taken)
        val intakeSummaries = core.meds.map { medWithSchedules ->
            val med = medWithSchedules.medication
            val enabledCount = medWithSchedules.schedules.count { it.isEnabled }
            val takenTodayLogs = todayLogs.filter {
                it.medicationId == med.id && it.status == IntakeStatus.TAKEN
            }
            val takenAmount = takenTodayLogs.sumOf { it.doseAmountSnapshot }
            val latestTaken = lastTakenByMed[med.id]
            TodayMedicationIntakeSummary(
                medication = med,
                dosesTaken = takenTodayLogs.size,
                dosesScheduled = enabledCount,
                totalAmountTaken = takenAmount,
                totalAmountScheduled = med.doseAmount * enabledCount,
                totalAmountMaxScheduled = med.maxDoseAmount?.takeIf { it > med.doseAmount }?.times(enabledCount),
                unit = med.doseUnit,
                lastTakenMillis = latestTaken?.actualTimestampMillis,
                lastTakenDoseLabel = latestTaken?.let {
                    DateTimeFormatters.formatDose(it.doseAmountSnapshot, it.doseUnitSnapshot)
                }
            )
        }

        // Low Supply Refill Alerts (using continuous dual forecast)
        val lowSupplyAlerts = core.meds.mapNotNull { medWithSchedules ->
            val med = medWithSchedules.medication
            val forecast = refillForecastsByMed[med.id]
            if (med.remainingSupply <= med.lowSupplyThreshold && forecast != null) {
                LowSupplyAlertItem(
                    medication = med,
                    estimatedDaysLeft = forecast.typicalDaysLeft,
                    forecast = forecast
                )
            } else {
                null
            }
        }

        val todayTaken = todayDoses.count { it.state == DoseSlotState.TAKEN }
        val todayScheduled = todayDoses.size

        // 30-Day Dashboard + Shame-Free 14-Day Momentum (filtered by condition & med)
        val dashboard = buildThirtyDayDashboard(
            meds = core.meds,
            allLogs = core.logs,
            conditions = core.conditions,
            selectedDateIso = eph.selectedDate,
            filterMedId = eph.filterMedId,
            filterConditionKey = eph.filterConditionKey
        )

        val momentum = buildGentleMomentum(
            activeDaysLast14 = dashboard.activeDaysLast14,
            todayTaken = todayTaken + todayExtraBoosters.size
        )

        val resolvedPendingCheckIn = eph.checkInLogId?.let { targetId ->
            core.logs.firstOrNull { it.id == targetId }?.let { log ->
                val medName = medLookup[log.medicationId]?.medication?.name ?: "Medication"
                log to medName
            }
        }

        SageDoseUiState(
            isLoading = false,
            preferences = core.prefs,
            conditionProfiles = core.conditions,
            medications = core.meds,
            dosageAdjustmentsByMed = core.adjustments.groupBy { it.medicationId },
            refillForecastsByMed = refillForecastsByMed,
            lastTakenByMed = lastTakenByMed,
            todayDateIso = todayIso,
            yesterdayDateIso = yesterdayIso,
            todayDoses = todayDoses,
            todayExtraBoosters = todayExtraBoosters,
            yesterdayUnloggedDoses = yesterdayUnloggedDoses,
            todayIntakeSummaries = intakeSummaries,
            lowSupplyAlerts = lowSupplyAlerts,
            momentum = momentum,
            todayTakenCount = todayTaken,
            todayScheduledCount = todayScheduled,
            historyDashboard = dashboard,
            availableSounds = eph.sounds,
            pendingImportPreview = eph.importPreview,
            pendingDelayScheduleId = eph.delayScheduleId,
            pendingQuickTakeScheduleId = eph.quickTakeScheduleId,
            pendingCheckInTarget = resolvedPendingCheckIn,
            pendingOpenExtraDose = eph.openExtraDose,
            pendingDoubleDoseWarning = eph.doubleDoseWarning,
            pendingUndo = eph.undoEvent,
            snackbarMessage = eph.message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SageDoseUiState()
    )

    private fun buildGentleMomentum(
        activeDaysLast14: Int,
        todayTaken: Int
    ): GentleMomentumSummary {
        val headline = when {
            activeDaysLast14 >= 12 -> "Steady rhythm • $activeDaysLast14 of 14 days"
            activeDaysLast14 >= 7 -> "Solid momentum • $activeDaysLast14 of 14 days"
            activeDaysLast14 >= 1 -> "Building rhythm • $activeDaysLast14 of 14 days"
            todayTaken > 0 -> "Off to a calm start today"
            else -> "Fresh start today"
        }
        val subtitle = when {
            activeDaysLast14 >= 10 -> "Consistent check-ins without perfection pressure."
            activeDaysLast14 >= 4 -> "Rest days and resets are part of the rhythm."
            else -> "Every single check-in helps your care team and refill forecast."
        }
        return GentleMomentumSummary(
            activeDaysLast14 = activeDaysLast14,
            totalDaysWindow = 14,
            headline = headline,
            subtitle = subtitle
        )
    }

    private fun buildThirtyDayDashboard(
        meds: List<MedicationWithSchedules>,
        allLogs: List<IntakeLogEntity>,
        conditions: List<ConditionProfileEntity>,
        selectedDateIso: String,
        filterMedId: Long?,
        filterConditionKey: String?
    ): ThirtyDayDashboardState {
        val medLookup = meds.associateBy { it.medication.id }
        val conditionScopedMeds = if (!filterConditionKey.isNullOrBlank()) {
            meds.filter { ConditionTagResolver.medicationMatchesCondition(it.medication, filterConditionKey) }
        } else {
            meds
        }
        val filteredMeds = if (filterMedId != null) {
            conditionScopedMeds.filter { it.medication.id == filterMedId }
        } else {
            conditionScopedMeds
        }
        val allowedMedIds = filteredMeds.map { it.medication.id }.toSet()
        val filteredLogs = if (filterMedId != null || !filterConditionKey.isNullOrBlank()) {
            allLogs.filter { it.medicationId in allowedMedIds }
        } else {
            allLogs
        }

        val dailyExpectedBaseline = filteredMeds.sumOf { m -> m.schedules.count { it.isEnabled } }
        val logsByDate = filteredLogs.groupBy { it.scheduledDate }

        // Build chronological 30-day series (29 days ago .. today)
        val points = (29 downTo 0).map { daysAgo ->
            val iso = DateTimeFormatters.isoDateDaysAgo(daysAgo)
            val dayLogs = logsByDate[iso].orEmpty()
            val taken = dayLogs.count { it.status == IntakeStatus.TAKEN }
            val skipped = dayLogs.count { it.status == IntakeStatus.SKIPPED || it.status == IntakeStatus.MISSED }

            // Check if any filtered medication existed on or before this day
            val dayEndApproxMillis = System.currentTimeMillis() - (daysAgo - 1) * 86_400_000L
            val activeMedsOnDay = filteredMeds.filter {
                it.medication.createdAtMillis <= dayEndApproxMillis || dayLogs.isNotEmpty()
            }
            val expectedForDay = if (activeMedsOnDay.isNotEmpty()) {
                activeMedsOnDay.sumOf { m -> m.schedules.count { it.isEnabled } }
                    .coerceAtLeast(dayLogs.size)
            } else {
                dayLogs.size
            }

            val ratio = if (expectedForDay > 0) {
                (taken.toFloat() / expectedForDay.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            val level = when {
                expectedForDay == 0 && taken == 0 -> HeatmapLevel.EMPTY
                taken >= expectedForDay && expectedForDay > 0 -> HeatmapLevel.FULL
                taken > 0 -> HeatmapLevel.PARTIAL
                skipped > 0 || (expectedForDay > 0 && daysAgo > 0) -> HeatmapLevel.MISSED
                else -> HeatmapLevel.EMPTY
            }

            DailyAdherencePoint(
                isoDate = iso,
                dayOfMonth = DateTimeFormatters.formatDayOfMonth(iso),
                takenCount = taken,
                skippedCount = skipped,
                expectedCount = expectedForDay,
                adherenceRatio = ratio,
                level = level
            )
        }

        val totalTaken30d = points.sumOf { it.takenCount }
        val totalExpected30d = points.sumOf { it.expectedCount }
        val totalSkippedOrMissed = (totalExpected30d - totalTaken30d).coerceAtLeast(0)
        val adherencePercent = if (totalExpected30d > 0) {
            ((totalTaken30d.toFloat() / totalExpected30d.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        // Streak: consecutive days ending today (or yesterday if today still in progress) with 100% adherence
        var streak = 0
        for (idx in points.indices.reversed()) {
            val pt = points[idx]
            val isToday = idx == points.lastIndex
            if (pt.expectedCount == 0 && pt.takenCount == 0) {
                if (isToday) continue else break
            }
            if (pt.takenCount >= pt.expectedCount && pt.expectedCount > 0) {
                streak++
            } else if (isToday && dailyExpectedBaseline > 0) {
                // Today might still have upcoming doses — don't break streak yet
                continue
            } else {
                break
            }
        }

        val selectedLogs = logsByDate[selectedDateIso].orEmpty()
            .sortedBy { it.scheduledHour * 60 + it.scheduledMinute }
            .map { log ->
                val med = medLookup[log.medicationId]?.medication
                HistoryLogRow(
                    log = log,
                    medicationName = med?.name ?: "Medication",
                    medicationFormLabel = med?.form?.displayName ?: "Dose",
                    conditionLabels = med?.let {
                        ConditionTagResolver.resolveConditionNames(it, conditions)
                    }.orEmpty(),
                    medicationRole = med?.medicationRole ?: MedicationRole.STANDARD
                )
            }

        val activeDaysLast14 = points.takeLast(14).count { it.takenCount > 0 || it.skippedCount > 0 }

        return ThirtyDayDashboardState(
            adherencePercent = adherencePercent,
            takenCount = totalTaken30d,
            expectedCount = totalExpected30d,
            skippedOrMissedCount = totalSkippedOrMissed,
            currentStreakDays = streak,
            activeDaysLast14 = activeDaysLast14,
            dailyPoints = points,
            selectedDateIso = selectedDateIso,
            selectedDayLogs = selectedLogs,
            selectedMedicationFilterId = filterMedId,
            selectedConditionFilterKey = filterConditionKey
        )
    }

    fun markDose(
        item: TodayDoseItem,
        status: IntakeStatus,
        actualDoseAmount: Double? = null,
        feelTags: List<String> = emptyList(),
        triggerTags: List<String> = emptyList(),
        bypassDoubleDoseGuard: Boolean = false
    ) {
        val resolvedAmount = (actualDoseAmount ?: item.medication.doseAmount).coerceAtLeast(0.01)
        if (status == IntakeStatus.TAKEN && !bypassDoubleDoseGuard) {
            val currentState = uiState.value
            val guardMins = currentState.preferences.doubleDoseGuardMinutes
            val latestLog = currentState.lastTakenByMed[item.medication.id]
            val guardResult = doubleDoseGuard.evaluate(
                lastTakenLog = latestLog,
                guardMinutes = guardMins,
                targetScheduleId = item.schedule.id,
                targetScheduledDateIso = currentState.todayDateIso
            )
            if (guardResult.requiresWarning && latestLog != null) {
                pendingQuickTakeScheduleId.value = null
                pendingDoubleDoseWarning.value = PendingDoubleDoseWarning(
                    medication = item.medication,
                    lastTakenMillis = latestLog.actualTimestampMillis,
                    lastTakenDoseLabel = DateTimeFormatters.formatDose(
                        latestLog.doseAmountSnapshot,
                        latestLog.doseUnitSnapshot
                    ),
                    proposedDoseAmount = resolvedAmount,
                    action = DoubleDoseAction.ScheduledDose(
                        item = item,
                        amount = resolvedAmount,
                        tags = feelTags,
                        triggerTags = triggerTags
                    )
                )
                return
            }
        }

        if (pendingQuickTakeScheduleId.value == item.schedule.id) {
            pendingQuickTakeScheduleId.value = null
        }

        viewModelScope.launch {
            val logged = repository.logDose(
                medicationId = item.medication.id,
                scheduleId = item.schedule.id,
                scheduledDate = DateTimeFormatters.todayIsoDate(),
                scheduledHour = item.schedule.hour,
                scheduledMinute = item.schedule.minute,
                status = status,
                actualDoseAmount = resolvedAmount,
                feelTags = feelTags,
                triggerTags = triggerTags
            )
            if (logged != null) {
                val msg = when {
                    status == IntakeStatus.TAKEN -> {
                        val doseLabel = DateTimeFormatters.formatDose(logged.doseAmountSnapshot, logged.doseUnitSnapshot)
                        val deductedText = DateTimeFormatters.formatAmount(logged.supplyDeductedSnapshot)
                        "${item.medication.name}: $doseLabel taken (-$deductedText ${item.medication.supplyUnitLabel})"
                    }
                    item.medication.isAsNeeded -> "${item.medication.name} marked as Not Needed"
                    else -> "${item.medication.name} marked as Skipped"
                }
                pendingUndo.value = UndoEvent(
                    log = logged,
                    message = msg
                )
            }
        }
    }

    fun logExtraBoosterDose(
        medication: MedicationEntity,
        actualDoseAmount: Double,
        tags: List<String> = emptyList(),
        triggerTags: List<String> = emptyList(),
        note: String = "",
        bypassDoubleDoseGuard: Boolean = false
    ) {
        val safeAmount = actualDoseAmount.coerceAtLeast(0.01)
        if (!bypassDoubleDoseGuard) {
            val currentState = uiState.value
            val guardMins = currentState.preferences.doubleDoseGuardMinutes
            val latestLog = currentState.lastTakenByMed[medication.id]
            val guardResult = doubleDoseGuard.evaluate(
                lastTakenLog = latestLog,
                guardMinutes = guardMins
            )
            if (guardResult.requiresWarning && latestLog != null) {
                pendingDoubleDoseWarning.value = PendingDoubleDoseWarning(
                    medication = medication,
                    lastTakenMillis = latestLog.actualTimestampMillis,
                    lastTakenDoseLabel = DateTimeFormatters.formatDose(
                        latestLog.doseAmountSnapshot,
                        latestLog.doseUnitSnapshot
                    ),
                    proposedDoseAmount = safeAmount,
                    action = DoubleDoseAction.UnscheduledBooster(
                        medication = medication,
                        amount = safeAmount,
                        tags = tags,
                        triggerTags = triggerTags,
                        note = note
                    )
                )
                return
            }
        }

        viewModelScope.launch {
            val logged = repository.logUnscheduledBoosterDose(
                medicationId = medication.id,
                actualDoseAmount = safeAmount,
                tags = tags,
                triggerTags = triggerTags,
                note = note
            )
            if (logged != null) {
                val doseLabel = DateTimeFormatters.formatDose(logged.doseAmountSnapshot, logged.doseUnitSnapshot)
                val deductedText = DateTimeFormatters.formatAmount(logged.supplyDeductedSnapshot)
                val prefix = if (medication.medicationRole == MedicationRole.RESCUE) "Rescue dose" else "Extra dose"
                pendingUndo.value = UndoEvent(
                    log = logged,
                    message = "$prefix: ${medication.name} $doseLabel (-$deductedText ${medication.supplyUnitLabel})"
                )
            }
        }
    }

    fun confirmDoubleDoseWarning() {
        val warning = pendingDoubleDoseWarning.value ?: return
        pendingDoubleDoseWarning.value = null
        when (val action = warning.action) {
            is DoubleDoseAction.ScheduledDose -> {
                markDose(
                    item = action.item,
                    status = IntakeStatus.TAKEN,
                    actualDoseAmount = action.amount,
                    feelTags = action.tags,
                    triggerTags = action.triggerTags,
                    bypassDoubleDoseGuard = true
                )
            }
            is DoubleDoseAction.UnscheduledBooster -> {
                logExtraBoosterDose(
                    medication = action.medication,
                    actualDoseAmount = action.amount,
                    tags = action.tags,
                    triggerTags = action.triggerTags,
                    note = action.note,
                    bypassDoubleDoseGuard = true
                )
            }
        }
    }

    fun dismissDoubleDoseWarning() {
        pendingDoubleDoseWarning.value = null
    }

    fun requestOpenQuickTakeForSchedule(scheduleId: Long) {
        pendingQuickTakeScheduleId.value = scheduleId
    }

    fun dismissQuickTakeDialog() {
        pendingQuickTakeScheduleId.value = null
    }

    fun requestOpenCheckInForLog(logId: Long) {
        pendingCheckInLogId.value = logId
    }

    fun dismissPendingCheckIn() {
        pendingCheckInLogId.value = null
    }

    fun requestOpenExtraDose() {
        pendingOpenExtraDose.value = true
    }

    fun consumePendingExtraDose() {
        pendingOpenExtraDose.value = false
    }

    fun updateLogCheckIn(
        logId: Long,
        tags: List<String>,
        triggerTags: List<String>,
        note: String,
        newDoseAmount: Double? = null
    ) {
        pendingCheckInLogId.value = null
        viewModelScope.launch {
            repository.updateLogCheckIn(
                logId = logId,
                tags = tags,
                triggerTags = triggerTags,
                note = note,
                newDoseAmount = newDoseAmount
            )
            snackbarMessage.value = if (newDoseAmount != null) {
                "Dose & check-in updated"
            } else {
                "Check-in saved to your log & doctor report"
            }
        }
    }

    fun saveConditionProfile(
        existingStableKey: String?,
        name: String,
        responseTags: List<String>,
        triggerTags: List<String>,
        onSaved: ((ConditionProfileEntity) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val saved = repository.saveConditionProfile(
                existingStableKey = existingStableKey,
                name = name,
                responseTags = responseTags,
                triggerTags = triggerTags
            )
            snackbarMessage.value = if (existingStableKey == null) {
                "Created condition \"${saved.name}\""
            } else {
                "Updated \"${saved.name}\" check-in tags"
            }
            onSaved?.invoke(saved)
        }
    }

    fun addQuickTagToCondition(stableKey: String, tag: String, isTrigger: Boolean) {
        viewModelScope.launch {
            repository.addTagToCondition(stableKey = stableKey, newTag = tag, isTrigger = isTrigger)
        }
    }

    fun resetBuiltInCondition(stableKey: String) {
        viewModelScope.launch {
            repository.resetBuiltInCondition(stableKey)
            snackbarMessage.value = "Restored default check-in tags"
        }
    }

    fun deleteCustomCondition(stableKey: String) {
        viewModelScope.launch {
            repository.deleteCustomCondition(stableKey)
            if (selectedConditionFilterKey.value == stableKey) {
                selectedConditionFilterKey.value = null
            }
            snackbarMessage.value = "Custom condition removed"
        }
    }

    fun requestOpenDelayForSchedule(scheduleId: Long) {
        pendingQuickTakeScheduleId.value = null
        pendingDelayScheduleId.value = scheduleId
    }

    fun dismissDelayDialog() {
        pendingDelayScheduleId.value = null
    }

    fun delayDose(item: TodayDoseItem, delayMinutes: Int) {
        pendingDelayScheduleId.value = null
        viewModelScope.launch {
            val triggerMillis = repository.delayDose(
                medicationId = item.medication.id,
                scheduleId = item.schedule.id,
                scheduledHour = item.schedule.hour,
                scheduledMinute = item.schedule.minute,
                delayMinutes = delayMinutes
            )
            val untilLabel = DateTimeFormatters.formatTimestampTime(triggerMillis)
            snackbarMessage.value = "${item.medication.name} delayed until $untilLabel"
        }
    }

    fun clearDoseDelay(item: TodayDoseItem) {
        pendingDelayScheduleId.value = null
        viewModelScope.launch {
            repository.clearDoseDelay(item.schedule.id)
            snackbarMessage.value = "Delay cleared for ${item.medication.name}"
        }
    }

    fun logYesterdayDose(
        item: TodayDoseItem,
        status: IntakeStatus,
        actualDoseAmount: Double? = null
    ) {
        val yesterdayIso = DateTimeFormatters.isoDateDaysAgo(1)
        val ts = DateTimeFormatters.epochMillisForIsoDateAndTime(
            isoDate = yesterdayIso,
            hour24 = item.schedule.hour,
            minute = item.schedule.minute
        )
        logRetroactiveDose(
            medication = item.medication,
            scheduleId = item.schedule.id,
            scheduledDateIso = yesterdayIso,
            scheduledHour = item.schedule.hour,
            scheduledMinute = item.schedule.minute,
            actualHour = item.schedule.hour,
            actualMinute = item.schedule.minute,
            status = status,
            actualDoseAmount = actualDoseAmount,
            deductSupply = true,
            note = "Logged after midnight",
            overrideTimestampMillis = ts
        )
    }

    fun logRetroactiveDose(
        medication: MedicationEntity,
        scheduleId: Long?,
        scheduledDateIso: String,
        scheduledHour: Int,
        scheduledMinute: Int,
        actualHour: Int,
        actualMinute: Int,
        status: IntakeStatus,
        actualDoseAmount: Double?,
        deductSupply: Boolean,
        note: String,
        overrideTimestampMillis: Long? = null
    ) {
        viewModelScope.launch {
            val actualTs = overrideTimestampMillis ?: DateTimeFormatters.epochMillisForIsoDateAndTime(
                isoDate = scheduledDateIso,
                hour24 = actualHour,
                minute = actualMinute
            )
            val logged = repository.logRetroactiveDose(
                medicationId = medication.id,
                scheduleId = scheduleId,
                scheduledDate = scheduledDateIso,
                scheduledHour = scheduledHour,
                scheduledMinute = scheduledMinute,
                actualTimestampMillis = actualTs,
                status = status,
                actualDoseAmount = actualDoseAmount,
                deductSupply = deductSupply,
                note = note
            )
            if (logged != null) {
                val dateLabel = DateTimeFormatters.formatIsoDateShort(scheduledDateIso)
                val msg = when {
                    status == IntakeStatus.TAKEN -> {
                        val doseLabel = DateTimeFormatters.formatDose(logged.doseAmountSnapshot, logged.doseUnitSnapshot)
                        "Logged ${medication.name} ($doseLabel) for $dateLabel"
                    }
                    medication.isAsNeeded -> "Marked ${medication.name} Not Needed for $dateLabel"
                    else -> "Marked ${medication.name} Skipped for $dateLabel"
                }
                pendingUndo.value = UndoEvent(log = logged, message = msg)
            }
        }
    }

    fun undoLastDose() {
        val event = pendingUndo.value ?: return
        pendingUndo.value = null
        viewModelScope.launch {
            repository.undoIntakeLog(event.log)
            snackbarMessage.value = "Dose entry undone"
        }
    }

    fun undoSpecificLog(log: IntakeLogEntity) {
        if (pendingUndo.value?.log?.id == log.id) {
            pendingUndo.value = null
        }
        viewModelScope.launch {
            repository.undoIntakeLog(log)
            snackbarMessage.value = "Dose entry undone"
        }
    }

    fun clearPendingUndo() {
        pendingUndo.value = null
    }

    fun clearSnackbarMessage() {
        snackbarMessage.value = null
    }

    fun saveMedication(
        medication: MedicationEntity,
        scheduleTimes: List<ScheduleTimeInput>
    ) {
        viewModelScope.launch {
            val isNew = medication.id == 0L
            repository.saveMedication(medication, scheduleTimes)
            snackbarMessage.value = if (isNew) {
                "${medication.name} added with ±${medication.jitterMinutes}m randomized alerts"
            } else {
                "${medication.name} updated"
            }
        }
    }

    fun deleteMedication(medication: MedicationEntity) {
        viewModelScope.launch {
            repository.deleteMedication(medication.id)
            if (selectedMedFilterId.value == medication.id) {
                selectedMedFilterId.value = null
            }
            snackbarMessage.value = "${medication.name} removed"
        }
    }

    fun adjustDosage(
        medication: MedicationEntity,
        newAmount: Double,
        newMaxAmount: Double?,
        newUnit: String,
        newStrengthPerUnit: Double?,
        newAllowHalfSteps: Boolean?,
        newSupplyPerDose: Double?,
        reason: String
    ) {
        viewModelScope.launch {
            repository.adjustDosage(
                medicationId = medication.id,
                newDoseAmount = newAmount,
                newMaxDoseAmount = newMaxAmount,
                newDoseUnit = newUnit,
                newStrengthPerUnit = newStrengthPerUnit,
                newAllowHalfSteps = newAllowHalfSteps,
                newSupplyUnitsPerDose = newSupplyPerDose,
                reason = reason
            )
            val rangeLabel = DateTimeFormatters.formatDoseRange(newAmount, newMaxAmount, newUnit)
            snackbarMessage.value = "${medication.name} dosage adjusted to $rangeLabel"
        }
    }

    fun logRefill(medication: MedicationEntity, addedAmount: Double) {
        viewModelScope.launch {
            repository.logRefill(medication.id, addedAmount)
            snackbarMessage.value = "Added ${DateTimeFormatters.formatAmount(addedAmount)} ${medication.supplyUnitLabel} to ${medication.name}"
        }
    }

    fun reconcileSupply(medication: MedicationEntity, exactCount: Double) {
        viewModelScope.launch {
            val delta = DoseSupplyCalculator.roundSupply(exactCount - medication.remainingSupply)
            repository.reconcileSupply(medication.id, exactCount)
            val deltaSuffix = when {
                abs(delta) < 0.01 -> " (exact match)"
                delta > 0 -> " (+${DateTimeFormatters.formatAmount(delta)})"
                else -> " (${DateTimeFormatters.formatAmount(delta)})"
            }
            snackbarMessage.value = "${medication.name} count set to ${DateTimeFormatters.formatAmount(exactCount)} ${medication.supplyUnitLabel}$deltaSuffix"
        }
    }

    fun selectHistoryDate(isoDate: String) {
        selectedHistoryDate.value = isoDate
    }

    fun selectHistoryMedicationFilter(medicationId: Long?) {
        selectedMedFilterId.value = medicationId
    }

    fun selectHistoryConditionFilter(conditionKey: String?) {
        selectedConditionFilterKey.value = conditionKey
        val activeMedId = selectedMedFilterId.value
        if (activeMedId != null && !conditionKey.isNullOrBlank()) {
            val activeMed = uiState.value.medications.firstOrNull { it.medication.id == activeMedId }?.medication
            if (activeMed == null || !ConditionTagResolver.medicationMatchesCondition(activeMed, conditionKey)) {
                selectedMedFilterId.value = null
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsRepo.setThemeMode(mode)
        }
    }

    fun setColorPalette(palette: AppColorPalette) {
        viewModelScope.launch {
            prefsRepo.setColorPalette(palette)
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setUseDynamicColor(enabled)
        }
    }

    fun setAmoledDark(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAmoledDark(enabled)
        }
    }

    fun setHeadingStyle(style: HeadingStyle) {
        viewModelScope.launch {
            prefsRepo.setHeadingStyle(style)
        }
    }

    fun setCustomPaletteColors(
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int
    ) {
        viewModelScope.launch {
            prefsRepo.setCustomPaletteColors(primaryArgb, secondaryArgb, tertiaryArgb)
            snackbarMessage.value = "Custom theme palette applied"
        }
    }

    fun setShowExactRandomizedTime(show: Boolean) {
        viewModelScope.launch {
            prefsRepo.setShowExactRandomizedTime(show)
        }
    }

    fun setStickyRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setStickyRemindersEnabled(enabled)
        }
    }

    fun setRepeatNudgeMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setRepeatNudgeMinutes(minutes)
        }
    }

    fun setDoubleDoseGuardMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setDoubleDoseGuardMinutes(minutes)
        }
    }

    fun setRefillAlertTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            prefsRepo.setRefillAlertTime(hour, minute)
            scheduler.rescheduleAll()
            snackbarMessage.value = "Refill alert time updated to ${DateTimeFormatters.formatTime12h(hour, minute)}"
        }
    }

    fun selectNotificationSound(option: SoundOption) {
        playSoundPreview(option.uriString)
        viewModelScope.launch {
            val current = prefsRepo.getSnapshot()
            val newChannelId = NotificationHelper.rotateDoseReminderChannel(
                context = app,
                previousChannelId = current.activeChannelId,
                soundUriString = option.uriString
            )
            prefsRepo.setNotificationSound(
                soundUri = option.uriString,
                soundTitle = option.title,
                newChannelId = newChannelId
            )
            snackbarMessage.value = "Reminder sound set to ${option.title}"
        }
    }

    private fun playSoundPreview(uriString: String) {
        runCatching {
            previewRingtone?.stop()
            previewRingtone = null
            if (uriString == UserPreferences.SOUND_SILENT) return
            val uri = if (uriString.isBlank()) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            } else {
                uriString.toUri()
            }
            val ringtone = RingtoneManager.getRingtone(app, uri)
            previewRingtone = ringtone
            ringtone?.play()
        }
    }

    fun sendTestReminder() {
        viewModelScope.launch {
            val prefs = prefsRepo.getSnapshot()
            if (!NotificationHelper.hasNotificationPermission(app)) {
                snackbarMessage.value = "Please enable notification permission first."
                return@launch
            }
            NotificationHelper.sendTestReminder(app, prefs)
            snackbarMessage.value = "Test reminder sent with \"${prefs.soundTitle}\""
        }
    }

    fun rescheduleAllReminders() {
        viewModelScope.launch(Dispatchers.IO) {
            scheduler.rescheduleAll()
        }
    }

    fun exportReportToUri(
        uri: Uri,
        range: ReportRange,
        format: ReportFormat,
        conditionFilterKey: String? = null
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val data = buildClinicalReportData(range, conditionFilterKey)
                    app.contentResolver.openOutputStream(uri)?.use { stream ->
                        when (format) {
                            ReportFormat.PDF -> ReportExporter.writeClinicalPdf(stream, data)
                            ReportFormat.CSV -> ReportExporter.writeCsvReport(stream, data)
                        }
                    } ?: error("Unable to open destination file.")
                }
            }
            snackbarMessage.value = result.fold(
                onSuccess = { "${format.label} saved successfully." },
                onFailure = { "Export failed: ${it.localizedMessage ?: "unknown error"}" }
            )
        }
    }

    fun prepareShareReportIntent(
        range: ReportRange,
        format: ReportFormat,
        conditionFilterKey: String? = null,
        onIntentReady: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val data = buildClinicalReportData(range, conditionFilterKey)
                    val fileName = ReportExporter.suggestedFileName(range, format, data.conditionFilterName)
                    ReportExporter.buildShareIntent(app, fileName, format.mimeType) { stream ->
                        when (format) {
                            ReportFormat.PDF -> ReportExporter.writeClinicalPdf(stream, data)
                            ReportFormat.CSV -> ReportExporter.writeCsvReport(stream, data)
                        }
                    }
                }
            }
            result.fold(
                onSuccess = { onIntentReady(it) },
                onFailure = {
                    snackbarMessage.value = "Could not prepare report: ${it.localizedMessage ?: "unknown error"}"
                }
            )
        }
    }

    private suspend fun buildClinicalReportData(
        range: ReportRange,
        conditionFilterKey: String? = null
    ): ClinicalReportData {
        val snapshot = repository.getAllSnapshot()
        val effectiveProfiles = snapshot.conditionProfiles.ifEmpty { BuiltInConditions.defaults }
        val conditionName = conditionFilterKey?.let { key ->
            effectiveProfiles.firstOrNull { it.stableKey == key }?.name
        }
        val scopedMeds = if (!conditionFilterKey.isNullOrBlank()) {
            snapshot.medications.filter {
                ConditionTagResolver.medicationMatchesCondition(it, conditionFilterKey)
            }
        } else {
            snapshot.medications
        }
        val allowedMedIds = scopedMeds.map { it.id }.toSet()
        val medsWithSchedules = scopedMeds.map { med ->
            MedicationWithSchedules(
                medication = med,
                schedules = snapshot.schedules.filter { it.medicationId == med.id }
            )
        }
        val minIsoDate = range.days?.let { DateTimeFormatters.isoDateDaysAgo(it - 1) }
        val filteredLogs = snapshot.intakeLogs.filter { log ->
            (conditionFilterKey.isNullOrBlank() || log.medicationId in allowedMedIds) &&
                (minIsoDate == null || log.scheduledDate >= minIsoDate)
        }
        val minMillis = range.days?.let { System.currentTimeMillis() - it * 86_400_000L }
        val filteredAdjustments = snapshot.dosageAdjustments.filter { adj ->
            (conditionFilterKey.isNullOrBlank() || adj.medicationId in allowedMedIds) &&
                (minMillis == null || adj.adjustedAtMillis >= minMillis)
        }

        val taken = filteredLogs.count { it.status == IntakeStatus.TAKEN }
        val skipped = filteredLogs.count { it.status == IntakeStatus.SKIPPED }
        val missed = filteredLogs.count { it.status == IntakeStatus.MISSED }
        val total = (taken + skipped + missed).coerceAtLeast(0)
        val adherence = if (total > 0) ((taken.toFloat() / total) * 100f).roundToInt() else 0

        return ClinicalReportData(
            range = range,
            generatedAtMillis = System.currentTimeMillis(),
            medications = medsWithSchedules,
            logs = filteredLogs,
            dosageAdjustments = filteredAdjustments,
            adherencePercent = adherence,
            takenCount = taken,
            skippedCount = skipped,
            missedCount = missed,
            conditionFilterName = conditionName,
            conditionProfiles = effectiveProfiles
        )
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val snapshot = repository.getAllSnapshot()
                    val prefs = prefsRepo.getSnapshot()
                    app.contentResolver.openOutputStream(uri)?.use { stream ->
                        BackupManager.writeBackup(stream, snapshot, prefs)
                    } ?: error("Unable to open destination file.")
                }
            }
            snackbarMessage.value = result.fold(
                onSuccess = { "Device transfer backup exported (.json)." },
                onFailure = { "Backup export failed: ${it.localizedMessage ?: "unknown error"}" }
            )
        }
    }

    fun loadBackupPreviewFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        BackupManager.parseBackup(stream).getOrThrow()
                    } ?: error("Unable to read selected file.")
                }
            }
            result.fold(
                onSuccess = { preview -> pendingImportPreview.value = preview },
                onFailure = {
                    snackbarMessage.value = "Invalid backup file: ${it.localizedMessage ?: "cannot parse"}"
                }
            )
        }
    }

    fun confirmImportBackup() {
        val preview = pendingImportPreview.value ?: return
        pendingImportPreview.value = null
        viewModelScope.launch {
            val restoredPrefsIncluded = withContext(Dispatchers.IO) {
                val restoredPrefs = preview.restoredPreferences
                if (restoredPrefs != null) {
                    val currentPrefs = prefsRepo.getSnapshot()
                    val (resolvedSoundUri, resolvedSoundTitle) = resolvePortableBackupSound(
                        soundUri = restoredPrefs.soundUri,
                        soundTitle = restoredPrefs.soundTitle
                    )
                    val channelId = if (resolvedSoundUri != currentPrefs.soundUri) {
                        NotificationHelper.rotateDoseReminderChannel(
                            context = app,
                            previousChannelId = currentPrefs.activeChannelId,
                            soundUriString = resolvedSoundUri
                        )
                    } else {
                        currentPrefs.activeChannelId
                    }
                    val finalPrefs = restoredPrefs.copy(
                        soundUri = resolvedSoundUri,
                        soundTitle = resolvedSoundTitle,
                        activeChannelId = channelId
                    )
                    prefsRepo.restorePreferences(finalPrefs)
                    NotificationHelper.ensureChannels(app, finalPrefs)
                }
                repository.replaceAllDataAndReschedule(preview.snapshot)
                restoredPrefs != null
            }
            snackbarMessage.value = if (restoredPrefsIncluded) {
                "Restored ${preview.medicationCount} medications, ${preview.intakeLogCount} logs & preferences"
            } else {
                "Restored ${preview.medicationCount} medications & ${preview.intakeLogCount} logs"
            }
        }
    }

    private fun resolvePortableBackupSound(soundUri: String, soundTitle: String): Pair<String, String> {
        if (soundUri == UserPreferences.SOUND_SILENT) {
            return UserPreferences.SOUND_SILENT to "Silent (Vibrate Only)"
        }
        if (soundUri.isBlank()) {
            return "" to "System Default"
        }
        val canResolve = runCatching {
            RingtoneManager.getRingtone(app, soundUri.toUri()) != null
        }.getOrDefault(false)
        return if (canResolve) {
            soundUri to soundTitle.ifBlank { "Custom Tone" }
        } else {
            "" to "System Default"
        }
    }

    fun dismissImportPreview() {
        pendingImportPreview.value = null
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { previewRingtone?.stop() }
        previewRingtone = null
    }
}

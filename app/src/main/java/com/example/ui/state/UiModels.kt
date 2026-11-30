package com.example.ui.state

import com.example.data.local.UserPreferences
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.IntakeLogEntity
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import com.example.export.ParsedBackupPreview
import com.example.notifications.SoundOption
import com.example.util.RefillForecast

enum class DoseSlotState {
    PENDING,
    TAKEN,
    SKIPPED
}

data class TodayDoseItem(
    val medication: MedicationEntity,
    val schedule: MedicationScheduleEntity,
    val state: DoseSlotState,
    val log: IntakeLogEntity?,
    val bucket: String,
    val windowRangeLabel: String,
    val scheduledTimeLabel: String,
    val lastTakenMillis: Long? = null
)

data class TodayMedicationIntakeSummary(
    val medication: MedicationEntity,
    val dosesTaken: Int,
    val dosesScheduled: Int,
    val totalAmountTaken: Double,
    val totalAmountScheduled: Double,
    val totalAmountMaxScheduled: Double? = null,
    val unit: String,
    val lastTakenMillis: Long? = null,
    val lastTakenDoseLabel: String? = null
)

data class LowSupplyAlertItem(
    val medication: MedicationEntity,
    val estimatedDaysLeft: Int,
    val forecast: RefillForecast
)

data class GentleMomentumSummary(
    val activeDaysLast14: Int = 0,
    val totalDaysWindow: Int = 14,
    val headline: String = "Fresh start today",
    val subtitle: String = "Log doses at your own pace — every check-in helps."
)

sealed class DoubleDoseAction {
    data class ScheduledDose(
        val item: TodayDoseItem,
        val amount: Double,
        val tags: List<String> = emptyList(),
        val triggerTags: List<String> = emptyList()
    ) : DoubleDoseAction()

    data class UnscheduledBooster(
        val medication: MedicationEntity,
        val amount: Double,
        val tags: List<String> = emptyList(),
        val triggerTags: List<String> = emptyList(),
        val note: String = ""
    ) : DoubleDoseAction()
}

data class PendingDoubleDoseWarning(
    val medication: MedicationEntity,
    val lastTakenMillis: Long,
    val lastTakenDoseLabel: String,
    val proposedDoseAmount: Double,
    val action: DoubleDoseAction
)

enum class HeatmapLevel {
    EMPTY,
    MISSED,
    PARTIAL,
    FULL
}

data class DailyAdherencePoint(
    val isoDate: String,
    val dayOfMonth: String,
    val takenCount: Int,
    val skippedCount: Int,
    val expectedCount: Int,
    val adherenceRatio: Float,
    val level: HeatmapLevel
)

data class HistoryLogRow(
    val log: IntakeLogEntity,
    val medicationName: String,
    val medicationFormLabel: String,
    val conditionLabels: List<String> = emptyList(),
    val medicationRole: MedicationRole = MedicationRole.STANDARD
)

data class ThirtyDayDashboardState(
    val adherencePercent: Int = 0,
    val takenCount: Int = 0,
    val expectedCount: Int = 0,
    val skippedOrMissedCount: Int = 0,
    val currentStreakDays: Int = 0,
    val activeDaysLast14: Int = 0,
    val dailyPoints: List<DailyAdherencePoint> = emptyList(),
    val selectedDateIso: String = "",
    val selectedDayLogs: List<HistoryLogRow> = emptyList(),
    val selectedMedicationFilterId: Long? = null,
    val selectedConditionFilterKey: String? = null
)

data class UndoEvent(
    val log: IntakeLogEntity,
    val message: String
)

data class SageDoseUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val conditionProfiles: List<ConditionProfileEntity> = emptyList(),
    val medications: List<MedicationWithSchedules> = emptyList(),
    val dosageAdjustmentsByMed: Map<Long, List<DosageAdjustmentEntity>> = emptyMap(),
    val refillForecastsByMed: Map<Long, RefillForecast> = emptyMap(),
    val lastTakenByMed: Map<Long, IntakeLogEntity> = emptyMap(),
    val todayDateIso: String = "",
    val yesterdayDateIso: String = "",
    val todayDoses: List<TodayDoseItem> = emptyList(),
    val todayExtraBoosters: List<HistoryLogRow> = emptyList(),
    val yesterdayUnloggedDoses: List<TodayDoseItem> = emptyList(),
    val todayIntakeSummaries: List<TodayMedicationIntakeSummary> = emptyList(),
    val lowSupplyAlerts: List<LowSupplyAlertItem> = emptyList(),
    val momentum: GentleMomentumSummary = GentleMomentumSummary(),
    val todayTakenCount: Int = 0,
    val todayScheduledCount: Int = 0,
    val historyDashboard: ThirtyDayDashboardState = ThirtyDayDashboardState(),
    val availableSounds: List<SoundOption> = emptyList(),
    val pendingImportPreview: ParsedBackupPreview? = null,
    val pendingDelayScheduleId: Long? = null,
    val pendingQuickTakeScheduleId: Long? = null,
    val pendingCheckInTarget: Pair<IntakeLogEntity, String>? = null,
    val pendingOpenExtraDose: Boolean = false,
    val pendingDoubleDoseWarning: PendingDoubleDoseWarning? = null,
    val pendingUndo: UndoEvent? = null,
    val snackbarMessage: String? = null
)

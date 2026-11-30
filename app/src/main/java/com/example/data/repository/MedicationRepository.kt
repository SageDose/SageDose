package com.example.data.repository

import android.content.Context
import com.example.data.local.PreferencesRepository
import com.example.data.local.SageDoseDao
import com.example.data.model.BuiltInConditions
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import com.example.data.model.DoseCheckInTags
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.util.DateTimeFormatters
import com.example.util.DoseSlotMatcher
import com.example.util.DoseSupplyCalculator
import com.example.widget.SageDoseWidgetUpdater
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import kotlin.math.abs

data class ScheduleTimeInput(
    val hour: Int,
    val minute: Int
)

class MedicationRepository(
    private val context: Context,
    private val dao: SageDoseDao,
    private val preferencesRepository: PreferencesRepository,
    private val scheduler: ReminderScheduler
) {
    val conditionProfiles: Flow<List<ConditionProfileEntity>> =
        dao.observeConditionProfiles()

    val activeMedications: Flow<List<MedicationWithSchedules>> =
        dao.observeActiveMedicationsWithSchedules()

    val allMedications: Flow<List<MedicationWithSchedules>> =
        dao.observeAllMedicationsWithSchedules()

    val allIntakeLogs: Flow<List<IntakeLogEntity>> =
        dao.observeAllIntakeLogs()

    val allDosageAdjustments: Flow<List<DosageAdjustmentEntity>> =
        dao.observeAllDosageAdjustments()

    suspend fun ensureBuiltInConditionsSeeded() {
        dao.insertConditionProfilesIgnore(BuiltInConditions.defaults)
    }

    /**
     * Self-healing migration helper: if any past scheduled intake logs had their `scheduleId`
     * orphaned by an earlier edit that recreated schedule rows, re-link them to the current
     * schedule matching the same medication and (hour, minute).
     */
    suspend fun repairOrphanedScheduledLogs() {
        val allSchedules = dao.getAllSchedulesOnce()
        val schedulesByMed = allSchedules.groupBy { it.medicationId }
        val allLogs = dao.getAllIntakeLogsOnce()
        for (log in allLogs) {
            val oldSchedId = log.scheduleId ?: continue
            val medSchedules = schedulesByMed[log.medicationId].orEmpty()
            val validIds = medSchedules.map { it.id }.toSet()
            if (oldSchedId !in validIds) {
                val matchingSchedule = medSchedules.firstOrNull {
                    it.hour == log.scheduledHour && it.minute == log.scheduledMinute
                }
                if (matchingSchedule != null) {
                    dao.updateIntakeLogScheduleId(log.id, matchingSchedule.id)
                }
            }
        }
    }

    suspend fun saveConditionProfile(
        existingStableKey: String?,
        name: String,
        responseTags: List<String>,
        triggerTags: List<String>
    ): ConditionProfileEntity {
        val cleanName = name.trim().ifBlank { "Custom Condition" }
        val encodedResponses = DoseCheckInTags.encode(responseTags)
        val encodedTriggers = DoseCheckInTags.encode(triggerTags)

        val existing = existingStableKey?.let { dao.getConditionProfileByKey(it) }
        if (existing != null) {
            val updated = existing.copy(
                name = if (existing.isBuiltIn) existing.name else cleanName,
                responseTagsCsv = encodedResponses,
                triggerTagsCsv = encodedTriggers
            )
            dao.updateConditionProfile(updated)
            return updated
        }

        val allExisting = dao.getAllConditionProfilesOnce()
        val key = ConditionTagResolver.generateCustomStableKey(
            name = cleanName,
            existingKeys = allExisting.map { it.stableKey }.toSet()
        )
        val nextSort = (allExisting.maxOfOrNull { it.sortOrder } ?: 5) + 1
        val created = ConditionProfileEntity(
            stableKey = key,
            name = cleanName,
            responseTagsCsv = encodedResponses,
            triggerTagsCsv = encodedTriggers,
            isBuiltIn = false,
            sortOrder = nextSort
        )
        val newId = dao.insertConditionProfile(created)
        return created.copy(id = newId)
    }

    suspend fun addTagToCondition(stableKey: String, newTag: String, isTrigger: Boolean) {
        val cleanTag = newTag.trim().replace(",", " ")
        if (cleanTag.isEmpty()) return
        val existing = dao.getConditionProfileByKey(stableKey) ?: return
        val updated = if (isTrigger) {
            val merged = (DoseCheckInTags.parse(existing.triggerTagsCsv) + cleanTag).distinct()
            existing.copy(triggerTagsCsv = DoseCheckInTags.encode(merged))
        } else {
            val merged = (DoseCheckInTags.parse(existing.responseTagsCsv) + cleanTag).distinct()
            existing.copy(responseTagsCsv = DoseCheckInTags.encode(merged))
        }
        dao.updateConditionProfile(updated)
    }

    suspend fun resetBuiltInCondition(stableKey: String) {
        val defaultProfile = BuiltInConditions.defaultForKey(stableKey) ?: return
        val existing = dao.getConditionProfileByKey(stableKey)
        if (existing != null) {
            dao.updateConditionProfile(
                existing.copy(
                    name = defaultProfile.name,
                    responseTagsCsv = defaultProfile.responseTagsCsv,
                    triggerTagsCsv = defaultProfile.triggerTagsCsv,
                    isBuiltIn = true,
                    sortOrder = defaultProfile.sortOrder
                )
            )
        } else {
            dao.insertConditionProfile(defaultProfile)
        }
    }

    suspend fun deleteCustomCondition(stableKey: String) {
        val existing = dao.getConditionProfileByKey(stableKey) ?: return
        if (existing.isBuiltIn) return
        dao.deleteConditionProfileByKey(stableKey)
        // Strip removed custom condition key from any medications referencing it
        val meds = dao.getAllMedicationsOnce()
        for (med in meds) {
            val keys = ConditionTagResolver.parseConditionKeys(med.conditionKeysCsv)
            if (stableKey in keys) {
                val cleaned = ConditionTagResolver.encodeConditionKeys(keys.filterNot { it == stableKey })
                dao.updateMedication(med.copy(conditionKeysCsv = cleaned))
            }
        }
    }

    suspend fun saveMedication(
        medication: MedicationEntity,
        scheduleTimes: List<ScheduleTimeInput>
    ): Long {
        val existing = if (medication.id > 0L) dao.getMedicationById(medication.id) else null
        val medId = if (existing == null) {
            dao.insertMedication(medication)
        } else {
            dao.updateMedication(medication)
            medication.id
        }

        val uniqueTimes = scheduleTimes
            .distinctBy { it.hour to it.minute }
            .sortedWith(compareBy<ScheduleTimeInput> { it.hour }.thenBy { it.minute })
        val desiredKeySet = uniqueTimes.map { it.hour to it.minute }.toSet()

        val oldSchedules = dao.getSchedulesForMedication(medId)
        val keptByTime = mutableMapOf<Pair<Int, Int>, MedicationScheduleEntity>()

        // Preserve existing schedule rows (and their IDs) for unchanged times so today's logged
        // intake records, delays, and alarms stay linked when editing tags, dosage, or notes.
        for (old in oldSchedules) {
            val key = old.hour to old.minute
            if (key in desiredKeySet && key !in keptByTime) {
                keptByTime[key] = old
            } else {
                scheduler.cancelPendingFollowUps(medId, old.id)
                scheduler.cancelScheduleAlarm(old.id)
                dao.deleteScheduleById(old.id)
            }
        }

        val savedMed = dao.getMedicationById(medId) ?: medication.copy(id = medId)
        val todayIso = DateTimeFormatters.todayIsoDate()
        val todayLogsForMed = dao.getIntakeLogsForMedicationOnDate(medId, todayIso)
        val nowMillis = System.currentTimeMillis()
        val jitterChanged = existing != null && existing.jitterMinutes != savedMed.jitterMinutes

        val finalSchedules = mutableListOf<MedicationScheduleEntity>()
        for (time in uniqueTimes) {
            val key = time.hour to time.minute
            val kept = keptByTime[key]
            if (kept != null) {
                finalSchedules.add(kept)
            } else {
                val newEntity = MedicationScheduleEntity(
                    medicationId = medId,
                    hour = time.hour,
                    minute = time.minute,
                    isEnabled = true
                )
                val newId = dao.insertSchedule(newEntity)
                finalSchedules.add(newEntity.copy(id = newId))
            }
        }

        val validScheduleIds = finalSchedules.map { it.id }.toSet()

        // Re-link any orphaned scheduled logs for today (e.g., if a user re-added a previously removed slot)
        for (sched in finalSchedules) {
            val matchedTodayLog = DoseSlotMatcher.findMatchingLog(todayLogsForMed, sched, validScheduleIds)
            if (matchedTodayLog != null && matchedTodayLog.scheduleId != sched.id) {
                dao.updateIntakeLogScheduleId(matchedTodayLog.id, sched.id)
            }
            val alreadyLoggedToday = matchedTodayLog != null
            val wasNewlyAdded = (sched.hour to sched.minute) !in keptByTime
            val hasActiveDelay = sched.delayedUntilMillis > nowMillis
            val needsReschedule = wasNewlyAdded ||
                jitterChanged ||
                sched.nextRandomizedTriggerMillis <= nowMillis

            if (needsReschedule && !hasActiveDelay) {
                scheduler.scheduleNextRandomizedDose(
                    medication = savedMed,
                    schedule = sched,
                    forceTomorrow = alreadyLoggedToday
                )
            }
        }

        scheduler.scheduleRefillCheckIfLow(savedMed)
        SageDoseWidgetUpdater.refreshAll(context)
        return medId
    }

    suspend fun deleteMedication(medicationId: Long) {
        val schedules = dao.getSchedulesForMedication(medicationId)
        schedules.forEach {
            scheduler.cancelScheduleAlarm(it.id)
            NotificationHelper.cancelDoseNotification(context, medicationId, it.id)
        }
        scheduler.cancelRefillAlarm(medicationId)
        dao.deleteMedicationById(medicationId)
        SageDoseWidgetUpdater.refreshAll(context)
    }

    suspend fun adjustDosage(
        medicationId: Long,
        newDoseAmount: Double,
        newMaxDoseAmount: Double?,
        newDoseUnit: String,
        newStrengthPerUnit: Double?,
        newAllowHalfSteps: Boolean?,
        newSupplyUnitsPerDose: Double?,
        reason: String
    ) {
        val med = dao.getMedicationById(medicationId) ?: return
        val normalizedMax = newMaxDoseAmount?.takeIf { it > newDoseAmount }
        val adjustment = DosageAdjustmentEntity(
            medicationId = medicationId,
            previousDoseAmount = med.doseAmount,
            previousMaxDoseAmount = med.maxDoseAmount,
            previousDoseUnit = med.doseUnit,
            newDoseAmount = newDoseAmount,
            newMaxDoseAmount = normalizedMax,
            newDoseUnit = newDoseUnit,
            adjustedAtMillis = System.currentTimeMillis(),
            reason = reason.trim()
        )
        dao.insertDosageAdjustment(adjustment)
        val candidate = med.copy(
            doseAmount = newDoseAmount,
            maxDoseAmount = normalizedMax,
            doseUnit = newDoseUnit,
            strengthPerUnit = newStrengthPerUnit?.takeIf { it > 0.0 },
            allowHalfSteps = newAllowHalfSteps ?: med.allowHalfSteps
        )
        val computedBaseSupply = newSupplyUnitsPerDose
            ?: DoseSupplyCalculator.calculateSupplyDeduction(candidate, newDoseAmount).coerceAtLeast(0.05)
        dao.updateMedication(candidate.copy(supplyUnitsPerDose = computedBaseSupply))
        SageDoseWidgetUpdater.refreshAll(context)
    }

    suspend fun delayDose(
        medicationId: Long,
        scheduleId: Long,
        scheduledHour: Int,
        scheduledMinute: Int,
        delayMinutes: Int
    ): Long {
        val triggerMillis = scheduler.scheduleDelayedDose(
            medicationId = medicationId,
            scheduleId = scheduleId,
            scheduledHour = scheduledHour,
            scheduledMinute = scheduledMinute,
            delayMinutes = delayMinutes
        )
        SageDoseWidgetUpdater.refreshAll(context)
        return triggerMillis
    }

    suspend fun clearDoseDelay(scheduleId: Long) {
        scheduler.clearDelayedDose(scheduleId)
        SageDoseWidgetUpdater.refreshAll(context)
    }

    suspend fun logRefill(medicationId: Long, addedAmount: Double) {
        val med = dao.getMedicationById(medicationId) ?: return
        val newSupply = DoseSupplyCalculator.roundSupply((med.remainingSupply + addedAmount).coerceAtLeast(0.0))
        dao.updateRemainingSupply(medicationId, newSupply)
        val updated = med.copy(remainingSupply = newSupply)
        scheduler.scheduleRefillCheckIfLow(updated)
    }

    suspend fun reconcileSupply(medicationId: Long, exactSupplyCount: Double) {
        val med = dao.getMedicationById(medicationId) ?: return
        val normalized = DoseSupplyCalculator.roundSupply(exactSupplyCount.coerceAtLeast(0.0))
        dao.updateRemainingSupply(medicationId, normalized)
        val updated = med.copy(remainingSupply = normalized)
        scheduler.scheduleRefillCheckIfLow(updated)
    }

    suspend fun updateLogCheckIn(
        logId: Long,
        tags: List<String>,
        triggerTags: List<String>,
        note: String,
        newDoseAmount: Double? = null
    ) {
        val encodedTags = DoseCheckInTags.encode(tags)
        val encodedTriggers = DoseCheckInTags.encode(triggerTags)
        val cleanNote = note.trim()

        val existing = dao.getIntakeLogById(logId)
        val safeNewDose = newDoseAmount?.takeIf { it > 0.0 }?.let { DoseSupplyCalculator.roundSupply(it) }
        if (existing != null &&
            existing.status == IntakeStatus.TAKEN &&
            safeNewDose != null &&
            abs(safeNewDose - existing.doseAmountSnapshot) > 0.001
        ) {
            val med = dao.getMedicationById(existing.medicationId)
            val newDeducted = if (med != null && existing.supplyDeductedSnapshot > 0.0) {
                DoseSupplyCalculator.calculateSupplyDeduction(med, safeNewDose)
            } else {
                existing.supplyDeductedSnapshot
            }
            dao.updateIntakeLogDoseAndCheckIn(
                logId = logId,
                doseAmount = safeNewDose,
                supplyDeducted = newDeducted,
                feelTagsCsv = encodedTags,
                triggerTagsCsv = encodedTriggers,
                note = cleanNote
            )
            if (med != null && abs(newDeducted - existing.supplyDeductedSnapshot) > 0.0001) {
                val restored = med.remainingSupply + existing.supplyDeductedSnapshot
                val reconciledSupply = DoseSupplyCalculator.roundSupply((restored - newDeducted).coerceAtLeast(0.0))
                dao.updateRemainingSupply(med.id, reconciledSupply)
                val updatedMed = med.copy(remainingSupply = reconciledSupply)
                triggerRefillAlertIfCrossedThreshold(med, updatedMed)
                scheduler.scheduleRefillCheckIfLow(updatedMed)
            }
        } else {
            dao.updateIntakeLogCheckIn(
                logId = logId,
                feelTagsCsv = encodedTags,
                triggerTagsCsv = encodedTriggers,
                note = cleanNote
            )
        }
        SageDoseWidgetUpdater.refreshAll(context)
    }

    suspend fun logUnscheduledBoosterDose(
        medicationId: Long,
        actualDoseAmount: Double,
        tags: List<String> = emptyList(),
        triggerTags: List<String> = emptyList(),
        note: String = ""
    ): IntakeLogEntity? {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val med = dao.getMedicationById(medicationId) ?: return null
        val safeDose = actualDoseAmount.coerceAtLeast(0.01)
        val deducted = DoseSupplyCalculator.calculateSupplyDeduction(med, safeDose)
        val newSupply = DoseSupplyCalculator.roundSupply((med.remainingSupply - deducted).coerceAtLeast(0.0))

        val log = IntakeLogEntity(
            medicationId = medicationId,
            scheduleId = null,
            scheduledDate = DateTimeFormatters.todayIsoDate(now),
            scheduledHour = cal.get(Calendar.HOUR_OF_DAY),
            scheduledMinute = cal.get(Calendar.MINUTE),
            actualTimestampMillis = now,
            localZoneOffsetSeconds = DateTimeFormatters.localZoneOffsetSeconds(now),
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = safeDose,
            doseUnitSnapshot = med.doseUnit,
            supplyDeductedSnapshot = deducted,
            note = note.trim().ifBlank { "Extra / as-needed dose" },
            feelTagsCsv = DoseCheckInTags.encode(tags),
            triggerTagsCsv = DoseCheckInTags.encode(triggerTags)
        )
        val insertedId = dao.insertIntakeLog(log)
        dao.updateRemainingSupply(medicationId, newSupply)

        val updatedMed = med.copy(remainingSupply = newSupply)
        triggerRefillAlertIfCrossedThreshold(med, updatedMed)
        scheduler.scheduleRefillCheckIfLow(updatedMed)
        SageDoseWidgetUpdater.refreshAll(context)
        return log.copy(id = insertedId)
    }

    private suspend fun triggerRefillAlertIfCrossedThreshold(
        previousMed: MedicationEntity,
        updatedMed: MedicationEntity
    ) {
        if (previousMed.remainingSupply > previousMed.lowSupplyThreshold &&
            updatedMed.remainingSupply <= updatedMed.lowSupplyThreshold
        ) {
            val prefs = preferencesRepository.getSnapshot()
            val dailyCount = dao.getSchedulesForMedication(updatedMed.id).count { it.isEnabled }.coerceAtLeast(1)
            val recentLogs = dao.getLogsForMedicationSince(
                medicationId = updatedMed.id,
                startDate = DateTimeFormatters.isoDateDaysAgo(13)
            )
            val forecast = DoseSupplyCalculator.computeRefillForecast(
                medication = updatedMed,
                enabledScheduleCount = dailyCount,
                medicationLogs = recentLogs
            )
            NotificationHelper.showRefillAlertNotification(
                context = context,
                prefs = prefs,
                medicationId = updatedMed.id,
                medicationName = updatedMed.name,
                remainingSupply = updatedMed.remainingSupply,
                supplyUnitLabel = updatedMed.supplyUnitLabel,
                daysRemaining = forecast.typicalDaysLeft,
                maxDoseDaysRemaining = if (forecast.hasDistinctMaxRange) forecast.maxDoseDaysLeft else null,
                estimatedRunOutDate = forecast.estimatedRunOutDate
            )
            dao.updateLastRefillAlertMillis(updatedMed.id, System.currentTimeMillis())
        }
    }

    suspend fun logDose(
        medicationId: Long,
        scheduleId: Long?,
        scheduledDate: String,
        scheduledHour: Int,
        scheduledMinute: Int,
        status: IntakeStatus,
        actualDoseAmount: Double? = null,
        note: String = "",
        feelTags: List<String> = emptyList(),
        triggerTags: List<String> = emptyList()
    ): IntakeLogEntity? {
        val med = dao.getMedicationById(medicationId) ?: return null
        val existingSlot = if (scheduleId != null) {
            val direct = dao.getIntakeLogForSlot(medicationId, scheduleId, scheduledDate)
            if (direct != null) {
                direct
            } else {
                val medSchedules = dao.getSchedulesForMedication(medicationId)
                val targetSchedule = medSchedules.firstOrNull { it.id == scheduleId }
                if (targetSchedule != null) {
                    DoseSlotMatcher.findMatchingLog(
                        dayLogsForMedication = dao.getIntakeLogsForMedicationOnDate(medicationId, scheduledDate),
                        schedule = targetSchedule,
                        validScheduleIds = medSchedules.map { it.id }.toSet()
                    )
                } else null
            }
        } else {
            null
        }

        // Restore previous deduction if overwriting an existing slot log
        var currentSupply = med.remainingSupply
        if (existingSlot != null && existingSlot.status == IntakeStatus.TAKEN) {
            currentSupply += existingSlot.supplyDeductedSnapshot
        }

        val resolvedDoseAmount = (actualDoseAmount ?: med.doseAmount).coerceAtLeast(0.01)
        val deducted = if (status == IntakeStatus.TAKEN) {
            DoseSupplyCalculator.calculateSupplyDeduction(med, resolvedDoseAmount)
        } else {
            0.0
        }
        val newSupply = DoseSupplyCalculator.roundSupply((currentSupply - deducted).coerceAtLeast(0.0))

        val actualTs = System.currentTimeMillis()
        val log = IntakeLogEntity(
            id = existingSlot?.id ?: 0L,
            medicationId = medicationId,
            scheduleId = scheduleId,
            scheduledDate = scheduledDate,
            scheduledHour = scheduledHour,
            scheduledMinute = scheduledMinute,
            actualTimestampMillis = actualTs,
            localZoneOffsetSeconds = DateTimeFormatters.localZoneOffsetSeconds(actualTs),
            status = status,
            doseAmountSnapshot = resolvedDoseAmount,
            doseUnitSnapshot = med.doseUnit,
            supplyDeductedSnapshot = deducted,
            note = note,
            feelTagsCsv = DoseCheckInTags.encode(feelTags),
            triggerTagsCsv = DoseCheckInTags.encode(triggerTags)
        )
        val insertedId = dao.insertIntakeLog(log)
        dao.updateRemainingSupply(medicationId, newSupply)

        val updatedMed = med.copy(remainingSupply = newSupply)
        if (scheduleId != null) {
            // Clear any active sticky notification, delay, and repeat nudges once resolved
            scheduler.cancelPendingFollowUps(medicationId, scheduleId)
            val schedule = dao.getScheduleById(scheduleId)
            if (schedule != null) {
                scheduler.scheduleNextRandomizedDose(updatedMed, schedule, forceTomorrow = true)
            }
        }

        // Trigger immediate low-supply refill alert if crossing threshold
        if (status == IntakeStatus.TAKEN) {
            triggerRefillAlertIfCrossedThreshold(med, updatedMed)
        }
        scheduler.scheduleRefillCheckIfLow(updatedMed)
        SageDoseWidgetUpdater.refreshAll(context)

        return log.copy(id = insertedId)
    }

    suspend fun logRetroactiveDose(
        medicationId: Long,
        scheduleId: Long?,
        scheduledDate: String,
        scheduledHour: Int,
        scheduledMinute: Int,
        actualTimestampMillis: Long,
        status: IntakeStatus,
        actualDoseAmount: Double? = null,
        deductSupply: Boolean = true,
        note: String = ""
    ): IntakeLogEntity? {
        val med = dao.getMedicationById(medicationId) ?: return null
        val existingSlot = if (scheduleId != null) {
            val direct = dao.getIntakeLogForSlot(medicationId, scheduleId, scheduledDate)
            if (direct != null) {
                direct
            } else {
                val medSchedules = dao.getSchedulesForMedication(medicationId)
                val targetSchedule = medSchedules.firstOrNull { it.id == scheduleId }
                if (targetSchedule != null) {
                    DoseSlotMatcher.findMatchingLog(
                        dayLogsForMedication = dao.getIntakeLogsForMedicationOnDate(medicationId, scheduledDate),
                        schedule = targetSchedule,
                        validScheduleIds = medSchedules.map { it.id }.toSet()
                    )
                } else null
            }
        } else {
            null
        }

        var currentSupply = med.remainingSupply
        if (existingSlot != null && existingSlot.status == IntakeStatus.TAKEN) {
            currentSupply += existingSlot.supplyDeductedSnapshot
        }

        val resolvedDoseAmount = (actualDoseAmount ?: med.doseAmount).coerceAtLeast(0.01)
        val deducted = if (status == IntakeStatus.TAKEN && deductSupply) {
            DoseSupplyCalculator.calculateSupplyDeduction(med, resolvedDoseAmount)
        } else {
            0.0
        }
        val newSupply = DoseSupplyCalculator.roundSupply((currentSupply - deducted).coerceAtLeast(0.0))

        val log = IntakeLogEntity(
            id = existingSlot?.id ?: 0L,
            medicationId = medicationId,
            scheduleId = scheduleId,
            scheduledDate = scheduledDate,
            scheduledHour = scheduledHour,
            scheduledMinute = scheduledMinute,
            actualTimestampMillis = actualTimestampMillis,
            localZoneOffsetSeconds = DateTimeFormatters.localZoneOffsetSeconds(actualTimestampMillis),
            status = status,
            doseAmountSnapshot = resolvedDoseAmount,
            doseUnitSnapshot = med.doseUnit,
            supplyDeductedSnapshot = deducted,
            note = note.trim()
        )
        val insertedId = dao.insertIntakeLog(log)
        if (newSupply != med.remainingSupply) {
            dao.updateRemainingSupply(medicationId, newSupply)
            scheduler.scheduleRefillCheckIfLow(med.copy(remainingSupply = newSupply))
        }
        SageDoseWidgetUpdater.refreshAll(context)
        return log.copy(id = insertedId)
    }

    suspend fun undoIntakeLog(log: IntakeLogEntity) {
        dao.deleteIntakeLogById(log.id)
        if (log.status == IntakeStatus.TAKEN) {
            val med = dao.getMedicationById(log.medicationId)
            if (med != null) {
                val restoredSupply = med.remainingSupply + log.supplyDeductedSnapshot
                dao.updateRemainingSupply(med.id, restoredSupply)
                scheduler.scheduleRefillCheckIfLow(med.copy(remainingSupply = restoredSupply))
            }
        }
        if (log.scheduleId != null) {
            val med = dao.getMedicationById(log.medicationId)
            val schedule = dao.getScheduleById(log.scheduleId)
            if (med != null && schedule != null) {
                scheduler.scheduleNextRandomizedDose(med, schedule, forceTomorrow = false)
            }
        }
        SageDoseWidgetUpdater.refreshAll(context)
    }

    suspend fun getAllSnapshot(): FullDataSnapshot {
        return FullDataSnapshot(
            medications = dao.getAllMedicationsOnce(),
            schedules = dao.getAllSchedulesOnce(),
            intakeLogs = dao.getAllIntakeLogsOnce(),
            dosageAdjustments = dao.getAllDosageAdjustmentsOnce(),
            conditionProfiles = dao.getAllConditionProfilesOnce()
        )
    }

    suspend fun replaceAllDataAndReschedule(snapshot: FullDataSnapshot) {
        // Cancel current alarms first
        dao.getAllSchedulesOnce().forEach { scheduler.cancelScheduleAlarm(it.id) }
        dao.getAllMedicationsOnce().forEach { scheduler.cancelRefillAlarm(it.id) }

        dao.replaceAllData(
            medications = snapshot.medications,
            schedules = snapshot.schedules,
            intakeLogs = snapshot.intakeLogs,
            dosageAdjustments = snapshot.dosageAdjustments,
            conditionProfiles = snapshot.conditionProfiles
        )
        ensureBuiltInConditionsSeeded()
        scheduler.rescheduleAll()
        SageDoseWidgetUpdater.refreshAll(context)
    }
}

data class FullDataSnapshot(
    val medications: List<MedicationEntity>,
    val schedules: List<MedicationScheduleEntity>,
    val intakeLogs: List<IntakeLogEntity>,
    val dosageAdjustments: List<DosageAdjustmentEntity>,
    val conditionProfiles: List<ConditionProfileEntity> = emptyList()
)

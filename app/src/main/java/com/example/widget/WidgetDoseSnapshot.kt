package com.example.widget

import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import com.example.util.DateTimeFormatters
import com.example.util.DoseSlotMatcher
import com.example.util.DoseSupplyCalculator
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max

data class WidgetUpcomingDose(
    val medication: MedicationEntity,
    val schedule: MedicationScheduleEntity,
    val plannedAmount: Double,
    val isModifiedFromDefault: Boolean,
    val isDueNow: Boolean,
    val isDelayed: Boolean,
    val timeLabel: String
)

data class WidgetPreviousDose(
    val log: IntakeLogEntity,
    val medicationName: String,
    val isTaken: Boolean,
    val hasCheckIn: Boolean,
    val tagCount: Int,
    val summaryText: String
)

data class WidgetDoseSnapshot(
    val todayIso: String,
    val hasMedications: Boolean,
    val todayTakenCount: Int,
    val todayScheduledCount: Int,
    val nextUpcoming: WidgetUpcomingDose?,
    val tomorrowFirstDoseLabel: String?,
    val previousDosesToday: List<WidgetPreviousDose>
)

object WidgetDoseMath {

    fun stepSizeFor(medication: MedicationEntity): Double {
        val strength = medication.strengthPerUnit?.takeIf { it > 0.0 }
        val base = medication.doseAmount.coerceAtLeast(0.01)
        return when {
            medication.allowHalfSteps && strength != null -> strength / 2.0
            medication.allowHalfSteps && DoseSupplyCalculator.isCountableUnit(medication.doseUnit) -> 0.5
            medication.allowHalfSteps -> (base / 2.0).coerceAtLeast(0.25)
            strength != null -> strength
            DoseSupplyCalculator.isCountableUnit(medication.doseUnit) -> if (base < 1.0) 0.5 else 0.5
            medication.maxDoseAmount != null && medication.maxDoseAmount > base -> {
                val diff = medication.maxDoseAmount - base
                if (diff >= 1.0) (diff / 2.0).coerceAtLeast(0.5) else diff
            }
            else -> (base / 2.0).coerceAtLeast(0.5)
        }.let { DoseSupplyCalculator.roundSupply(it).coerceAtLeast(0.25) }
    }

    fun minAllowedAmount(medication: MedicationEntity): Double {
        val step = stepSizeFor(medication)
        val halfBase = DoseSupplyCalculator.roundSupply(medication.doseAmount / 2.0)
        return minOf(step, halfBase).coerceAtLeast(0.25)
    }

    fun maxAllowedAmount(medication: MedicationEntity): Double {
        val baseMax = medication.maxDoseAmount?.takeIf { it > medication.doseAmount } ?: medication.doseAmount
        return DoseSupplyCalculator.roundSupply(max(baseMax * 2.0, medication.doseAmount * 3.0))
            .coerceAtLeast(medication.doseAmount)
    }

    fun stepUp(medication: MedicationEntity, currentAmount: Double): Double {
        val step = stepSizeFor(medication)
        val maxAmt = maxAllowedAmount(medication)
        val next = DoseSupplyCalculator.roundSupply(currentAmount + step)
        return next.coerceAtMost(maxAmt)
    }

    fun stepDown(medication: MedicationEntity, currentAmount: Double): Double {
        val step = stepSizeFor(medication)
        val minAmt = minAllowedAmount(medication)
        val next = DoseSupplyCalculator.roundSupply(currentAmount - step)
        return next.coerceAtLeast(minAmt)
    }

    fun formatCompactDose(amount: Double, unit: String): String {
        val qty = DoseSupplyCalculator.formatFractionFriendly(amount)
        val cleanUnit = unit.trim()
        val shortUnit = if (DoseSupplyCalculator.isCountableUnit(cleanUnit)) {
            DoseSupplyCalculator.shortSupplyUnit(amount, cleanUnit)
        } else {
            cleanUnit
        }
        return if (shortUnit.isBlank()) qty else "$qty $shortUnit"
    }
}

object WidgetSnapshotBuilder {

    fun build(
        medications: List<MedicationWithSchedules>,
        todayLogs: List<IntakeLogEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        pendingAmountForSchedule: (scheduleId: Long) -> Double? = { null }
    ): WidgetDoseSnapshot {
        val todayIso = DateTimeFormatters.todayIsoDate(nowMillis, timeZone)
        val medLookup = medications.associateBy { it.medication.id }
        val activeMeds = medications.filter { it.medication.isActive }

        var totalScheduled = 0
        var totalTakenScheduled = 0

        data class PendingCandidate(
            val med: MedicationEntity,
            val schedule: MedicationScheduleEntity,
            val effectiveMillis: Long,
            val isDelayed: Boolean
        )

        val pendingCandidates = mutableListOf<PendingCandidate>()
        val allEnabledSlots = mutableListOf<Pair<MedicationEntity, MedicationScheduleEntity>>()

        for (medWithSchedules in activeMeds) {
            val med = medWithSchedules.medication
            val enabledSchedules = medWithSchedules.schedules.filter { it.isEnabled }
            val validScheduleIds = medWithSchedules.schedules.map { it.id }.toSet()
            val medTodayLogs = todayLogs.filter { it.medicationId == med.id }

            for (schedule in enabledSchedules) {
                totalScheduled++
                allEnabledSlots.add(med to schedule)

                val matchedLog = DoseSlotMatcher.findMatchingLog(
                    dayLogsForMedication = medTodayLogs,
                    schedule = schedule,
                    validScheduleIds = validScheduleIds
                )
                if (matchedLog != null) {
                    if (matchedLog.status == IntakeStatus.TAKEN) {
                        totalTakenScheduled++
                    }
                } else {
                    val isDelayed = schedule.delayedUntilMillis > nowMillis + 5_000L
                    val scheduledMillis = DateTimeFormatters.epochMillisForIsoDateAndTime(
                        isoDate = todayIso,
                        hour24 = schedule.hour,
                        minute = schedule.minute,
                        timeZone = timeZone
                    )
                    val effectiveMillis = if (isDelayed) schedule.delayedUntilMillis else scheduledMillis
                    pendingCandidates.add(
                        PendingCandidate(
                            med = med,
                            schedule = schedule,
                            effectiveMillis = effectiveMillis,
                            isDelayed = isDelayed
                        )
                    )
                }
            }
        }

        val nextCandidate = pendingCandidates.minByOrNull { it.effectiveMillis }
        val nextUpcoming = nextCandidate?.let { candidate ->
            val overrideAmt = pendingAmountForSchedule(candidate.schedule.id)
                ?.takeIf { it > 0.0 }
            val plannedAmt = overrideAmt ?: candidate.med.doseAmount
            val isModified = abs(plannedAmt - candidate.med.doseAmount) > 0.001
            val isDueNow = !candidate.isDelayed && candidate.effectiveMillis <= nowMillis + 15 * 60_000L
            val timeLabel = if (candidate.isDelayed) {
                "Delayed · ${DateTimeFormatters.formatTimestampTime(candidate.schedule.delayedUntilMillis, timeZone)}"
            } else {
                DateTimeFormatters.formatTime12h(candidate.schedule.hour, candidate.schedule.minute)
            }
            WidgetUpcomingDose(
                medication = candidate.med,
                schedule = candidate.schedule,
                plannedAmount = plannedAmt,
                isModifiedFromDefault = isModified,
                isDueNow = isDueNow,
                isDelayed = candidate.isDelayed,
                timeLabel = timeLabel
            )
        }

        val tomorrowFirstDoseLabel = if (nextUpcoming == null && allEnabledSlots.isNotEmpty()) {
            val earliest = allEnabledSlots.minByOrNull { (_, s) -> s.hour * 60 + s.minute }
            earliest?.let { (med, sched) ->
                "Next: ${med.name} · Tomorrow ${DateTimeFormatters.formatTime12h(sched.hour, sched.minute)}"
            }
        } else {
            null
        }

        // Build today's logged doses, prioritizing taken doses that still need a check-in
        val previousDosesToday = todayLogs
            .filter { it.status == IntakeStatus.TAKEN || it.status == IntakeStatus.SKIPPED }
            .map { log ->
                val medName = medLookup[log.medicationId]?.medication?.name ?: "Medication"
                val isTaken = log.status == IntakeStatus.TAKEN
                val feelTags = DoseCheckInTags.parse(log.feelTagsCsv)
                val triggerTags = DoseCheckInTags.parse(log.triggerTagsCsv)
                val tagCount = feelTags.size + triggerTags.size
                val hasCheckIn = tagCount > 0 || log.note.isNotBlank()
                val timeStr = if (isTaken) {
                    DateTimeFormatters.formatTimestampTime(log.actualTimestampMillis, timeZone)
                } else {
                    DateTimeFormatters.formatTime12h(log.scheduledHour, log.scheduledMinute)
                }
                val summary = if (isTaken) {
                    val doseStr = WidgetDoseMath.formatCompactDose(log.doseAmountSnapshot, log.doseUnitSnapshot)
                    "$medName · $doseStr · $timeStr"
                } else {
                    "$medName · Skipped · $timeStr"
                }
                WidgetPreviousDose(
                    log = log,
                    medicationName = medName,
                    isTaken = isTaken,
                    hasCheckIn = hasCheckIn,
                    tagCount = tagCount,
                    summaryText = summary
                )
            }
            .sortedWith(
                compareByDescending<WidgetPreviousDose> { it.isTaken && !it.hasCheckIn }
                    .thenByDescending { it.isTaken }
                    .thenByDescending { it.log.actualTimestampMillis }
            )

        return WidgetDoseSnapshot(
            todayIso = todayIso,
            hasMedications = activeMeds.isNotEmpty(),
            todayTakenCount = totalTakenScheduled,
            todayScheduledCount = totalScheduled,
            nextUpcoming = nextUpcoming,
            tomorrowFirstDoseLabel = tomorrowFirstDoseLabel,
            previousDosesToday = previousDosesToday
        )
    }
}

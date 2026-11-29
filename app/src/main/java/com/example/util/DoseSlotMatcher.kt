package com.example.util

import com.example.data.model.IntakeLogEntity
import com.example.data.model.MedicationScheduleEntity

/**
 * Matches a scheduled dose slot to its corresponding intake log on a given day.
 *
 * Primarily matches by exact `scheduleId`, with a safe fallback for legacy/orphaned
 * scheduled logs whose `scheduleId` no longer exists in the medication's active schedules
 * (for example, after an older version re-created schedule rows on edit). Unscheduled
 * PRN / extra booster logs (`scheduleId == null`) are never matched to a scheduled slot.
 */
object DoseSlotMatcher {

    fun findMatchingLog(
        dayLogsForMedication: List<IntakeLogEntity>,
        schedule: MedicationScheduleEntity,
        validScheduleIds: Set<Long>
    ): IntakeLogEntity? {
        val exactMatch = dayLogsForMedication.firstOrNull {
            it.medicationId == schedule.medicationId && it.scheduleId == schedule.id
        }
        if (exactMatch != null) return exactMatch

        return dayLogsForMedication.firstOrNull { log ->
            log.medicationId == schedule.medicationId &&
                log.scheduleId != null &&
                log.scheduleId !in validScheduleIds &&
                log.scheduledHour == schedule.hour &&
                log.scheduledMinute == schedule.minute
        }
    }
}

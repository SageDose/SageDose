package com.example.domain

import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import com.example.util.DateTimeFormatters
import com.example.util.DoseSlotMatcher
import java.util.TimeZone

data class UnloggedYesterdaySlot(
    val medication: MedicationEntity,
    val schedule: MedicationScheduleEntity,
    val scheduledDateIso: String
)

data class YesterdayCatchUpResult(
    val todayIsoDate: String,
    val yesterdayIsoDate: String,
    val unloggedSlots: List<UnloggedYesterdaySlot>
)

/**
 * Pure domain evaluator for the post-midnight "Catch up on Yesterday" queue.
 * Determines yesterday's local calendar date in the active TimeZone (handling midnight rollover,
 * DST 23h/25h days, and timezone changes) and returns enabled schedules that have no intake log
 * recorded for yesterday.
 */
class YesterdayCatchUpEvaluator {

    fun evaluate(
        medications: List<MedicationWithSchedules>,
        allLogs: List<IntakeLogEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): YesterdayCatchUpResult {
        val todayIso = DateTimeFormatters.todayIsoDate(nowMillis, timeZone)
        val yesterdayIso = DateTimeFormatters.isoDateDaysAgo(1, nowMillis, timeZone)
        val yesterdayLogsByMed = allLogs
            .filter { it.scheduledDate == yesterdayIso }
            .groupBy { it.medicationId }

        val unlogged = mutableListOf<UnloggedYesterdaySlot>()
        for (medWithSchedules in medications) {
            val med = medWithSchedules.medication
            if (!med.isActive) continue
            val medCreatedIso = DateTimeFormatters.todayIsoDate(med.createdAtMillis, timeZone)
            // Only prompt catch-up for medications that existed on or before yesterday
            if (medCreatedIso > yesterdayIso) continue

            val validScheduleIds = medWithSchedules.schedules.map { it.id }.toSet()
            val medYesterdayLogs = yesterdayLogsByMed[med.id].orEmpty()
            for (schedule in medWithSchedules.schedules.filter { it.isEnabled }) {
                val matched = DoseSlotMatcher.findMatchingLog(
                    dayLogsForMedication = medYesterdayLogs,
                    schedule = schedule,
                    validScheduleIds = validScheduleIds
                )
                if (matched == null) {
                    unlogged.add(
                        UnloggedYesterdaySlot(
                            medication = med,
                            schedule = schedule,
                            scheduledDateIso = yesterdayIso
                        )
                    )
                }
            }
        }

        unlogged.sortWith(
            compareBy<UnloggedYesterdaySlot> { it.schedule.hour }
                .thenBy { it.schedule.minute }
        )

        return YesterdayCatchUpResult(
            todayIsoDate = todayIso,
            yesterdayIsoDate = yesterdayIso,
            unloggedSlots = unlogged
        )
    }
}

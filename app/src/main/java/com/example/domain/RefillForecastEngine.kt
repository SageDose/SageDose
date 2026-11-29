package com.example.domain

import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import com.example.util.RefillForecast
import java.util.TimeZone
import kotlin.math.floor

/**
 * Pure domain engine for consumption-continuous refill burn-rate forecasting.
 * Computes both:
 * - Typical daily burn (rolling 14-day actual consumption once >= 3 distinct days are logged,
 *   including scheduled, half-step, variable, and unscheduled rescue/extra doses), and
 * - Max-dose daily burn (worst-case prescribed daily usage, never lower than typical burn).
 */
class RefillForecastEngine {

    fun forecast(
        medication: MedicationEntity,
        enabledScheduleCount: Int,
        medicationLogs: List<IntakeLogEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RefillForecast {
        val todayIso = DateTimeFormatters.todayIsoDate(nowMillis, timeZone)
        val windowStartIso = DateTimeFormatters.isoDateDaysAgo(13, nowMillis, timeZone)

        val recentTakenLogs = medicationLogs.filter { log ->
            log.medicationId == medication.id &&
                log.status == IntakeStatus.TAKEN &&
                log.scheduledDate >= windowStartIso &&
                log.scheduledDate <= todayIso
        }

        val distinctDates = recentTakenLogs.map { it.scheduledDate }.distinct().sorted()
        val baselineDaily = DoseSupplyCalculator.effectiveDailySupplyConsumption(medication, enabledScheduleCount)
        val prescribedMaxDaily = DoseSupplyCalculator.maxDailySupplyConsumption(medication, enabledScheduleCount)

        val usingActualHistory = distinctDates.size >= 3
        val typicalDaily = if (usingActualHistory) {
            val earliestIso = distinctDates.first()
            val spanDays = (DateTimeFormatters.daysBetweenIsoDates(earliestIso, todayIso) + 1)
                .coerceIn(distinctDates.size, 14)
            val totalConsumed = recentTakenLogs.sumOf { log ->
                if (log.supplyDeductedSnapshot > 0.0) {
                    log.supplyDeductedSnapshot
                } else {
                    DoseSupplyCalculator.calculateSupplyDeduction(medication, log.doseAmountSnapshot)
                }
            }
            DoseSupplyCalculator.roundSupply((totalConsumed / spanDays.toDouble()).coerceAtLeast(0.05))
        } else {
            DoseSupplyCalculator.roundSupply(baselineDaily)
        }

        val effectiveMaxDaily = DoseSupplyCalculator.roundSupply(maxOf(prescribedMaxDaily, typicalDaily))
        val safeSupply = medication.remainingSupply.coerceAtLeast(0.0)
        val typicalDays = if (typicalDaily > 0.0) {
            floor(safeSupply / typicalDaily).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val rawMaxDays = if (effectiveMaxDaily > 0.0) {
            floor(safeSupply / effectiveMaxDaily).toInt().coerceAtLeast(0)
        } else {
            0
        }
        val maxDays = minOf(typicalDays, rawMaxDays)
        val hasDistinctMaxRange =
            (medication.maxDoseAmount != null && medication.maxDoseAmount > medication.doseAmount) ||
                maxDays < typicalDays

        val runOutDate = DateTimeFormatters.formatFutureDateInDays(typicalDays, nowMillis, timeZone)
        val earliestDate = DateTimeFormatters.formatFutureDateInDays(maxDays, nowMillis, timeZone)
        val pharmacyLead = when {
            typicalDays <= 5 -> "Call soon"
            typicalDays <= 45 -> DateTimeFormatters.formatFutureDateInDays(
                (typicalDays - 5).coerceAtLeast(1),
                nowMillis,
                timeZone
            )
            else -> null
        }

        return RefillForecast(
            typicalDailyBurn = typicalDaily,
            maxDailyBurn = effectiveMaxDaily,
            typicalDaysLeft = typicalDays,
            maxDoseDaysLeft = maxDays,
            usingActualHistory = usingActualHistory,
            activeLoggedDays = distinctDates.size,
            hasDistinctMaxRange = hasDistinctMaxRange,
            estimatedRunOutDate = runOutDate,
            earliestRunOutDate = earliestDate,
            callPharmacyByDate = pharmacyLead
        )
    }
}

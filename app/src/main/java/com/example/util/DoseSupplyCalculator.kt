package com.example.util

import com.example.data.model.IntakeLogEntity
import com.example.data.model.MedicationEntity
import com.example.domain.DoubleDoseGuard
import com.example.domain.RefillForecastEngine
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.round

data class QuickDoseOption(
    val amount: Double,
    val primaryLabel: String,
    val supplyUnits: Double,
    val supplySubtitle: String?
)

data class RefillForecast(
    val typicalDailyBurn: Double,
    val maxDailyBurn: Double,
    val typicalDaysLeft: Int,
    val maxDoseDaysLeft: Int,
    val usingActualHistory: Boolean,
    val activeLoggedDays: Int,
    val hasDistinctMaxRange: Boolean,
    val estimatedRunOutDate: String,
    val earliestRunOutDate: String,
    val callPharmacyByDate: String?
)

object DoseSupplyCalculator {

    private val countableUnits = setOf(
        "tablet", "tablets", "tab", "tabs",
        "capsule", "capsules", "cap", "caps",
        "pill", "pills",
        "drop", "drops",
        "puff", "puffs",
        "gummy", "gummies",
        "lozenge", "lozenges",
        "patch", "patches",
        "dose", "doses",
        "unit", "units"
    )

    private val strengthUnits = setOf(
        "mg", "mcg", "µg", "ug", "g", "iu", "ml", "meq"
    )

    fun isCountableUnit(unit: String): Boolean {
        return unit.trim().lowercase() in countableUnits
    }

    fun isStrengthUnit(unit: String): Boolean {
        return unit.trim().lowercase() in strengthUnits
    }

    /**
     * Returns true when the medication is dosed by strength (e.g., mg) while inventory is tracked
     * in discrete countable units (e.g., tablets, capsules, pills).
     */
    fun usesStrengthConversion(doseUnit: String, supplyUnitLabel: String): Boolean {
        return isStrengthUnit(doseUnit) && isCountableUnit(supplyUnitLabel)
    }

    /**
     * Dynamically calculates how many inventory/supply units to deduct for a given logged dose.
     *
     * Priority:
     * 1. Explicit [MedicationEntity.strengthPerUnit] (e.g., 10 mg per tablet):
     *    5 mg -> 0.5 tablets, 10 mg -> 1 tablet, 15 mg -> 1.5 tablets, 20 mg -> 2 tablets.
     * 2. Matching countable units (e.g., doseUnit="tablets", supplyUnitLabel="tablets"):
     *    1 tablet -> 1.0, 2 tablets -> 2.0, 0.5 tablets -> 0.5 (never stuck at 1).
     * 3. Proportional fallback against base doseAmount & supplyUnitsPerDose.
     */
    fun calculateSupplyDeduction(
        medication: MedicationEntity,
        actualDoseAmount: Double
    ): Double {
        val safeDose = actualDoseAmount.coerceAtLeast(0.0)
        if (safeDose == 0.0) return 0.0

        val strength = medication.strengthPerUnit
        if (strength != null && strength > 0.0) {
            return roundSupply(safeDose / strength)
        }

        if (isCountableUnit(medication.doseUnit) && isCountableUnit(medication.supplyUnitLabel)) {
            return roundSupply(safeDose)
        }

        val baseDose = medication.doseAmount
        val scale = if (baseDose > 0.0) safeDose / baseDose else 1.0
        return roundSupply(medication.supplyUnitsPerDose.coerceAtLeast(0.0) * scale)
    }

    /**
     * Calculates expected daily supply usage based on the base scheduled dose.
     */
    fun effectiveDailySupplyConsumption(
        medication: MedicationEntity,
        enabledScheduleCount: Int
    ): Double {
        val perBaseDose = calculateSupplyDeduction(medication, medication.doseAmount)
            .coerceAtLeast(0.05)
        return perBaseDose * enabledScheduleCount.coerceAtLeast(1)
    }

    /**
     * Calculates worst-case daily supply usage if the patient takes the maximum prescribed dose
     * at every scheduled slot.
     */
    fun maxDailySupplyConsumption(
        medication: MedicationEntity,
        enabledScheduleCount: Int
    ): Double {
        val maxDose = medication.maxDoseAmount?.takeIf { it > medication.doseAmount } ?: medication.doseAmount
        val perMaxDose = calculateSupplyDeduction(medication, maxDose)
            .coerceAtLeast(0.05)
        return perMaxDose * enabledScheduleCount.coerceAtLeast(1)
    }

    /**
     * Returns true when a medication supports multiple dose amounts (range or half-step dosing),
     * so tapping Take from a notification should open the in-app Quick Dose Picker for exact continuity.
     */
    fun requiresDosePickerOnNotification(medication: MedicationEntity): Boolean {
        val hasRange = medication.maxDoseAmount != null && medication.maxDoseAmount > medication.doseAmount
        return hasRange || medication.allowHalfSteps
    }

    private val refillForecastEngine = RefillForecastEngine()
    private val doubleDoseGuard = DoubleDoseGuard()

    /**
     * Delegates to [RefillForecastEngine] for typical vs. max-dose refill forecasting.
     */
    fun computeRefillForecast(
        medication: MedicationEntity,
        enabledScheduleCount: Int,
        medicationLogs: List<IntakeLogEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): RefillForecast {
        return refillForecastEngine.forecast(
            medication = medication,
            enabledScheduleCount = enabledScheduleCount,
            medicationLogs = medicationLogs,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }

    /**
     * Delegates to [DoubleDoseGuard] to evaluate whether another taken dose falls inside
     * the configured double-dose safety cooldown using UTC epoch deltas.
     */
    fun isWithinDoubleDoseWindow(
        lastTakenTimestampMillis: Long?,
        guardMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return doubleDoseGuard.evaluateTimestamp(
            lastTakenUtcMillis = lastTakenTimestampMillis,
            guardMinutes = guardMinutes,
            nowUtcMillis = nowMillis
        ).requiresWarning
    }

    /**
     * Generates clean ordered quick-tap dose choices for Today cards, Yesterday Catch-Up,
     * and Retroactive History logging.
     *
     * Examples:
     * - 1–2 tablets (no half steps) -> [1, 2]
     * - 1–2 tablets (half steps ON) -> [0.5, 1, 1.5, 2]
     * - 10–20 mg, strengthPerUnit=10, half steps ON -> [5, 10, 15, 20] with subtitles [½ tab, 1 tab, 1½ tabs, 2 tabs]
     * - 10 mg fixed, strengthPerUnit=10, half steps ON -> [5, 10] with subtitles [½ tab, 1 tab]
     */
    fun generateQuickDoseSteps(medication: MedicationEntity): List<QuickDoseOption> {
        val minDose = medication.doseAmount.coerceAtLeast(0.01)
        val maxDose = medication.maxDoseAmount?.takeIf { it > minDose } ?: minDose
        val strength = medication.strengthPerUnit?.takeIf { it > 0.0 }
        val hasRange = maxDose > minDose

        val rawAmounts = mutableListOf<Double>()

        if (medication.allowHalfSteps) {
            val step = when {
                strength != null -> strength / 2.0
                isCountableUnit(medication.doseUnit) -> 0.5
                else -> minDose / 2.0
            }.coerceAtLeast(0.01)

            val start = if (step < minDose) step else minDose
            var current = start
            var guard = 0
            while (current <= maxDose + 0.0001 && guard < 12) {
                rawAmounts.add(roundSupply(current))
                current += step
                guard++
            }
            if (rawAmounts.none { abs(it - minDose) < 0.001 }) rawAmounts.add(roundSupply(minDose))
            if (rawAmounts.none { abs(it - maxDose) < 0.001 }) rawAmounts.add(roundSupply(maxDose))
        } else if (hasRange) {
            val step = when {
                strength != null -> strength
                (maxDose - minDose) <= 4.0 && minDose % 1.0 == 0.0 && maxDose % 1.0 == 0.0 -> 1.0
                else -> maxDose - minDose
            }.coerceAtLeast(0.01)

            var current = minDose
            var guard = 0
            while (current <= maxDose + 0.0001 && guard < 8) {
                rawAmounts.add(roundSupply(current))
                current += step
                guard++
            }
            if (rawAmounts.none { abs(it - maxDose) < 0.001 }) rawAmounts.add(roundSupply(maxDose))
        } else {
            rawAmounts.add(roundSupply(minDose))
        }

        val sortedUnique = rawAmounts
            .distinctBy { round(it * 1000.0).toLong() }
            .sorted()

        val condensed = if (sortedUnique.size <= 4) {
            sortedUnique
        } else {
            // Keep first, minDose, an intermediate step, and maxDose so buttons stay clean and tappable
            val mid = sortedUnique[sortedUnique.size / 2]
            listOf(sortedUnique.first(), roundSupply(minDose), mid, sortedUnique.last())
                .distinctBy { round(it * 1000.0).toLong() }
                .sorted()
        }

        val showUnitInLabel = isStrengthUnit(medication.doseUnit) || !isCountableUnit(medication.doseUnit)
        val showSupplySub = strength != null

        return condensed.map { amt ->
            val supplyUnits = calculateSupplyDeduction(medication, amt)
            val amtText = formatFractionFriendly(amt)
            val primaryLabel = if (showUnitInLabel) {
                "$amtText ${medication.doseUnit}"
            } else {
                amtText
            }
            val subtitle = if (showSupplySub) {
                formatSupplyBadge(supplyUnits, medication.supplyUnitLabel)
            } else {
                null
            }
            QuickDoseOption(
                amount = amt,
                primaryLabel = primaryLabel,
                supplyUnits = supplyUnits,
                supplySubtitle = subtitle
            )
        }
    }

    fun formatFractionFriendly(value: Double): String {
        val rounded = roundSupply(value)
        val whole = rounded.toInt()
        val frac = rounded - whole
        return when {
            abs(frac - 0.5) < 0.01 -> if (whole == 0) "½" else "${whole}½"
            abs(frac - 0.25) < 0.01 -> if (whole == 0) "¼" else "${whole}¼"
            abs(frac - 0.75) < 0.01 -> if (whole == 0) "¾" else "${whole}¾"
            else -> DateTimeFormatters.formatAmount(rounded)
        }
    }

    fun formatSupplyBadge(units: Double, supplyUnitLabel: String): String {
        val shortUnit = shortSupplyUnit(units, supplyUnitLabel)
        return "${formatFractionFriendly(units)} $shortUnit"
    }

    fun shortSupplyUnit(units: Double, supplyUnitLabel: String): String {
        val singular = abs(units - 1.0) < 0.01 || units < 1.0
        val clean = supplyUnitLabel.trim().lowercase()
        return when {
            clean.startsWith("tab") -> if (singular) "tab" else "tabs"
            clean.startsWith("cap") -> if (singular) "cap" else "caps"
            clean.startsWith("pill") -> if (singular) "pill" else "pills"
            clean.startsWith("drop") -> if (singular) "drop" else "drops"
            clean.startsWith("puff") -> if (singular) "puff" else "puffs"
            else -> supplyUnitLabel.trim().ifBlank { if (singular) "unit" else "units" }
        }
    }

    fun roundSupply(value: Double): Double {
        return (round(value.coerceAtLeast(0.0) * 1000.0) / 1000.0)
    }
}

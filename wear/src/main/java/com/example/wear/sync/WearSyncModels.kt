package com.example.wear.sync

import com.squareup.moshi.JsonClass
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.round

object WearSyncPaths {
    const val DATA_WATCH_SNAPSHOT = "/sagedose/watch_snapshot"
    const val KEY_SNAPSHOT_JSON = "snapshot_json"
    const val KEY_UPDATED_AT_MILLIS = "updated_at_millis"

    const val CAPABILITY_PHONE_APP = "sagedose_phone_app"
    const val CAPABILITY_WATCH_APP = "sagedose_watch_app"

    const val MSG_REQUEST_SYNC = "/sagedose/request_sync"
    const val MSG_TAKE_DOSE = "/sagedose/take_dose"
    const val MSG_SKIP_DOSE = "/sagedose/skip_dose"
    const val MSG_DELAY_DOSE = "/sagedose/delay_dose"
    const val MSG_SAVE_CHECKIN = "/sagedose/save_checkin"
    const val MSG_OPEN_ON_PHONE = "/sagedose/open_on_phone"
}

@JsonClass(generateAdapter = true)
data class WearUpcomingDoseDto(
    val medicationId: Long,
    val scheduleId: Long,
    val medicationName: String,
    val scheduledHour: Int,
    val scheduledMinute: Int,
    val timeLabel: String,
    val defaultAmount: Double,
    val plannedAmount: Double,
    val stepSize: Double,
    val minAmount: Double,
    val maxAmount: Double,
    val doseUnit: String,
    val supplyUnitLabel: String,
    val isDueNow: Boolean,
    val isDelayed: Boolean,
    val isAsNeeded: Boolean,
    val quickSteps: List<Double>
)

@JsonClass(generateAdapter = true)
data class WearPreviousDoseDto(
    val logId: Long,
    val medicationId: Long,
    val scheduleId: Long?,
    val medicationName: String,
    val isTaken: Boolean,
    val doseAmount: Double,
    val doseUnit: String,
    val stepSize: Double,
    val minAmount: Double,
    val maxAmount: Double,
    val timeLabel: String,
    val feelTags: List<String>,
    val triggerTags: List<String>,
    val note: String,
    val availableResponseTags: List<String>,
    val availableTriggerTags: List<String>,
    val hasCheckIn: Boolean
)

@JsonClass(generateAdapter = true)
data class WearDoseSnapshotDto(
    val todayIso: String,
    val updatedAtMillis: Long,
    val hasMedications: Boolean,
    val todayTakenCount: Int,
    val todayScheduledCount: Int,
    val nextUpcoming: WearUpcomingDoseDto?,
    val tomorrowFirstDoseLabel: String?,
    val previousDosesToday: List<WearPreviousDoseDto>
)

@JsonClass(generateAdapter = true)
data class WearTakeDoseRequest(
    val medicationId: Long,
    val scheduleId: Long,
    val scheduledHour: Int,
    val scheduledMinute: Int,
    val doseAmount: Double
)

@JsonClass(generateAdapter = true)
data class WearSkipDoseRequest(
    val medicationId: Long,
    val scheduleId: Long,
    val scheduledHour: Int,
    val scheduledMinute: Int
)

@JsonClass(generateAdapter = true)
data class WearDelayDoseRequest(
    val medicationId: Long,
    val scheduleId: Long,
    val scheduledHour: Int,
    val scheduledMinute: Int,
    val delayMinutes: Int
)

@JsonClass(generateAdapter = true)
data class WearSaveCheckInRequest(
    val logId: Long,
    val responseTags: List<String>,
    val triggerTags: List<String>,
    val note: String,
    val modifiedDoseAmount: Double? = null
)

@JsonClass(generateAdapter = true)
data class WearOpenOnPhoneRequest(
    val type: String,
    val scheduleId: Long? = null,
    val logId: Long? = null
)

object WearDoseFormatting {

    private val numberFormat = DecimalFormat("#,##0.##")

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

    fun roundDose(value: Double): Double {
        return round(value.coerceAtLeast(0.0) * 1000.0) / 1000.0
    }

    fun formatCompactDose(amount: Double, unit: String): String {
        val rounded = roundDose(amount)
        val whole = rounded.toInt()
        val frac = rounded - whole
        val qty = when {
            abs(frac - 0.5) < 0.01 -> if (whole == 0) "½" else "${whole}½"
            abs(frac - 0.25) < 0.01 -> if (whole == 0) "¼" else "${whole}¼"
            abs(frac - 0.75) < 0.01 -> if (whole == 0) "¾" else "${whole}¾"
            else -> numberFormat.format(rounded)
        }
        val clean = unit.trim()
        val lower = clean.lowercase()
        val shortUnit = if (lower in countableUnits) {
            val singular = abs(rounded - 1.0) < 0.01 || rounded < 1.0
            when {
                lower.startsWith("tab") -> if (singular) "tab" else "tabs"
                lower.startsWith("cap") -> if (singular) "cap" else "caps"
                lower.startsWith("pill") -> if (singular) "pill" else "pills"
                lower.startsWith("drop") -> if (singular) "drop" else "drops"
                lower.startsWith("puff") -> if (singular) "puff" else "puffs"
                else -> clean
            }
        } else {
            clean
        }
        return if (shortUnit.isBlank()) qty else "$qty $shortUnit"
    }
}

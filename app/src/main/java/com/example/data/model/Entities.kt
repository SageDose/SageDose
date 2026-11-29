package com.example.data.model

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.util.DateTimeFormatters

enum class MedicationForm(val displayName: String, val defaultUnit: String) {
    TABLET("Tablet", "mg"),
    CAPSULE("Capsule", "mg"),
    LIQUID("Liquid", "mL"),
    DROPS("Drops", "drops"),
    INHALER("Inhaler", "puffs"),
    INJECTION("Injection", "units"),
    OTHER("Other", "mg")
}

enum class MedicationRole(val displayName: String, val badgeLabel: String) {
    STANDARD("Standard", ""),
    CONTROLLER("Controller / Daily", "Controller"),
    RESCUE("Rescue / Quick Relief", "Rescue")
}

enum class IntakeStatus(val label: String) {
    TAKEN("Taken"),
    SKIPPED("Skipped"),
    MISSED("Missed")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppColorPalette(val label: String, val subtitle: String) {
    BOTANICAL_SAGE("Botanical Sage", "Calm moss & terracotta"),
    COASTAL_MIST("Coastal Mist", "Ocean teal & warm coral"),
    LAVENDER_DUSK("Lavender Dusk", "Dusty lilac & soft peach"),
    TERRACOTTA_SUN("Terracotta Sun", "Sunlit clay & olive"),
    NORDIC_SLATE("Nordic Slate", "Crisp cobalt & ochre"),
    ROSE_QUARTZ("Rose Quartz", "Soft rose & eucalyptus"),
    CUSTOM("Custom", "Your own colors")
}

enum class HeadingStyle(val label: String) {
    EDITORIAL("Editorial"),
    MODERN("Modern")
}

@Entity(
    tableName = "condition_profiles",
    indices = [Index(value = ["stableKey"], unique = true)]
)
data class ConditionProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stableKey: String,
    val name: String,
    /** Comma-separated response / relief / side-effect check-in chips for this condition. */
    val responseTagsCsv: String,
    /** Optional comma-separated trigger / context chips (e.g., Pollen, Exercise, Cold Air). */
    val triggerTagsCsv: String = "",
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val form: MedicationForm = MedicationForm.TABLET,
    val doseAmount: Double,
    /** Optional upper bound for flexible range dosing (e.g., 1 to 2 tablets). */
    val maxDoseAmount: Double? = null,
    val doseUnit: String = "mg",
    /** Optional strength per single supply unit in doseUnit (e.g., 10.0 mg per 1 tablet). */
    val strengthPerUnit: Double? = null,
    /** When true, enables half-tablet / half-step dose logging (e.g., 5 mg increments on a 10 mg tablet). */
    val allowHalfSteps: Boolean = false,
    /** True for PRN / as-needed prescriptions (e.g., take 1-2 tablets as needed twice daily). */
    val isAsNeeded: Boolean = false,
    /** Units deducted from supply per 1x base doseAmount (e.g., 1 tablet or 5 mL). */
    val supplyUnitsPerDose: Double = 1.0,
    val supplyUnitLabel: String = "pills",
    /** Randomized jitter window in minutes around scheduled dose time (5 to 30). */
    val jitterMinutes: Int = 5,
    val remainingSupply: Double = 30.0,
    val lowSupplyThreshold: Double = 7.0,
    /** Recurring refill alert cadence in days (1 = daily, 2 = every 2 days, 7 = weekly). */
    val refillCadenceDays: Int = 1,
    val lastRefillAlertMillis: Long = 0L,
    val instructions: String = "",
    val isActive: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    /** Comma-separated ConditionProfileEntity.stableKey values attached to this medication. */
    val conditionKeysCsv: String = "",
    /** Role classification, e.g., Rescue vs Controller for asthma inhalers. */
    val medicationRole: MedicationRole = MedicationRole.STANDARD
)

@Entity(
    tableName = "medication_schedules",
    foreignKeys = [
        ForeignKey(
            entity = MedicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicationId")]
)
data class MedicationScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean = true,
    /** Exact randomized trigger epoch millis rolled for the next upcoming alert. */
    val nextRandomizedTriggerMillis: Long = 0L,
    /** Epoch millis when a user-delayed reminder is scheduled to re-fire (0 if not delayed). */
    val delayedUntilMillis: Long = 0L
)

@Entity(
    tableName = "intake_logs",
    foreignKeys = [
        ForeignKey(
            entity = MedicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicationId"), Index("scheduledDate")]
)
data class IntakeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val scheduleId: Long?,
    /** ISO-8601 local date string, e.g. "2026-11-28". */
    val scheduledDate: String,
    val scheduledHour: Int,
    val scheduledMinute: Int,
    /** UTC epoch milliseconds when the dose action was recorded. */
    val actualTimestampMillis: Long,
    /** Local UTC offset in seconds at the moment the dose was recorded (e.g., -28800 for UTC-8). */
    val localZoneOffsetSeconds: Int = DateTimeFormatters.localZoneOffsetSeconds(actualTimestampMillis),
    val status: IntakeStatus,
    val doseAmountSnapshot: Double,
    val doseUnitSnapshot: String,
    val supplyDeductedSnapshot: Double = 1.0,
    val note: String = "",
    /** Comma-separated 1-tap response / effect / tolerability check-in tags (e.g. "Breathing Clear,Chest Looser"). */
    val feelTagsCsv: String = "",
    /** Comma-separated trigger / context tags (e.g. "Pollen / Allergens,Exercise"). */
    val triggerTagsCsv: String = ""
)

object DoseCheckInTags {
    val presets: List<String> = listOf(
        "Steady Focus",
        "Smooth",
        "Calm",
        "Wore Off Early",
        "Mild Jitters",
        "Low Appetite",
        "Rebound / Crash",
        "Headache"
    )

    fun parse(csv: String): List<String> {
        if (csv.isBlank()) return emptyList()
        return csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun encode(tags: Collection<String>): String {
        return tags
            .map { it.trim().replace(",", " ") }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")
    }
}

@Entity(
    tableName = "dosage_adjustments",
    foreignKeys = [
        ForeignKey(
            entity = MedicationEntity::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicationId")]
)
data class DosageAdjustmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val previousDoseAmount: Double,
    val previousMaxDoseAmount: Double? = null,
    val previousDoseUnit: String,
    val newDoseAmount: Double,
    val newMaxDoseAmount: Double? = null,
    val newDoseUnit: String,
    val adjustedAtMillis: Long = System.currentTimeMillis(),
    val reason: String = ""
)

data class MedicationWithSchedules(
    @Embedded val medication: MedicationEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "medicationId"
    )
    val schedules: List<MedicationScheduleEntity>
)

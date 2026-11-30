package com.example.export

import com.example.data.local.UserPreferences
import com.example.data.model.AppColorPalette
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.HeadingStyle
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationForm
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.ThemeMode
import com.example.data.repository.FullDataSnapshot
import com.example.util.DateTimeFormatters
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter

@JsonClass(generateAdapter = true)
data class BackupConditionProfileDto(
    val id: Long = 0L,
    val stableKey: String,
    val name: String,
    val responseTagsCsv: String = "",
    val triggerTagsCsv: String = "",
    val isBuiltIn: Boolean = false,
    val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class BackupMedicationDto(
    val id: Long,
    val name: String,
    val form: String,
    val doseAmount: Double,
    val maxDoseAmount: Double? = null,
    val doseUnit: String,
    val strengthPerUnit: Double? = null,
    val allowHalfSteps: Boolean = false,
    val isAsNeeded: Boolean = false,
    val supplyUnitsPerDose: Double = 1.0,
    val supplyUnitLabel: String = "pills",
    val jitterMinutes: Int = 5,
    val remainingSupply: Double = 30.0,
    val lowSupplyThreshold: Double = 7.0,
    val refillCadenceDays: Int = 1,
    val lastRefillAlertMillis: Long = 0L,
    val instructions: String = "",
    val isActive: Boolean = true,
    val createdAtMillis: Long = 0L,
    val conditionKeysCsv: String = "",
    val medicationRole: String = MedicationRole.STANDARD.name
)

@JsonClass(generateAdapter = true)
data class BackupScheduleDto(
    val id: Long,
    val medicationId: Long,
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean = true
)

@JsonClass(generateAdapter = true)
data class BackupIntakeLogDto(
    val id: Long,
    val medicationId: Long,
    val scheduleId: Long?,
    val scheduledDate: String,
    val scheduledHour: Int,
    val scheduledMinute: Int,
    val actualTimestampMillis: Long,
    val localZoneOffsetSeconds: Int? = null,
    val status: String,
    val doseAmountSnapshot: Double,
    val doseUnitSnapshot: String,
    val supplyDeductedSnapshot: Double = 1.0,
    val note: String = "",
    val feelTagsCsv: String = "",
    val triggerTagsCsv: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupDosageAdjustmentDto(
    val id: Long,
    val medicationId: Long,
    val previousDoseAmount: Double,
    val previousMaxDoseAmount: Double? = null,
    val previousDoseUnit: String,
    val newDoseAmount: Double,
    val newMaxDoseAmount: Double? = null,
    val newDoseUnit: String,
    val adjustedAtMillis: Long,
    val reason: String = ""
)

@JsonClass(generateAdapter = true)
data class BackupPreferencesDto(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val colorPalette: String = AppColorPalette.BOTANICAL_SAGE.name,
    val useDynamicColor: Boolean = false,
    val amoledDark: Boolean = false,
    val headingStyle: String = HeadingStyle.EDITORIAL.name,
    val customPrimaryArgb: Int = UserPreferences.DEFAULT_CUSTOM_PRIMARY_ARGB,
    val customSecondaryArgb: Int = UserPreferences.DEFAULT_CUSTOM_SECONDARY_ARGB,
    val customTertiaryArgb: Int = UserPreferences.DEFAULT_CUSTOM_TERTIARY_ARGB,
    val soundUri: String = "",
    val soundTitle: String = "System Default",
    val refillAlertHour: Int = 9,
    val refillAlertMinute: Int = 0,
    val showExactRandomizedTime: Boolean = false,
    val stickyRemindersEnabled: Boolean = true,
    val repeatNudgeMinutes: Int = 15,
    val doubleDoseGuardMinutes: Int = 180
)

@JsonClass(generateAdapter = true)
data class SageDoseBackupPayload(
    val schemaVersion: Int = BackupManager.CURRENT_SCHEMA_VERSION,
    val appName: String = "SageDose",
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val medications: List<BackupMedicationDto> = emptyList(),
    val schedules: List<BackupScheduleDto> = emptyList(),
    val intakeLogs: List<BackupIntakeLogDto> = emptyList(),
    val dosageAdjustments: List<BackupDosageAdjustmentDto> = emptyList(),
    val conditionProfiles: List<BackupConditionProfileDto> = emptyList(),
    val preferences: BackupPreferencesDto? = null
)

data class ParsedBackupPreview(
    val exportedAtMillis: Long,
    val medicationCount: Int,
    val scheduleCount: Int,
    val intakeLogCount: Int,
    val dosageAdjustmentCount: Int,
    val conditionProfileCount: Int = 0,
    val snapshot: FullDataSnapshot,
    val restoredPreferences: UserPreferences? = null
)

object BackupManager {

    const val CURRENT_SCHEMA_VERSION: Int = 4

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(SageDoseBackupPayload::class.java).indent("  ")

    fun writeBackup(
        outputStream: OutputStream,
        snapshot: FullDataSnapshot,
        preferences: UserPreferences? = null
    ) {
        val payload = SageDoseBackupPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            medications = snapshot.medications.map {
                BackupMedicationDto(
                    id = it.id,
                    name = it.name,
                    form = it.form.name,
                    doseAmount = it.doseAmount,
                    maxDoseAmount = it.maxDoseAmount,
                    doseUnit = it.doseUnit,
                    strengthPerUnit = it.strengthPerUnit,
                    allowHalfSteps = it.allowHalfSteps,
                    isAsNeeded = it.isAsNeeded,
                    supplyUnitsPerDose = it.supplyUnitsPerDose,
                    supplyUnitLabel = it.supplyUnitLabel,
                    jitterMinutes = it.jitterMinutes,
                    remainingSupply = it.remainingSupply,
                    lowSupplyThreshold = it.lowSupplyThreshold,
                    refillCadenceDays = it.refillCadenceDays,
                    lastRefillAlertMillis = it.lastRefillAlertMillis,
                    instructions = it.instructions,
                    isActive = it.isActive,
                    createdAtMillis = it.createdAtMillis,
                    conditionKeysCsv = it.conditionKeysCsv,
                    medicationRole = it.medicationRole.name
                )
            },
            schedules = snapshot.schedules.map {
                BackupScheduleDto(
                    id = it.id,
                    medicationId = it.medicationId,
                    hour = it.hour,
                    minute = it.minute,
                    isEnabled = it.isEnabled
                )
            },
            intakeLogs = snapshot.intakeLogs.map {
                BackupIntakeLogDto(
                    id = it.id,
                    medicationId = it.medicationId,
                    scheduleId = it.scheduleId,
                    scheduledDate = it.scheduledDate,
                    scheduledHour = it.scheduledHour,
                    scheduledMinute = it.scheduledMinute,
                    actualTimestampMillis = it.actualTimestampMillis,
                    localZoneOffsetSeconds = it.localZoneOffsetSeconds,
                    status = it.status.name,
                    doseAmountSnapshot = it.doseAmountSnapshot,
                    doseUnitSnapshot = it.doseUnitSnapshot,
                    supplyDeductedSnapshot = it.supplyDeductedSnapshot,
                    note = it.note,
                    feelTagsCsv = it.feelTagsCsv,
                    triggerTagsCsv = it.triggerTagsCsv
                )
            },
            dosageAdjustments = snapshot.dosageAdjustments.map {
                BackupDosageAdjustmentDto(
                    id = it.id,
                    medicationId = it.medicationId,
                    previousDoseAmount = it.previousDoseAmount,
                    previousMaxDoseAmount = it.previousMaxDoseAmount,
                    previousDoseUnit = it.previousDoseUnit,
                    newDoseAmount = it.newDoseAmount,
                    newMaxDoseAmount = it.newMaxDoseAmount,
                    newDoseUnit = it.newDoseUnit,
                    adjustedAtMillis = it.adjustedAtMillis,
                    reason = it.reason
                )
            },
            conditionProfiles = snapshot.conditionProfiles.map {
                BackupConditionProfileDto(
                    id = it.id,
                    stableKey = it.stableKey,
                    name = it.name,
                    responseTagsCsv = it.responseTagsCsv,
                    triggerTagsCsv = it.triggerTagsCsv,
                    isBuiltIn = it.isBuiltIn,
                    sortOrder = it.sortOrder
                )
            },
            preferences = preferences?.let { prefs ->
                BackupPreferencesDto(
                    themeMode = prefs.themeMode.name,
                    colorPalette = prefs.colorPalette.name,
                    useDynamicColor = prefs.useDynamicColor,
                    amoledDark = prefs.amoledDark,
                    headingStyle = prefs.headingStyle.name,
                    customPrimaryArgb = prefs.customPrimaryArgb,
                    customSecondaryArgb = prefs.customSecondaryArgb,
                    customTertiaryArgb = prefs.customTertiaryArgb,
                    soundUri = prefs.soundUri,
                    soundTitle = prefs.soundTitle,
                    refillAlertHour = prefs.refillAlertHour,
                    refillAlertMinute = prefs.refillAlertMinute,
                    showExactRandomizedTime = prefs.showExactRandomizedTime,
                    stickyRemindersEnabled = prefs.stickyRemindersEnabled,
                    repeatNudgeMinutes = prefs.repeatNudgeMinutes,
                    doubleDoseGuardMinutes = prefs.doubleDoseGuardMinutes
                )
            }
        )
        OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
            writer.write(adapter.toJson(payload))
        }
    }

    fun parseBackup(inputStream: InputStream): Result<ParsedBackupPreview> {
        return runCatching {
            val json = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val payload = adapter.fromJson(json)
                ?: error("Backup file could not be read.")
            if (payload.schemaVersion < 1) {
                error("Backup file has an invalid schema version.")
            }
            if (payload.schemaVersion > CURRENT_SCHEMA_VERSION) {
                error("This backup was created by a newer version of SageDose.")
            }
            val validMedIds = payload.medications.map { it.id }.toSet()
            val medications = payload.medications.map {
                MedicationEntity(
                    id = it.id,
                    name = it.name.trim().ifBlank { "Medication" },
                    form = runCatching { MedicationForm.valueOf(it.form) }.getOrDefault(MedicationForm.TABLET),
                    doseAmount = it.doseAmount.coerceAtLeast(0.01),
                    maxDoseAmount = it.maxDoseAmount?.takeIf { max -> max > it.doseAmount },
                    doseUnit = it.doseUnit.ifBlank { "mg" },
                    strengthPerUnit = it.strengthPerUnit?.takeIf { s -> s > 0.0 },
                    allowHalfSteps = it.allowHalfSteps,
                    isAsNeeded = it.isAsNeeded,
                    supplyUnitsPerDose = it.supplyUnitsPerDose.coerceAtLeast(0.1),
                    supplyUnitLabel = it.supplyUnitLabel.ifBlank { "pills" },
                    jitterMinutes = it.jitterMinutes.coerceIn(5, 30),
                    remainingSupply = it.remainingSupply.coerceAtLeast(0.0),
                    lowSupplyThreshold = it.lowSupplyThreshold.coerceAtLeast(0.0),
                    refillCadenceDays = it.refillCadenceDays.coerceAtLeast(1),
                    lastRefillAlertMillis = it.lastRefillAlertMillis,
                    instructions = it.instructions,
                    isActive = it.isActive,
                    createdAtMillis = it.createdAtMillis.takeIf { ts -> ts > 0 } ?: System.currentTimeMillis(),
                    conditionKeysCsv = it.conditionKeysCsv,
                    medicationRole = runCatching { MedicationRole.valueOf(it.medicationRole) }
                        .getOrDefault(MedicationRole.STANDARD)
                )
            }
            val schedules = payload.schedules
                .filter { it.medicationId in validMedIds }
                .map {
                    MedicationScheduleEntity(
                        id = it.id,
                        medicationId = it.medicationId,
                        hour = it.hour.coerceIn(0, 23),
                        minute = it.minute.coerceIn(0, 59),
                        isEnabled = it.isEnabled,
                        nextRandomizedTriggerMillis = 0L
                    )
                }
            val logs = payload.intakeLogs
                .filter { it.medicationId in validMedIds }
                .map {
                    IntakeLogEntity(
                        id = it.id,
                        medicationId = it.medicationId,
                        scheduleId = it.scheduleId,
                        scheduledDate = it.scheduledDate,
                        scheduledHour = it.scheduledHour.coerceIn(0, 23),
                        scheduledMinute = it.scheduledMinute.coerceIn(0, 59),
                        actualTimestampMillis = it.actualTimestampMillis,
                        localZoneOffsetSeconds = it.localZoneOffsetSeconds
                            ?: DateTimeFormatters.localZoneOffsetSeconds(it.actualTimestampMillis),
                        status = runCatching { IntakeStatus.valueOf(it.status) }.getOrDefault(IntakeStatus.TAKEN),
                        doseAmountSnapshot = it.doseAmountSnapshot,
                        doseUnitSnapshot = it.doseUnitSnapshot,
                        supplyDeductedSnapshot = it.supplyDeductedSnapshot,
                        note = it.note,
                        feelTagsCsv = it.feelTagsCsv,
                        triggerTagsCsv = it.triggerTagsCsv
                    )
                }
            val adjustments = payload.dosageAdjustments
                .filter { it.medicationId in validMedIds }
                .map {
                    DosageAdjustmentEntity(
                        id = it.id,
                        medicationId = it.medicationId,
                        previousDoseAmount = it.previousDoseAmount,
                        previousMaxDoseAmount = it.previousMaxDoseAmount,
                        previousDoseUnit = it.previousDoseUnit,
                        newDoseAmount = it.newDoseAmount,
                        newMaxDoseAmount = it.newMaxDoseAmount,
                        newDoseUnit = it.newDoseUnit,
                        adjustedAtMillis = it.adjustedAtMillis,
                        reason = it.reason
                    )
                }
            val conditions = payload.conditionProfiles
                .filter { it.stableKey.isNotBlank() && it.name.isNotBlank() }
                .distinctBy { it.stableKey }
                .mapIndexed { idx, dto ->
                    ConditionProfileEntity(
                        id = dto.id,
                        stableKey = dto.stableKey.trim().lowercase(),
                        name = dto.name.trim(),
                        responseTagsCsv = dto.responseTagsCsv,
                        triggerTagsCsv = dto.triggerTagsCsv,
                        isBuiltIn = dto.isBuiltIn,
                        sortOrder = if (dto.sortOrder >= 0) dto.sortOrder else idx
                    )
                }

            val restoredPreferences = payload.preferences?.let { dto ->
                UserPreferences(
                    themeMode = runCatching { ThemeMode.valueOf(dto.themeMode) }
                        .getOrDefault(ThemeMode.SYSTEM),
                    colorPalette = runCatching { AppColorPalette.valueOf(dto.colorPalette) }
                        .getOrDefault(AppColorPalette.BOTANICAL_SAGE),
                    useDynamicColor = dto.useDynamicColor,
                    amoledDark = dto.amoledDark,
                    headingStyle = runCatching { HeadingStyle.valueOf(dto.headingStyle) }
                        .getOrDefault(HeadingStyle.EDITORIAL),
                    customPrimaryArgb = dto.customPrimaryArgb or 0xFF000000.toInt(),
                    customSecondaryArgb = dto.customSecondaryArgb or 0xFF000000.toInt(),
                    customTertiaryArgb = dto.customTertiaryArgb or 0xFF000000.toInt(),
                    soundUri = dto.soundUri,
                    soundTitle = dto.soundTitle.ifBlank {
                        if (dto.soundUri == UserPreferences.SOUND_SILENT) "Silent (Vibrate Only)" else "System Default"
                    },
                    activeChannelId = UserPreferences.DEFAULT_REMINDER_CHANNEL_ID,
                    refillAlertHour = dto.refillAlertHour.coerceIn(0, 23),
                    refillAlertMinute = dto.refillAlertMinute.coerceIn(0, 59),
                    showExactRandomizedTime = dto.showExactRandomizedTime,
                    stickyRemindersEnabled = dto.stickyRemindersEnabled,
                    repeatNudgeMinutes = dto.repeatNudgeMinutes.coerceIn(0, 120),
                    doubleDoseGuardMinutes = dto.doubleDoseGuardMinutes.coerceIn(0, 720)
                )
            }

            ParsedBackupPreview(
                exportedAtMillis = payload.exportedAtMillis,
                medicationCount = medications.size,
                scheduleCount = schedules.size,
                intakeLogCount = logs.size,
                dosageAdjustmentCount = adjustments.size,
                conditionProfileCount = conditions.size,
                snapshot = FullDataSnapshot(
                    medications = medications,
                    schedules = schedules,
                    intakeLogs = logs,
                    dosageAdjustments = adjustments,
                    conditionProfiles = conditions
                ),
                restoredPreferences = restoredPreferences
            )
        }
    }
}

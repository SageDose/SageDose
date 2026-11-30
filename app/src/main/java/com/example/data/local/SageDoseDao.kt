package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.IntakeLogEntity
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import kotlinx.coroutines.flow.Flow

@Dao
interface SageDoseDao {

    @Query("SELECT * FROM condition_profiles ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeConditionProfiles(): Flow<List<ConditionProfileEntity>>

    @Query("SELECT * FROM condition_profiles ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllConditionProfilesOnce(): List<ConditionProfileEntity>

    @Query("SELECT * FROM condition_profiles WHERE stableKey = :stableKey LIMIT 1")
    suspend fun getConditionProfileByKey(stableKey: String): ConditionProfileEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConditionProfilesIgnore(profiles: List<ConditionProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConditionProfile(profile: ConditionProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllConditionProfiles(profiles: List<ConditionProfileEntity>)

    @Update
    suspend fun updateConditionProfile(profile: ConditionProfileEntity)

    @Query("DELETE FROM condition_profiles WHERE stableKey = :stableKey")
    suspend fun deleteConditionProfileByKey(stableKey: String)

    @Query("DELETE FROM condition_profiles")
    suspend fun clearConditionProfiles()

    @Transaction
    @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveMedicationsWithSchedules(): Flow<List<MedicationWithSchedules>>

    @Transaction
    @Query("SELECT * FROM medications ORDER BY name COLLATE NOCASE ASC")
    fun observeAllMedicationsWithSchedules(): Flow<List<MedicationWithSchedules>>

    @Transaction
    @Query("SELECT * FROM medications WHERE isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun getActiveMedicationsWithSchedulesOnce(): List<MedicationWithSchedules>

    @Query("SELECT * FROM medications ORDER BY id ASC")
    suspend fun getAllMedicationsOnce(): List<MedicationEntity>

    @Query("SELECT * FROM medications WHERE id = :id LIMIT 1")
    suspend fun getMedicationById(id: Long): MedicationEntity?

    @Query("SELECT * FROM medication_schedules ORDER BY id ASC")
    suspend fun getAllSchedulesOnce(): List<MedicationScheduleEntity>

    @Query("SELECT * FROM medication_schedules WHERE id = :scheduleId LIMIT 1")
    suspend fun getScheduleById(scheduleId: Long): MedicationScheduleEntity?

    @Query("SELECT * FROM medication_schedules WHERE medicationId = :medicationId ORDER BY hour ASC, minute ASC")
    suspend fun getSchedulesForMedication(medicationId: Long): List<MedicationScheduleEntity>

    @Query("SELECT * FROM intake_logs ORDER BY scheduledDate DESC, actualTimestampMillis DESC")
    fun observeAllIntakeLogs(): Flow<List<IntakeLogEntity>>

    @Query("SELECT * FROM intake_logs ORDER BY scheduledDate DESC, actualTimestampMillis DESC")
    suspend fun getAllIntakeLogsOnce(): List<IntakeLogEntity>

    @Query("SELECT * FROM intake_logs WHERE scheduledDate >= :startDate ORDER BY scheduledDate DESC, actualTimestampMillis DESC")
    fun observeIntakeLogsSince(startDate: String): Flow<List<IntakeLogEntity>>

    @Query("SELECT * FROM intake_logs WHERE scheduledDate >= :startDate ORDER BY scheduledDate DESC, actualTimestampMillis DESC")
    suspend fun getIntakeLogsSinceOnce(startDate: String): List<IntakeLogEntity>

    @Query("SELECT * FROM intake_logs WHERE medicationId = :medicationId AND scheduleId = :scheduleId AND scheduledDate = :scheduledDate LIMIT 1")
    suspend fun getIntakeLogForSlot(medicationId: Long, scheduleId: Long, scheduledDate: String): IntakeLogEntity?

    @Query("SELECT * FROM intake_logs WHERE medicationId = :medicationId AND scheduledDate = :scheduledDate")
    suspend fun getIntakeLogsForMedicationOnDate(medicationId: Long, scheduledDate: String): List<IntakeLogEntity>

    @Query("SELECT * FROM dosage_adjustments ORDER BY adjustedAtMillis DESC")
    fun observeAllDosageAdjustments(): Flow<List<DosageAdjustmentEntity>>

    @Query("SELECT * FROM dosage_adjustments ORDER BY adjustedAtMillis DESC")
    suspend fun getAllDosageAdjustmentsOnce(): List<DosageAdjustmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedication(medication: MedicationEntity): Long

    @Update
    suspend fun updateMedication(medication: MedicationEntity)

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun deleteMedicationById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: MedicationScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedules(schedules: List<MedicationScheduleEntity>): List<Long>

    @Query("DELETE FROM medication_schedules WHERE medicationId = :medicationId")
    suspend fun deleteSchedulesForMedication(medicationId: Long)

    @Query("DELETE FROM medication_schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: Long)

    @Query("UPDATE medication_schedules SET nextRandomizedTriggerMillis = :triggerMillis WHERE id = :scheduleId")
    suspend fun updateNextTriggerMillis(scheduleId: Long, triggerMillis: Long)

    @Query("UPDATE medication_schedules SET delayedUntilMillis = :delayedUntilMillis WHERE id = :scheduleId")
    suspend fun updateDelayedUntilMillis(scheduleId: Long, delayedUntilMillis: Long)

    @Query("SELECT * FROM intake_logs WHERE medicationId = :medicationId AND scheduledDate >= :startDate ORDER BY scheduledDate DESC, actualTimestampMillis DESC")
    suspend fun getLogsForMedicationSince(medicationId: Long, startDate: String): List<IntakeLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIntakeLog(log: IntakeLogEntity): Long

    @Query("SELECT * FROM intake_logs WHERE id = :logId LIMIT 1")
    suspend fun getIntakeLogById(logId: Long): IntakeLogEntity?

    @Query("UPDATE intake_logs SET feelTagsCsv = :feelTagsCsv, triggerTagsCsv = :triggerTagsCsv, note = :note WHERE id = :logId")
    suspend fun updateIntakeLogCheckIn(logId: Long, feelTagsCsv: String, triggerTagsCsv: String, note: String)

    @Query("UPDATE intake_logs SET doseAmountSnapshot = :doseAmount, supplyDeductedSnapshot = :supplyDeducted, feelTagsCsv = :feelTagsCsv, triggerTagsCsv = :triggerTagsCsv, note = :note WHERE id = :logId")
    suspend fun updateIntakeLogDoseAndCheckIn(
        logId: Long,
        doseAmount: Double,
        supplyDeducted: Double,
        feelTagsCsv: String,
        triggerTagsCsv: String,
        note: String
    )

    @Query("UPDATE intake_logs SET scheduleId = :newScheduleId WHERE id = :logId")
    suspend fun updateIntakeLogScheduleId(logId: Long, newScheduleId: Long)

    @Query("DELETE FROM intake_logs WHERE id = :logId")
    suspend fun deleteIntakeLogById(logId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDosageAdjustment(adjustment: DosageAdjustmentEntity): Long

    @Query("UPDATE medications SET remainingSupply = :newSupply WHERE id = :medicationId")
    suspend fun updateRemainingSupply(medicationId: Long, newSupply: Double)

    @Query("UPDATE medications SET lastRefillAlertMillis = :timestampMillis WHERE id = :medicationId")
    suspend fun updateLastRefillAlertMillis(medicationId: Long, timestampMillis: Long)

    @Query("DELETE FROM dosage_adjustments")
    suspend fun clearDosageAdjustments()

    @Query("DELETE FROM intake_logs")
    suspend fun clearIntakeLogs()

    @Query("DELETE FROM medication_schedules")
    suspend fun clearSchedules()

    @Query("DELETE FROM medications")
    suspend fun clearMedications()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllMedications(medications: List<MedicationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllIntakeLogs(logs: List<IntakeLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDosageAdjustments(adjustments: List<DosageAdjustmentEntity>)

    @Transaction
    suspend fun replaceAllData(
        medications: List<MedicationEntity>,
        schedules: List<MedicationScheduleEntity>,
        intakeLogs: List<IntakeLogEntity>,
        dosageAdjustments: List<DosageAdjustmentEntity>,
        conditionProfiles: List<ConditionProfileEntity>
    ) {
        clearDosageAdjustments()
        clearIntakeLogs()
        clearSchedules()
        clearMedications()
        if (conditionProfiles.isNotEmpty()) {
            clearConditionProfiles()
            insertAllConditionProfiles(conditionProfiles)
        }
        insertAllMedications(medications)
        insertSchedules(schedules)
        insertAllIntakeLogs(intakeLogs)
        insertAllDosageAdjustments(dosageAdjustments)
    }
}

package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationForm
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationScheduleEntity
import com.example.util.DateTimeFormatters

class SageDoseConverters {
    @TypeConverter
    fun fromMedicationForm(value: MedicationForm): String = value.name

    @TypeConverter
    fun toMedicationForm(value: String): MedicationForm =
        runCatching { MedicationForm.valueOf(value) }.getOrDefault(MedicationForm.TABLET)

    @TypeConverter
    fun fromMedicationRole(value: MedicationRole): String = value.name

    @TypeConverter
    fun toMedicationRole(value: String): MedicationRole =
        runCatching { MedicationRole.valueOf(value) }.getOrDefault(MedicationRole.STANDARD)

    @TypeConverter
    fun fromIntakeStatus(value: IntakeStatus): String = value.name

    @TypeConverter
    fun toIntakeStatus(value: String): IntakeStatus =
        runCatching { IntakeStatus.valueOf(value) }.getOrDefault(IntakeStatus.TAKEN)
}

@Database(
    entities = [
        MedicationEntity::class,
        MedicationScheduleEntity::class,
        IntakeLogEntity::class,
        DosageAdjustmentEntity::class,
        ConditionProfileEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(SageDoseConverters::class)
abstract class SageDoseDatabase : RoomDatabase() {
    abstract fun sageDoseDao(): SageDoseDao

    companion object {
        @Volatile
        private var INSTANCE: SageDoseDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medications ADD COLUMN maxDoseAmount REAL")
                db.execSQL("ALTER TABLE medications ADD COLUMN isAsNeeded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE dosage_adjustments ADD COLUMN previousMaxDoseAmount REAL")
                db.execSQL("ALTER TABLE dosage_adjustments ADD COLUMN newMaxDoseAmount REAL")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medications ADD COLUMN strengthPerUnit REAL")
                db.execSQL("ALTER TABLE medications ADD COLUMN allowHalfSteps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE medication_schedules ADD COLUMN delayedUntilMillis INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE intake_logs ADD COLUMN feelTagsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medications ADD COLUMN conditionKeysCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medications ADD COLUMN medicationRole TEXT NOT NULL DEFAULT 'STANDARD'")
                db.execSQL("ALTER TABLE intake_logs ADD COLUMN triggerTagsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS condition_profiles (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        stableKey TEXT NOT NULL,
                        name TEXT NOT NULL,
                        responseTagsCsv TEXT NOT NULL,
                        triggerTagsCsv TEXT NOT NULL,
                        isBuiltIn INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_condition_profiles_stableKey ON condition_profiles(stableKey)"
                )
            }
        }

        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                val defaultOffsetSec = DateTimeFormatters.localZoneOffsetSeconds()
                db.execSQL(
                    "ALTER TABLE intake_logs ADD COLUMN localZoneOffsetSeconds INTEGER NOT NULL DEFAULT $defaultOffsetSec"
                )
            }
        }

        fun getInstance(context: Context): SageDoseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SageDoseDatabase::class.java,
                    "sagedose.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

package com.example

import android.app.Application
import com.example.data.local.PreferencesRepository
import com.example.data.local.SageDoseDatabase
import com.example.data.repository.MedicationRepository
import com.example.export.ReportExporter
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.wear.PhoneWearSyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SageDoseApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: SageDoseDatabase
        private set

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var reminderScheduler: ReminderScheduler
        private set

    lateinit var medicationRepository: MedicationRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = SageDoseDatabase.getInstance(this)
        preferencesRepository = PreferencesRepository(this)
        reminderScheduler = ReminderScheduler(this, database.sageDoseDao(), preferencesRepository)
        medicationRepository = MedicationRepository(
            context = this,
            dao = database.sageDoseDao(),
            preferencesRepository = preferencesRepository,
            scheduler = reminderScheduler
        )

        appScope.launch {
            ReportExporter.pruneStaleCachedReports(this@SageDoseApp)
            val prefs = preferencesRepository.getSnapshot()
            NotificationHelper.ensureChannels(this@SageDoseApp, prefs)
            PhoneWearSyncManager.pushSnapshotNow(this@SageDoseApp)
        }
    }
}

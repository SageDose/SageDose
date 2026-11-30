package com.example.wear

import android.content.Intent
import com.example.MainActivity
import com.example.SageDoseApp
import com.example.data.model.IntakeStatus
import com.example.notifications.NotificationHelper
import com.example.util.DateTimeFormatters
import com.example.widget.WidgetOverrideStore
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Receives live dose actions, inline dose modifications, delays, and check-ins from the
 * Wear OS companion app and mirrors them into Room, reminders, home widget, and watch state.
 */
class PhoneWearListenerService : WearableListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        val app = applicationContext as? SageDoseApp ?: return
        val payloadJson = messageEvent.data.toString(Charsets.UTF_8)

        serviceScope.launch {
            when (messageEvent.path) {
                WearSyncPaths.MSG_REQUEST_SYNC -> {
                    PhoneWearSyncManager.pushSnapshotNow(app)
                }

                WearSyncPaths.MSG_TAKE_DOSE -> {
                    val req = runCatching {
                        PhoneWearSyncManager.moshi.adapter(WearTakeDoseRequest::class.java)
                            .fromJson(payloadJson)
                    }.getOrNull() ?: return@launch

                    if (req.medicationId > 0L && req.scheduleId > 0L) {
                        app.medicationRepository.logDose(
                            medicationId = req.medicationId,
                            scheduleId = req.scheduleId,
                            scheduledDate = DateTimeFormatters.todayIsoDate(),
                            scheduledHour = req.scheduledHour,
                            scheduledMinute = req.scheduledMinute,
                            status = IntakeStatus.TAKEN,
                            actualDoseAmount = req.doseAmount.takeIf { it > 0.0 },
                            note = ""
                        )
                        WidgetOverrideStore.clearPendingAmount(app, req.scheduleId)
                        PhoneWearSyncManager.pushSnapshotNow(app)
                    }
                }

                WearSyncPaths.MSG_SKIP_DOSE -> {
                    val req = runCatching {
                        PhoneWearSyncManager.moshi.adapter(WearSkipDoseRequest::class.java)
                            .fromJson(payloadJson)
                    }.getOrNull() ?: return@launch

                    if (req.medicationId > 0L && req.scheduleId > 0L) {
                        app.medicationRepository.logDose(
                            medicationId = req.medicationId,
                            scheduleId = req.scheduleId,
                            scheduledDate = DateTimeFormatters.todayIsoDate(),
                            scheduledHour = req.scheduledHour,
                            scheduledMinute = req.scheduledMinute,
                            status = IntakeStatus.SKIPPED,
                            note = ""
                        )
                        WidgetOverrideStore.clearPendingAmount(app, req.scheduleId)
                        PhoneWearSyncManager.pushSnapshotNow(app)
                    }
                }

                WearSyncPaths.MSG_DELAY_DOSE -> {
                    val req = runCatching {
                        PhoneWearSyncManager.moshi.adapter(WearDelayDoseRequest::class.java)
                            .fromJson(payloadJson)
                    }.getOrNull() ?: return@launch

                    if (req.medicationId > 0L && req.scheduleId > 0L && req.delayMinutes > 0) {
                        app.medicationRepository.delayDose(
                            medicationId = req.medicationId,
                            scheduleId = req.scheduleId,
                            scheduledHour = req.scheduledHour,
                            scheduledMinute = req.scheduledMinute,
                            delayMinutes = req.delayMinutes
                        )
                        PhoneWearSyncManager.pushSnapshotNow(app)
                    }
                }

                WearSyncPaths.MSG_SAVE_CHECKIN -> {
                    val req = runCatching {
                        PhoneWearSyncManager.moshi.adapter(WearSaveCheckInRequest::class.java)
                            .fromJson(payloadJson)
                    }.getOrNull() ?: return@launch

                    if (req.logId > 0L) {
                        app.medicationRepository.updateLogCheckIn(
                            logId = req.logId,
                            tags = req.responseTags,
                            triggerTags = req.triggerTags,
                            note = req.note,
                            newDoseAmount = req.modifiedDoseAmount
                        )
                        PhoneWearSyncManager.pushSnapshotNow(app)
                    }
                }

                WearSyncPaths.MSG_OPEN_ON_PHONE -> {
                    val req = runCatching {
                        PhoneWearSyncManager.moshi.adapter(WearOpenOnPhoneRequest::class.java)
                            .fromJson(payloadJson)
                    }.getOrNull()

                    val launchIntent = Intent(app, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        when (req?.type) {
                            "quick_modify" -> req.scheduleId?.let {
                                putExtra(NotificationHelper.EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID, it)
                            }
                            "checkin" -> req.logId?.let {
                                putExtra(NotificationHelper.EXTRA_OPEN_CHECKIN_LOG_ID, it)
                            }
                            "extra" -> putExtra(NotificationHelper.EXTRA_OPEN_EXTRA_DOSE, true)
                        }
                    }
                    runCatching { startActivity(launchIntent) }
                }
            }
        }
    }
}

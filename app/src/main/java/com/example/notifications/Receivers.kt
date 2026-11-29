package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.example.SageDoseApp
import com.example.data.model.IntakeStatus
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? SageDoseApp
        if (app == null) {
            pendingResult.finish()
            return
        }

        val alarmType = intent.getStringExtra(NotificationHelper.EXTRA_ALARM_TYPE)
            ?: NotificationHelper.ALARM_TYPE_DOSE
        val medicationId = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L)
        val scheduleId = intent.getLongExtra(NotificationHelper.EXTRA_SCHEDULE_ID, -1L)
        val nudgeCount = intent.getIntExtra(NotificationHelper.EXTRA_NUDGE_COUNT, 0)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = app.preferencesRepository.getSnapshot()
                val dao = app.database.sageDoseDao()
                val med = dao.getMedicationById(medicationId) ?: return@launch
                if (!med.isActive) return@launch

                when (alarmType) {
                    NotificationHelper.ALARM_TYPE_DOSE,
                    NotificationHelper.ALARM_TYPE_DELAYED,
                    NotificationHelper.ALARM_TYPE_NUDGE -> {
                        val schedule = dao.getScheduleById(scheduleId) ?: return@launch
                        if (!schedule.isEnabled) return@launch

                        val now = System.currentTimeMillis()
                        val today = DateTimeFormatters.todayIsoDate(now)
                        val existingLog = dao.getIntakeLogForSlot(med.id, schedule.id, today)

                        val shouldSkipForFutureDelay =
                            alarmType == NotificationHelper.ALARM_TYPE_NUDGE &&
                                schedule.delayedUntilMillis > now + 15_000L

                        if (existingLog != null) {
                            app.reminderScheduler.cancelPendingFollowUps(med.id, schedule.id)
                        } else if (!shouldSkipForFutureDelay) {
                            if (alarmType == NotificationHelper.ALARM_TYPE_DELAYED) {
                                dao.updateDelayedUntilMillis(schedule.id, 0L)
                            }
                            val baseDoseLabel = DateTimeFormatters.formatDose(med.doseAmount, med.doseUnit)
                            NotificationHelper.showDoseReminderNotification(
                                context = context,
                                prefs = prefs,
                                medicationId = med.id,
                                scheduleId = schedule.id,
                                medicationName = med.name,
                                doseSummary = DateTimeFormatters.formatDoseRange(
                                    med.doseAmount,
                                    med.maxDoseAmount,
                                    med.doseUnit,
                                    med.isAsNeeded
                                ),
                                baseDoseLabel = baseDoseLabel,
                                instructions = med.instructions,
                                scheduledHour = schedule.hour,
                                scheduledMinute = schedule.minute,
                                jitterMinutes = med.jitterMinutes,
                                isAsNeeded = med.isAsNeeded,
                                openDosePickerOnTake = DoseSupplyCalculator.requiresDosePickerOnNotification(med),
                                nudgeCount = if (alarmType == NotificationHelper.ALARM_TYPE_NUDGE) nudgeCount else 0,
                                isDelayedFire = alarmType == NotificationHelper.ALARM_TYPE_DELAYED
                            )

                            // Schedule next periodic repeat nudge if enabled and under safety cap
                            if (prefs.repeatNudgeMinutes > 0 && nudgeCount < ReminderScheduler.MAX_REPEAT_NUDGES) {
                                app.reminderScheduler.scheduleRepeatNudge(
                                    medicationId = med.id,
                                    scheduleId = schedule.id,
                                    scheduledHour = schedule.hour,
                                    scheduledMinute = schedule.minute,
                                    nudgeMinutes = prefs.repeatNudgeMinutes,
                                    nextNudgeCount = nudgeCount + 1
                                )
                            }
                        }

                        // Only roll tomorrow's fresh randomized minute on the primary daily dose alarm
                        if (alarmType == NotificationHelper.ALARM_TYPE_DOSE) {
                            app.reminderScheduler.scheduleNextRandomizedDose(
                                medication = med,
                                schedule = schedule,
                                forceTomorrow = true
                            )
                        }
                    }

                    NotificationHelper.ALARM_TYPE_REFILL -> {
                        if (med.remainingSupply <= med.lowSupplyThreshold) {
                            val schedules = dao.getSchedulesForMedication(med.id).filter { it.isEnabled }
                            val recentLogs = dao.getLogsForMedicationSince(
                                medicationId = med.id,
                                startDate = DateTimeFormatters.isoDateDaysAgo(13)
                            )
                            val forecast = DoseSupplyCalculator.computeRefillForecast(
                                medication = med,
                                enabledScheduleCount = schedules.size.coerceAtLeast(1),
                                medicationLogs = recentLogs
                            )
                            NotificationHelper.showRefillAlertNotification(
                                context = context,
                                prefs = prefs,
                                medicationId = med.id,
                                medicationName = med.name,
                                remainingSupply = med.remainingSupply,
                                supplyUnitLabel = med.supplyUnitLabel,
                                daysRemaining = forecast.typicalDaysLeft,
                                maxDoseDaysRemaining = if (forecast.hasDistinctMaxRange) forecast.maxDoseDaysLeft else null,
                                estimatedRunOutDate = forecast.estimatedRunOutDate
                            )
                            dao.updateLastRefillAlertMillis(med.id, System.currentTimeMillis())
                            app.reminderScheduler.scheduleRefillCheckIfLow(med)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? SageDoseApp
        if (app == null) {
            pendingResult.finish()
            return
        }

        val medicationId = intent.getLongExtra(NotificationHelper.EXTRA_MEDICATION_ID, -1L)
        val scheduleId = intent.getLongExtra(NotificationHelper.EXTRA_SCHEDULE_ID, -1L)
        val scheduledHour = intent.getIntExtra(NotificationHelper.EXTRA_SCHEDULED_HOUR, 8)
        val scheduledMinute = intent.getIntExtra(NotificationHelper.EXTRA_SCHEDULED_MINUTE, 0)
        val notificationId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        val nudgeCount = intent.getIntExtra(NotificationHelper.EXTRA_NUDGE_COUNT, 0)

        if (notificationId > 0) {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    NotificationHelper.ACTION_MARK_TAKEN -> {
                        if (medicationId > 0 && scheduleId > 0) {
                            app.medicationRepository.logDose(
                                medicationId = medicationId,
                                scheduleId = scheduleId,
                                scheduledDate = DateTimeFormatters.todayIsoDate(),
                                scheduledHour = scheduledHour,
                                scheduledMinute = scheduledMinute,
                                status = IntakeStatus.TAKEN,
                                note = "Logged from notification"
                            )
                        }
                    }

                    NotificationHelper.ACTION_SKIP -> {
                        if (medicationId > 0 && scheduleId > 0) {
                            app.medicationRepository.logDose(
                                medicationId = medicationId,
                                scheduleId = scheduleId,
                                scheduledDate = DateTimeFormatters.todayIsoDate(),
                                scheduledHour = scheduledHour,
                                scheduledMinute = scheduledMinute,
                                status = IntakeStatus.SKIPPED,
                                note = "Skipped from notification"
                            )
                        }
                    }

                    NotificationHelper.ACTION_SNOOZE -> {
                        if (medicationId > 0 && scheduleId > 0) {
                            app.reminderScheduler.scheduleDelayedDose(
                                medicationId = medicationId,
                                scheduleId = scheduleId,
                                scheduledHour = scheduledHour,
                                scheduledMinute = scheduledMinute,
                                delayMinutes = 15
                            )
                        }
                    }

                    NotificationHelper.ACTION_DISMISSED -> {
                        if (medicationId > 0 && scheduleId > 0) {
                            val dao = app.database.sageDoseDao()
                            val med = dao.getMedicationById(medicationId)
                            val schedule = dao.getScheduleById(scheduleId)
                            val now = System.currentTimeMillis()
                            val today = DateTimeFormatters.todayIsoDate(now)
                            val existingLog = dao.getIntakeLogForSlot(medicationId, scheduleId, today)
                            val isDelayed = schedule != null && schedule.delayedUntilMillis > now + 5_000L

                            if (med != null && med.isActive && schedule != null && schedule.isEnabled &&
                                existingLog == null && !isDelayed
                            ) {
                                val prefs = app.preferencesRepository.getSnapshot()
                                val effectiveNudgeMins = when {
                                    prefs.repeatNudgeMinutes > 0 -> prefs.repeatNudgeMinutes
                                    prefs.stickyRemindersEnabled -> 10
                                    else -> 0
                                }
                                if (effectiveNudgeMins > 0 && nudgeCount < ReminderScheduler.MAX_REPEAT_NUDGES) {
                                    app.reminderScheduler.scheduleRepeatNudge(
                                        medicationId = medicationId,
                                        scheduleId = scheduleId,
                                        scheduledHour = schedule.hour,
                                        scheduledMinute = schedule.minute,
                                        nudgeMinutes = effectiveNudgeMins,
                                        nextNudgeCount = nudgeCount + 1
                                    )
                                }
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isExactAlarmStateChange = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        val isSupportedAction = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            isExactAlarmStateChange
        if (!isSupportedAction) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? SageDoseApp
        if (app == null) {
            pendingResult.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = app.preferencesRepository.getSnapshot()
                NotificationHelper.ensureChannels(context, prefs)
                app.reminderScheduler.rescheduleAll()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.example.data.local.PreferencesRepository
import com.example.data.local.SageDoseDao
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationScheduleEntity
import com.example.util.DateTimeFormatters
import java.security.SecureRandom
import java.util.Calendar
import java.util.Random
import java.util.TimeZone

class ReminderScheduler(
    private val context: Context,
    private val dao: SageDoseDao,
    private val preferencesRepository: PreferencesRepository
) {
    private val secureRandom = SecureRandom()

    suspend fun rescheduleAll() {
        val activeMeds = dao.getActiveMedicationsWithSchedulesOnce()
        val now = System.currentTimeMillis()
        val todayIso = DateTimeFormatters.todayIsoDate(now)
        for (medWithSchedules in activeMeds) {
            val med = medWithSchedules.medication
            for (schedule in medWithSchedules.schedules) {
                if (schedule.isEnabled) {
                    val alreadyLoggedToday = dao.getIntakeLogForSlot(med.id, schedule.id, todayIso) != null
                    scheduleNextRandomizedDose(
                        medication = med,
                        schedule = schedule,
                        forceTomorrow = alreadyLoggedToday,
                        nowMillis = now
                    )
                    // Preserve any active user-delayed alarm across reboot / time / timezone changes
                    if (!alreadyLoggedToday && schedule.delayedUntilMillis > now + 5_000L) {
                        armAlarm(
                            requestCode = snoozeRequestCode(schedule.id),
                            triggerMillis = schedule.delayedUntilMillis,
                            intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                                putExtra(NotificationHelper.EXTRA_ALARM_TYPE, NotificationHelper.ALARM_TYPE_DELAYED)
                                putExtra(NotificationHelper.EXTRA_MEDICATION_ID, med.id)
                                putExtra(NotificationHelper.EXTRA_SCHEDULE_ID, schedule.id)
                                putExtra(NotificationHelper.EXTRA_SCHEDULED_HOUR, schedule.hour)
                                putExtra(NotificationHelper.EXTRA_SCHEDULED_MINUTE, schedule.minute)
                                putExtra(NotificationHelper.EXTRA_NUDGE_COUNT, 0)
                            }
                        )
                    } else if (schedule.delayedUntilMillis > 0L && schedule.delayedUntilMillis <= now + 5_000L) {
                        dao.updateDelayedUntilMillis(schedule.id, 0L)
                    }
                } else {
                    cancelScheduleAlarm(schedule.id)
                }
            }
            scheduleRefillCheckIfLow(med, nowMillis = now)
        }
    }

    suspend fun scheduleNextRandomizedDose(
        medication: MedicationEntity,
        schedule: MedicationScheduleEntity,
        forceTomorrow: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (!medication.isActive || !schedule.isEnabled) {
            cancelScheduleAlarm(schedule.id)
            return 0L
        }

        val triggerMillis = computeNextRandomizedTriggerMillis(
            hour = schedule.hour,
            minute = schedule.minute,
            jitterMinutes = medication.jitterMinutes.coerceIn(5, 30),
            forceTomorrow = forceTomorrow,
            nowMillis = nowMillis,
            random = secureRandom
        )

        dao.updateNextTriggerMillis(schedule.id, triggerMillis)
        armAlarm(
            requestCode = doseRequestCode(schedule.id),
            triggerMillis = triggerMillis,
            intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                putExtra(NotificationHelper.EXTRA_ALARM_TYPE, NotificationHelper.ALARM_TYPE_DOSE)
                putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medication.id)
                putExtra(NotificationHelper.EXTRA_SCHEDULE_ID, schedule.id)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_HOUR, schedule.hour)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_MINUTE, schedule.minute)
            }
        )
        return triggerMillis
    }

    suspend fun scheduleDelayedDose(
        medicationId: Long,
        scheduleId: Long,
        scheduledHour: Int,
        scheduledMinute: Int,
        delayMinutes: Int
    ): Long {
        val safeMinutes = delayMinutes.coerceIn(1, 360)
        val triggerMillis = System.currentTimeMillis() + safeMinutes * 60_000L
        // Dismiss any active sticky alert and cancel pending nudges while delayed
        cancelAlarm(nudgeRequestCode(scheduleId))
        NotificationHelper.cancelDoseNotification(context, medicationId, scheduleId)
        dao.updateDelayedUntilMillis(scheduleId, triggerMillis)

        armAlarm(
            requestCode = snoozeRequestCode(scheduleId),
            triggerMillis = triggerMillis,
            intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                putExtra(NotificationHelper.EXTRA_ALARM_TYPE, NotificationHelper.ALARM_TYPE_DELAYED)
                putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medicationId)
                putExtra(NotificationHelper.EXTRA_SCHEDULE_ID, scheduleId)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_HOUR, scheduledHour)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_MINUTE, scheduledMinute)
                putExtra(NotificationHelper.EXTRA_NUDGE_COUNT, 0)
            }
        )
        return triggerMillis
    }

    suspend fun clearDelayedDose(scheduleId: Long) {
        cancelAlarm(snoozeRequestCode(scheduleId))
        dao.updateDelayedUntilMillis(scheduleId, 0L)
    }

    fun scheduleRepeatNudge(
        medicationId: Long,
        scheduleId: Long,
        scheduledHour: Int,
        scheduledMinute: Int,
        nudgeMinutes: Int,
        nextNudgeCount: Int
    ) {
        if (nudgeMinutes <= 0 || nextNudgeCount > MAX_REPEAT_NUDGES) return
        val triggerMillis = System.currentTimeMillis() + nudgeMinutes * 60_000L
        armAlarm(
            requestCode = nudgeRequestCode(scheduleId),
            triggerMillis = triggerMillis,
            intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                putExtra(NotificationHelper.EXTRA_ALARM_TYPE, NotificationHelper.ALARM_TYPE_NUDGE)
                putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medicationId)
                putExtra(NotificationHelper.EXTRA_SCHEDULE_ID, scheduleId)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_HOUR, scheduledHour)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_MINUTE, scheduledMinute)
                putExtra(NotificationHelper.EXTRA_NUDGE_COUNT, nextNudgeCount)
            }
        )
    }

    suspend fun cancelPendingFollowUps(medicationId: Long, scheduleId: Long) {
        cancelAlarm(snoozeRequestCode(scheduleId))
        cancelAlarm(nudgeRequestCode(scheduleId))
        NotificationHelper.cancelDoseNotification(context, medicationId, scheduleId)
        dao.updateDelayedUntilMillis(scheduleId, 0L)
    }

    suspend fun scheduleRefillCheckIfLow(
        medication: MedicationEntity,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (!medication.isActive || medication.remainingSupply > medication.lowSupplyThreshold) {
            cancelRefillAlarm(medication.id)
            return
        }

        val prefs = preferencesRepository.getSnapshot()
        val cadenceDays = medication.refillCadenceDays.coerceAtLeast(1)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, prefs.refillAlertHour)
            set(Calendar.MINUTE, prefs.refillAlertMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis + 60_000L) {
                add(Calendar.DAY_OF_YEAR, cadenceDays)
            }
        }

        armAlarm(
            requestCode = refillRequestCode(medication.id),
            triggerMillis = cal.timeInMillis,
            intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                putExtra(NotificationHelper.EXTRA_ALARM_TYPE, NotificationHelper.ALARM_TYPE_REFILL)
                putExtra(NotificationHelper.EXTRA_MEDICATION_ID, medication.id)
            }
        )
    }

    fun cancelScheduleAlarm(scheduleId: Long) {
        cancelAlarm(doseRequestCode(scheduleId))
        cancelAlarm(snoozeRequestCode(scheduleId))
        cancelAlarm(nudgeRequestCode(scheduleId))
    }

    fun cancelRefillAlarm(medicationId: Long) {
        cancelAlarm(refillRequestCode(medicationId))
    }

    private fun armAlarm(requestCode: Int, triggerMillis: Long, intent: Intent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canScheduleExactAlarms(context)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall through to graceful inexact alarm if exact alarm permission was revoked mid-flight
            }
        }
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    private fun cancelAlarm(requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun doseRequestCode(scheduleId: Long): Int = (100_000 + scheduleId).toInt()
    private fun snoozeRequestCode(scheduleId: Long): Int = (300_000 + scheduleId).toInt()
    private fun nudgeRequestCode(scheduleId: Long): Int = (400_000 + scheduleId).toInt()
    private fun refillRequestCode(medicationId: Long): Int = (500_000 + medicationId).toInt()

    companion object {
        const val MAX_REPEAT_NUDGES = 8

        /**
         * Returns true when exact alarms can be scheduled via [AlarmManager.setExactAndAllowWhileIdle].
         * On Android 12+ (API 31+), checks [AlarmManager.canScheduleExactAlarms].
         */
        fun canScheduleExactAlarms(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return false
            return alarmManager.canScheduleExactAlarms()
        }

        /**
         * Builds the system onboarding intent to grant SCHEDULE_EXACT_ALARM on Android 12+.
         */
        fun createExactAlarmSettingsIntent(context: Context): Intent {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    "package:${context.packageName}".toUri()
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri()
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        /**
         * Rolls a uniform random trigger time inside [baseTime - jitterMinutes, baseTime + jitterMinutes].
         * Uses the provided [timeZone] so DST shifts and timezone changes preserve exact local wall-clock
         * target hours before applying the random offset.
         * If today's rolled time (or window end) has already passed, or forceTomorrow is true,
         * rolls a fresh random offset for tomorrow's occurrence.
         */
        fun computeNextRandomizedTriggerMillis(
            hour: Int,
            minute: Int,
            jitterMinutes: Int,
            forceTomorrow: Boolean = false,
            nowMillis: Long = System.currentTimeMillis(),
            random: Random = Random(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val safeJitter = jitterMinutes.coerceIn(5, 30)
            val baseToday = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            fun rollForBase(baseMillis: Long): Long {
                val rangeSeconds = safeJitter * 2 * 60
                val offsetSeconds = random.nextInt(rangeSeconds + 1) - (safeJitter * 60)
                return baseMillis + offsetSeconds * 1000L
            }

            if (!forceTomorrow) {
                val windowEndMillis = baseToday.timeInMillis + safeJitter * 60_000L
                if (nowMillis < windowEndMillis - 30_000L) {
                    val rolledToday = rollForBase(baseToday.timeInMillis)
                    if (rolledToday > nowMillis + 15_000L) {
                        return rolledToday
                    }
                    // If we are already inside the active window, pick a random moment in remaining window
                    val remainingSeconds = ((windowEndMillis - (nowMillis + 15_000L)) / 1000L).toInt()
                    if (remainingSeconds > 0) {
                        return nowMillis + 15_000L + random.nextInt(remainingSeconds + 1) * 1000L
                    }
                }
            }

            val baseTomorrow = (baseToday.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return rollForBase(baseTomorrow.timeInMillis)
        }
    }
}

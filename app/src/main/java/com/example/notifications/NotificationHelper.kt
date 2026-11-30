package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferences
import com.example.util.DateTimeFormatters

data class SoundOption(
    val uriString: String,
    val title: String
)

object NotificationHelper {

    const val REFILL_CHANNEL_ID = "sagedose_refill_alerts"
    const val CHANNEL_PREFIX = "sagedose_dose_reminders_"

    const val ACTION_MARK_TAKEN = "com.example.action.MARK_TAKEN"
    const val ACTION_SKIP = "com.example.action.SKIP"
    const val ACTION_DISMISSED = "com.example.action.DISMISSED"

    const val EXTRA_MEDICATION_ID = "extra_medication_id"
    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_SCHEDULED_HOUR = "extra_scheduled_hour"
    const val EXTRA_SCHEDULED_MINUTE = "extra_scheduled_minute"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_ALARM_TYPE = "extra_alarm_type"
    const val EXTRA_NUDGE_COUNT = "extra_nudge_count"
    const val EXTRA_OPEN_DELAY_MEDICATION_ID = "extra_open_delay_medication_id"
    const val EXTRA_OPEN_DELAY_SCHEDULE_ID = "extra_open_delay_schedule_id"
    const val EXTRA_OPEN_QUICK_TAKE_MEDICATION_ID = "extra_open_quick_take_medication_id"
    const val EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID = "extra_open_quick_take_schedule_id"

    const val ALARM_TYPE_DOSE = "DOSE"
    const val ALARM_TYPE_DELAYED = "DELAYED"
    const val ALARM_TYPE_NUDGE = "NUDGE"
    const val ALARM_TYPE_REFILL = "REFILL"

    fun doseNotificationId(medicationId: Long, scheduleId: Long): Int {
        return (medicationId * 1000 + scheduleId).toInt().coerceAtLeast(1001)
    }

    fun cancelDoseNotification(context: Context, medicationId: Long, scheduleId: Long) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(doseNotificationId(medicationId, scheduleId))
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun notifySafely(context: Context, notificationId: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission was revoked between check and dispatch; fail gracefully without crashing.
        }
    }

    fun ensureChannels(context: Context, prefs: UserPreferences) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Ensure refill channel
        if (manager.getNotificationChannel(REFILL_CHANNEL_ID) == null) {
            val refillChannel = NotificationChannel(
                REFILL_CHANNEL_ID,
                "Refill Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Recurring alerts when medication supply falls below your threshold."
            }
            manager.createNotificationChannel(refillChannel)
        }

        // Ensure active dose reminder channel with chosen sound
        if (manager.getNotificationChannel(prefs.activeChannelId) == null) {
            createDoseChannel(context, prefs.activeChannelId, prefs.soundUri)
        }
    }

    /**
     * Android 8+ caches channel sounds permanently per channel ID.
     * Creating a fresh versioned channel ID guarantees the newly picked sound plays immediately.
     */
    fun rotateDoseReminderChannel(
        context: Context,
        previousChannelId: String,
        soundUriString: String
    ): String {
        val newChannelId = "${CHANNEL_PREFIX}${System.currentTimeMillis()}"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            createDoseChannel(context, newChannelId, soundUriString)
            if (previousChannelId.startsWith(CHANNEL_PREFIX) && previousChannelId != newChannelId) {
                runCatching { manager.deleteNotificationChannel(previousChannelId) }
            }
        }
        return newChannelId
    }

    private fun createDoseChannel(context: Context, channelId: String, soundUriString: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            channelId,
            "Medication Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Randomized dose reminders delivered inside your chosen window."
            enableVibration(true)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            when {
                soundUriString == UserPreferences.SOUND_SILENT -> setSound(null, null)
                soundUriString.isBlank() -> setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    audioAttrs
                )
                else -> setSound(soundUriString.toUri(), audioAttrs)
            }
        }
        manager.createNotificationChannel(channel)
    }

    fun loadSystemNotificationSounds(context: Context): List<SoundOption> {
        val options = mutableListOf(
            SoundOption("", "System Default"),
            SoundOption(UserPreferences.SOUND_SILENT, "Silent (Vibrate Only)")
        )
        runCatching {
            val rm = RingtoneManager(context)
            rm.setType(RingtoneManager.TYPE_NOTIFICATION)
            val cursor = rm.cursor
            cursor?.use {
                while (it.moveToNext()) {
                    val title = it.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                    val uri = rm.getRingtoneUri(it.position)?.toString() ?: continue
                    if (options.none { existing -> existing.uriString == uri }) {
                        options.add(SoundOption(uriString = uri, title = title))
                    }
                }
            }
        }
        return options
    }

    fun showDoseReminderNotification(
        context: Context,
        prefs: UserPreferences,
        medicationId: Long,
        scheduleId: Long,
        medicationName: String,
        doseSummary: String,
        baseDoseLabel: String,
        instructions: String,
        scheduledHour: Int,
        scheduledMinute: Int,
        jitterMinutes: Int,
        isAsNeeded: Boolean = false,
        openDosePickerOnTake: Boolean = false,
        nudgeCount: Int = 0,
        isDelayedFire: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context, prefs)

        val notificationId = doseNotificationId(medicationId, scheduleId)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openDosePickerOnTake) {
                putExtra(EXTRA_OPEN_QUICK_TAKE_MEDICATION_ID, medicationId)
                putExtra(EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID, scheduleId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markTakenPending = if (openDosePickerOnTake) {
            val pickDoseIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_QUICK_TAKE_MEDICATION_ID, medicationId)
                putExtra(EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID, scheduleId)
            }
            PendingIntent.getActivity(
                context,
                notificationId + 10_000,
                pickDoseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            val markTakenIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_MARK_TAKEN
                putExtra(EXTRA_MEDICATION_ID, medicationId)
                putExtra(EXTRA_SCHEDULE_ID, scheduleId)
                putExtra(EXTRA_SCHEDULED_HOUR, scheduledHour)
                putExtra(EXTRA_SCHEDULED_MINUTE, scheduledMinute)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            PendingIntent.getBroadcast(
                context,
                notificationId + 10_000,
                markTakenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        // Opens SageDose directly into the Delay picker dialog (15m / 30m / 1h / Custom)
        val delayIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DELAY_MEDICATION_ID, medicationId)
            putExtra(EXTRA_OPEN_DELAY_SCHEDULE_ID, scheduleId)
        }
        val delayPending = PendingIntent.getActivity(
            context,
            notificationId + 20_000,
            delayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_SKIP
            putExtra(EXTRA_MEDICATION_ID, medicationId)
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_SCHEDULED_HOUR, scheduledHour)
            putExtra(EXTRA_SCHEDULED_MINUTE, scheduledMinute)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val skipPending = PendingIntent.getBroadcast(
            context,
            notificationId + 30_000,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissedIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DISMISSED
            putExtra(EXTRA_MEDICATION_ID, medicationId)
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_SCHEDULED_HOUR, scheduledHour)
            putExtra(EXTRA_SCHEDULED_MINUTE, scheduledMinute)
            putExtra(EXTRA_NUDGE_COUNT, nudgeCount)
        }
        val dismissedPending = PendingIntent.getBroadcast(
            context,
            notificationId + 40_000,
            dismissedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val windowText = DateTimeFormatters.formatWindowRange(scheduledHour, scheduledMinute, jitterMinutes)
        val title = when {
            nudgeCount > 0 -> "SageDose • $medicationName (Reminder #${nudgeCount + 1})"
            isDelayedFire -> "SageDose • $medicationName (Delayed)"
            else -> "SageDose • $medicationName"
        }
        val shortBody = when {
            nudgeCount > 0 -> "Still pending: $doseSummary. Tap to take, delay, or skip."
            isDelayedFire -> "Delayed reminder: $doseSummary is ready."
            else -> "Time for $doseSummary ($windowText)"
        }
        val fullBody = buildString {
            append(
                when {
                    nudgeCount > 0 -> "Still pending: $doseSummary (window $windowText)."
                    isDelayedFire -> "Delayed reminder for $doseSummary (scheduled $windowText)."
                    else -> "Time for $doseSummary (window $windowText)."
                }
            )
            if (instructions.isNotBlank()) {
                append("\n$instructions")
            }
            if (prefs.stickyRemindersEnabled) {
                append("\nStays active until taken, delayed, or skipped.")
            }
        }

        val skipLabel = if (isAsNeeded) "Not Needed" else "Skip"
        val takeLabel = when {
            openDosePickerOnTake -> "Take..."
            baseDoseLabel.isNotBlank() -> "Take $baseDoseLabel"
            else -> "Take"
        }

        val builder = NotificationCompat.Builder(context, prefs.activeChannelId)
            .setSmallIcon(R.drawable.ic_notification_sagedose)
            .setContentTitle(title)
            .setContentText(shortBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOngoing(prefs.stickyRemindersEnabled)
            .setAutoCancel(!prefs.stickyRemindersEnabled)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(dismissedPending)
            .addAction(0, takeLabel, markTakenPending)
            .addAction(0, "Delay...", delayPending)
            .addAction(0, skipLabel, skipPending)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            when {
                prefs.soundUri == UserPreferences.SOUND_SILENT -> builder.setSound(null)
                prefs.soundUri.isBlank() -> builder.setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                )
                else -> builder.setSound(prefs.soundUri.toUri())
            }
        }

        notifySafely(context, notificationId, builder.build())
    }

    fun showRefillAlertNotification(
        context: Context,
        prefs: UserPreferences,
        medicationId: Long,
        medicationName: String,
        remainingSupply: Double,
        supplyUnitLabel: String,
        daysRemaining: Int,
        maxDoseDaysRemaining: Int? = null,
        estimatedRunOutDate: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context, prefs)

        val notificationId = (800_000 + medicationId).toInt()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remainingStr = DateTimeFormatters.formatAmount(remainingSupply)
        val typicalText = if (daysRemaining <= 0) "<1d typical" else "~${daysRemaining}d typical"
        val daysText = if (maxDoseDaysRemaining != null && maxDoseDaysRemaining < daysRemaining) {
            val maxStr = if (maxDoseDaysRemaining <= 0) "<1d" else "~${maxDoseDaysRemaining}d"
            "$typicalText • $maxStr at max"
        } else {
            if (daysRemaining <= 0) "Less than 1 day left" else "~$daysRemaining day(s) left"
        }
        val runOutSuffix = if (!estimatedRunOutDate.isNullOrBlank()) {
            " Est. run-out: $estimatedRunOutDate."
        } else {
            ""
        }
        val body = "$medicationName is running low: $remainingStr $supplyUnitLabel remaining ($daysText).$runOutSuffix Open SageDose to log your refill or count check."

        val notification = NotificationCompat.Builder(context, REFILL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_sagedose)
            .setContentTitle("Refill Reminder • $medicationName")
            .setContentText("$remainingStr $supplyUnitLabel left ($daysText)")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        notifySafely(context, notificationId, notification)
    }

    fun sendTestReminder(context: Context, prefs: UserPreferences) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context, prefs)

        val notificationId = 999_001
        val openIntent = Intent(context, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, prefs.activeChannelId)
            .setSmallIcon(R.drawable.ic_notification_sagedose)
            .setContentTitle("SageDose • Test Reminder")
            .setContentText("Playing \"${prefs.soundTitle}\" — randomized reminders are ready.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        notifySafely(context, notificationId, notification)
    }
}

package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.SageDoseApp
import com.example.data.model.IntakeStatus
import com.example.notifications.NotificationHelper
import com.example.util.DateTimeFormatters
import com.example.wear.PhoneWearSyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SageDoseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                SageDoseWidgetUpdater.updateWidgetsNow(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                SageDoseWidgetUpdater.updateWidgetsNow(context, appWidgetManager, intArrayOf(appWidgetId))
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_WIDGET_TAKE &&
            action != ACTION_WIDGET_STEP_UP &&
            action != ACTION_WIDGET_STEP_DOWN
        ) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? SageDoseApp
        if (app == null) {
            pendingResult.finish()
            return
        }

        val medicationId = intent.getLongExtra(EXTRA_MEDICATION_ID, -1L)
        val scheduleId = intent.getLongExtra(EXTRA_SCHEDULE_ID, -1L)
        val scheduledHour = intent.getIntExtra(EXTRA_SCHEDULED_HOUR, 8)
        val scheduledMinute = intent.getIntExtra(EXTRA_SCHEDULED_MINUTE, 0)
        val doseAmountExtra = intent.getDoubleExtra(EXTRA_DOSE_AMOUNT, -1.0)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val todayIso = DateTimeFormatters.todayIsoDate()
                val dao = app.database.sageDoseDao()
                when (action) {
                    ACTION_WIDGET_STEP_UP, ACTION_WIDGET_STEP_DOWN -> {
                        if (medicationId > 0L && scheduleId > 0L) {
                            val med = dao.getMedicationById(medicationId)
                            if (med != null) {
                                val current = WidgetOverrideStore.getPendingAmount(context, todayIso, scheduleId)
                                    ?: med.doseAmount
                                val next = if (action == ACTION_WIDGET_STEP_UP) {
                                    WidgetDoseMath.stepUp(med, current)
                                } else {
                                    WidgetDoseMath.stepDown(med, current)
                                }
                                WidgetOverrideStore.setPendingAmount(context, todayIso, scheduleId, next)
                            }
                        }
                    }

                    ACTION_WIDGET_TAKE -> {
                        if (medicationId > 0L && scheduleId > 0L) {
                            val resolvedAmount = WidgetOverrideStore.getPendingAmount(context, todayIso, scheduleId)
                                ?: doseAmountExtra.takeIf { it > 0.0 }
                            app.medicationRepository.logDose(
                                medicationId = medicationId,
                                scheduleId = scheduleId,
                                scheduledDate = todayIso,
                                scheduledHour = scheduledHour,
                                scheduledMinute = scheduledMinute,
                                status = IntakeStatus.TAKEN,
                                actualDoseAmount = resolvedAmount,
                                note = ""
                            )
                            WidgetOverrideStore.clearPendingAmount(context, scheduleId)
                        }
                    }
                }
                SageDoseWidgetUpdater.updateAllWidgetsNow(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_TAKE = "com.example.widget.ACTION_WIDGET_TAKE"
        const val ACTION_WIDGET_STEP_UP = "com.example.widget.ACTION_WIDGET_STEP_UP"
        const val ACTION_WIDGET_STEP_DOWN = "com.example.widget.ACTION_WIDGET_STEP_DOWN"

        const val EXTRA_MEDICATION_ID = "widget_extra_medication_id"
        const val EXTRA_SCHEDULE_ID = "widget_extra_schedule_id"
        const val EXTRA_SCHEDULED_HOUR = "widget_extra_scheduled_hour"
        const val EXTRA_SCHEDULED_MINUTE = "widget_extra_scheduled_minute"
        const val EXTRA_DOSE_AMOUNT = "widget_extra_dose_amount"
    }
}

object SageDoseWidgetUpdater {

    private val updaterScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        // Always push latest state to paired Wear OS watch companion even if no home widget is pinned
        PhoneWearSyncManager.pushSnapshotAsync(appContext)

        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(ComponentName(appContext, SageDoseWidgetProvider::class.java))
        if (ids.isEmpty()) return

        updaterScope.launch {
            runCatching {
                updateWidgetsNow(appContext, manager, ids)
            }
        }
    }

    internal suspend fun updateAllWidgetsNow(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(ComponentName(appContext, SageDoseWidgetProvider::class.java))
        if (ids.isEmpty()) return
        updateWidgetsNow(appContext, manager, ids)
    }

    internal suspend fun updateWidgetsNow(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext as? SageDoseApp ?: return
        val dao = app.database.sageDoseDao()
        val nowMillis = System.currentTimeMillis()
        val todayIso = DateTimeFormatters.todayIsoDate(nowMillis)

        val meds = dao.getActiveMedicationsWithSchedulesOnce()
        val todayLogs = dao.getIntakeLogsSinceOnce(todayIso).filter { it.scheduledDate == todayIso }

        val snapshot = WidgetSnapshotBuilder.build(
            medications = meds,
            todayLogs = todayLogs,
            nowMillis = nowMillis,
            pendingAmountForSchedule = { scheduleId ->
                WidgetOverrideStore.getPendingAmount(context, todayIso, scheduleId)
            }
        )

        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val views = buildRemoteViews(context, appWidgetId, snapshot, minHeightDp)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        snapshot: WidgetDoseSnapshot,
        minHeightDp: Int
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_sagedose)
        val openAppPi = createOpenAppPendingIntent(context, requestCode = 10_000 + appWidgetId)

        // Header tap always opens SageDose Today tab
        views.setOnClickPendingIntent(R.id.widget_header_row, openAppPi)

        // Progress badge ("2/4 today")
        if (snapshot.todayScheduledCount > 0) {
            views.setViewVisibility(R.id.widget_progress_badge, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_progress_badge,
                "${snapshot.todayTakenCount}/${snapshot.todayScheduledCount} today"
            )
        } else {
            views.setViewVisibility(R.id.widget_progress_badge, View.GONE)
        }

        val upcoming = snapshot.nextUpcoming
        if (upcoming != null) {
            views.setViewVisibility(R.id.widget_upcoming_container, View.VISIBLE)
            views.setViewVisibility(R.id.widget_empty_or_done_container, View.GONE)

            val headerRes = when {
                upcoming.isDelayed -> R.string.widget_header_delayed
                upcoming.isDueNow -> R.string.widget_header_due_now
                else -> R.string.widget_header_next_dose
            }
            val headerColorRes = if (upcoming.isDueNow || upcoming.isDelayed) {
                R.color.widget_tertiary
            } else {
                R.color.widget_primary
            }
            views.setTextViewText(R.id.widget_header_label, context.getString(headerRes))
            views.setTextColor(R.id.widget_header_label, ContextCompat.getColor(context, headerColorRes))

            views.setTextViewText(R.id.widget_next_med_name, upcoming.medication.name)
            views.setTextViewText(R.id.widget_next_dose_time, upcoming.timeLabel)

            val formattedDose = WidgetDoseMath.formatCompactDose(
                upcoming.plannedAmount,
                upcoming.medication.doseUnit
            )
            views.setTextViewText(R.id.widget_next_dose_amount, formattedDose)
            val amountColorRes = if (upcoming.isModifiedFromDefault) {
                R.color.widget_primary
            } else {
                R.color.widget_ink_primary
            }
            views.setTextColor(R.id.widget_next_dose_amount, ContextCompat.getColor(context, amountColorRes))

            val quickModifyPi = createOpenQuickModifyPendingIntent(
                context = context,
                scheduleId = upcoming.schedule.id,
                requestCode = 20_000 + appWidgetId
            )
            views.setOnClickPendingIntent(R.id.widget_upcoming_info_row, quickModifyPi)
            views.setOnClickPendingIntent(R.id.widget_next_dose_amount, quickModifyPi)
            views.setOnClickPendingIntent(R.id.widget_btn_modify_dose, quickModifyPi)

            views.setOnClickPendingIntent(
                R.id.widget_btn_dose_minus,
                createActionPendingIntent(
                    context = context,
                    action = SageDoseWidgetProvider.ACTION_WIDGET_STEP_DOWN,
                    upcoming = upcoming,
                    requestCode = 30_000 + appWidgetId
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_dose_plus,
                createActionPendingIntent(
                    context = context,
                    action = SageDoseWidgetProvider.ACTION_WIDGET_STEP_UP,
                    upcoming = upcoming,
                    requestCode = 40_000 + appWidgetId
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_take_dose,
                createActionPendingIntent(
                    context = context,
                    action = SageDoseWidgetProvider.ACTION_WIDGET_TAKE,
                    upcoming = upcoming,
                    requestCode = 50_000 + appWidgetId
                )
            )
        } else {
            views.setViewVisibility(R.id.widget_upcoming_container, View.GONE)
            views.setViewVisibility(R.id.widget_empty_or_done_container, View.VISIBLE)
            views.setTextColor(R.id.widget_header_label, ContextCompat.getColor(context, R.color.widget_primary))

            if (!snapshot.hasMedications) {
                views.setTextViewText(R.id.widget_header_label, context.getString(R.string.app_name).uppercase())
                views.setTextViewText(R.id.widget_done_title, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widget_done_subtitle, context.getString(R.string.widget_empty_subtitle))
                views.setViewVisibility(R.id.widget_btn_extra_dose, View.GONE)
                views.setOnClickPendingIntent(R.id.widget_empty_or_done_container, openAppPi)
            } else {
                views.setTextViewText(R.id.widget_header_label, context.getString(R.string.widget_header_all_done))
                views.setTextViewText(R.id.widget_done_title, context.getString(R.string.widget_all_done_title))
                views.setTextViewText(
                    R.id.widget_done_subtitle,
                    snapshot.tomorrowFirstDoseLabel ?: context.getString(R.string.widget_empty_subtitle)
                )
                views.setViewVisibility(R.id.widget_btn_extra_dose, View.VISIBLE)
                views.setOnClickPendingIntent(R.id.widget_empty_or_done_container, openAppPi)
                views.setOnClickPendingIntent(
                    R.id.widget_btn_extra_dose,
                    createOpenExtraDosePendingIntent(context, requestCode = 60_000 + appWidgetId)
                )
            }
        }

        // Zone 2: Previous Doses Today (compact adaptive row count based on widget height)
        val maxVisibleRows = when {
            minHeightDp >= 210 -> 3
            minHeightDp >= 160 || upcoming == null -> 2
            else -> 1
        }
        val prevDoses = snapshot.previousDosesToday
        val visibleRows = prevDoses.take(maxVisibleRows)
        val hiddenCount = (prevDoses.size - visibleRows.size).coerceAtLeast(0)

        views.setOnClickPendingIntent(R.id.widget_previous_header_row, openAppPi)
        if (hiddenCount > 0) {
            views.setViewVisibility(R.id.widget_previous_more_badge, View.VISIBLE)
            views.setTextViewText(R.id.widget_previous_more_badge, "+$hiddenCount more")
        } else {
            views.setViewVisibility(R.id.widget_previous_more_badge, View.GONE)
        }

        if (visibleRows.isEmpty()) {
            views.setViewVisibility(
                R.id.widget_previous_empty,
                if (snapshot.hasMedications) View.VISIBLE else View.GONE
            )
            views.setOnClickPendingIntent(R.id.widget_previous_empty, openAppPi)
        } else {
            views.setViewVisibility(R.id.widget_previous_empty, View.GONE)
        }

        val rowSlots = listOf(
            Triple(R.id.widget_prev_row_1, R.id.widget_prev_1_icon, R.id.widget_prev_1_text to R.id.widget_prev_1_action),
            Triple(R.id.widget_prev_row_2, R.id.widget_prev_2_icon, R.id.widget_prev_2_text to R.id.widget_prev_2_action),
            Triple(R.id.widget_prev_row_3, R.id.widget_prev_3_icon, R.id.widget_prev_3_text to R.id.widget_prev_3_action)
        )

        rowSlots.forEachIndexed { index, (rowId, iconId, textAndAction) ->
            val (textId, actionId) = textAndAction
            val item = visibleRows.getOrNull(index)
            if (item == null) {
                views.setViewVisibility(rowId, View.GONE)
            } else {
                views.setViewVisibility(rowId, View.VISIBLE)
                views.setImageViewResource(
                    iconId,
                    if (item.isTaken) R.drawable.ic_widget_check else R.drawable.ic_widget_skip
                )
                views.setTextViewText(textId, item.summaryText)

                val chipLabel: String
                val chipBgRes: Int
                val chipTextColorRes: Int
                val clickPi: PendingIntent

                if (item.isTaken) {
                    clickPi = createOpenCheckInPendingIntent(
                        context = context,
                        logId = item.log.id,
                        requestCode = 70_000 + (appWidgetId * 10) + index
                    )
                    if (item.hasCheckIn) {
                        chipLabel = if (item.tagCount > 0) {
                            "${item.tagCount} ${if (item.tagCount == 1) "tag" else "tags"}"
                        } else {
                            context.getString(R.string.widget_action_checked)
                        }
                        chipBgRes = R.drawable.bg_widget_pill_tonal
                        chipTextColorRes = R.color.widget_on_primary_container
                    } else {
                        chipLabel = context.getString(R.string.widget_action_checkin)
                        chipBgRes = R.drawable.bg_widget_pill_tertiary
                        chipTextColorRes = R.color.widget_on_tertiary_container
                    }
                } else {
                    val schedId = item.log.scheduleId
                    clickPi = if (schedId != null && schedId > 0L) {
                        createOpenQuickModifyPendingIntent(
                            context = context,
                            scheduleId = schedId,
                            requestCode = 80_000 + (appWidgetId * 10) + index
                        )
                    } else {
                        openAppPi
                    }
                    chipLabel = context.getString(R.string.widget_action_edit)
                    chipBgRes = R.drawable.bg_widget_stepper
                    chipTextColorRes = R.color.widget_ink_primary
                }

                views.setTextViewText(actionId, chipLabel)
                views.setInt(actionId, "setBackgroundResource", chipBgRes)
                views.setTextColor(actionId, ContextCompat.getColor(context, chipTextColorRes))
                views.setOnClickPendingIntent(rowId, clickPi)
                views.setOnClickPendingIntent(actionId, clickPi)
            }
        }

        return views
    }

    private fun createOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenQuickModifyPendingIntent(
        context: Context,
        scheduleId: Long,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationHelper.EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID, scheduleId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenCheckInPendingIntent(
        context: Context,
        logId: Long,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationHelper.EXTRA_OPEN_CHECKIN_LOG_ID, logId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenExtraDosePendingIntent(
        context: Context,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationHelper.EXTRA_OPEN_EXTRA_DOSE, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createActionPendingIntent(
        context: Context,
        action: String,
        upcoming: WidgetUpcomingDose,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, SageDoseWidgetProvider::class.java).apply {
            this.action = action
            putExtra(SageDoseWidgetProvider.EXTRA_MEDICATION_ID, upcoming.medication.id)
            putExtra(SageDoseWidgetProvider.EXTRA_SCHEDULE_ID, upcoming.schedule.id)
            putExtra(SageDoseWidgetProvider.EXTRA_SCHEDULED_HOUR, upcoming.schedule.hour)
            putExtra(SageDoseWidgetProvider.EXTRA_SCHEDULED_MINUTE, upcoming.schedule.minute)
            putExtra(SageDoseWidgetProvider.EXTRA_DOSE_AMOUNT, upcoming.plannedAmount)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

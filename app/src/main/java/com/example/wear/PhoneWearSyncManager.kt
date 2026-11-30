package com.example.wear

import android.content.Context
import com.example.SageDoseApp
import com.example.data.model.BuiltInConditions
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DoseCheckInTags
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import com.example.widget.WidgetDoseMath
import com.example.widget.WidgetOverrideStore
import com.example.widget.WidgetSnapshotBuilder
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

object PhoneWearSyncManager {

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val snapshotAdapter = moshi.adapter(WearDoseSnapshotDto::class.java)

    fun pushSnapshotAsync(context: Context) {
        val appContext = context.applicationContext
        syncScope.launch {
            pushSnapshotNow(appContext)
        }
    }

    suspend fun pushSnapshotNow(context: Context) {
        val appContext = context.applicationContext
        val app = appContext as? SageDoseApp ?: return

        val dataClient = Wearable.getDataClient(appContext)
        val wearableAvailable = runCatching {
            GoogleApiAvailability.getInstance()
                .checkApiAvailability(dataClient)
                .await()
            true
        }.getOrDefault(false)
        if (!wearableAvailable) return

        runCatching {
            val dto = buildSnapshotDto(app)
            val json = snapshotAdapter.toJson(dto)
            val request = PutDataMapRequest.create(WearSyncPaths.DATA_WATCH_SNAPSHOT).apply {
                dataMap.putString(WearSyncPaths.KEY_SNAPSHOT_JSON, json)
                dataMap.putLong(WearSyncPaths.KEY_UPDATED_AT_MILLIS, dto.updatedAtMillis)
            }.asPutDataRequest().setUrgent()
            dataClient.putDataItem(request).await()
        }
    }

    internal suspend fun buildSnapshotDto(app: SageDoseApp): WearDoseSnapshotDto {
        val dao = app.database.sageDoseDao()
        val nowMillis = System.currentTimeMillis()
        val todayIso = DateTimeFormatters.todayIsoDate(nowMillis)
        val meds = dao.getActiveMedicationsWithSchedulesOnce()
        val todayLogs = dao.getIntakeLogsSinceOnce(todayIso).filter { it.scheduledDate == todayIso }
        val conditions = dao.getAllConditionProfilesOnce().ifEmpty { BuiltInConditions.defaults }
        val medLookup = meds.associateBy { it.medication.id }

        val widgetSnapshot = WidgetSnapshotBuilder.build(
            medications = meds,
            todayLogs = todayLogs,
            nowMillis = nowMillis,
            pendingAmountForSchedule = { scheduleId ->
                WidgetOverrideStore.getPendingAmount(app, todayIso, scheduleId)
            }
        )

        val upcomingDto = widgetSnapshot.nextUpcoming?.let { next ->
            val med = next.medication
            val quickSteps = DoseSupplyCalculator.generateQuickDoseSteps(med).map { it.amount }
            WearUpcomingDoseDto(
                medicationId = med.id,
                scheduleId = next.schedule.id,
                medicationName = med.name,
                scheduledHour = next.schedule.hour,
                scheduledMinute = next.schedule.minute,
                timeLabel = next.timeLabel,
                defaultAmount = med.doseAmount,
                plannedAmount = next.plannedAmount,
                stepSize = WidgetDoseMath.stepSizeFor(med),
                minAmount = WidgetDoseMath.minAllowedAmount(med),
                maxAmount = WidgetDoseMath.maxAllowedAmount(med),
                doseUnit = med.doseUnit,
                supplyUnitLabel = med.supplyUnitLabel,
                isDueNow = next.isDueNow,
                isDelayed = next.isDelayed,
                isAsNeeded = med.isAsNeeded,
                quickSteps = quickSteps
            )
        }

        val previousDtos = widgetSnapshot.previousDosesToday.map { prev ->
            val med = medLookup[prev.log.medicationId]?.medication
            val promptConfig = ConditionTagResolver.resolveCheckInPrompt(med, conditions)
            val feelTags = DoseCheckInTags.parse(prev.log.feelTagsCsv)
            val triggerTags = DoseCheckInTags.parse(prev.log.triggerTagsCsv)
            val timeStr = if (prev.isTaken) {
                DateTimeFormatters.formatTimestampTime(prev.log.actualTimestampMillis)
            } else {
                DateTimeFormatters.formatTime12h(prev.log.scheduledHour, prev.log.scheduledMinute)
            }
            WearPreviousDoseDto(
                logId = prev.log.id,
                medicationId = prev.log.medicationId,
                scheduleId = prev.log.scheduleId,
                medicationName = prev.medicationName,
                isTaken = prev.isTaken,
                doseAmount = prev.log.doseAmountSnapshot,
                doseUnit = prev.log.doseUnitSnapshot,
                stepSize = med?.let { WidgetDoseMath.stepSizeFor(it) } ?: 0.5,
                minAmount = med?.let { WidgetDoseMath.minAllowedAmount(it) } ?: 0.25,
                maxAmount = med?.let { WidgetDoseMath.maxAllowedAmount(it) }
                    ?: (prev.log.doseAmountSnapshot * 3.0).coerceAtLeast(1.0),
                timeLabel = timeStr,
                feelTags = feelTags,
                triggerTags = triggerTags,
                note = prev.log.note,
                availableResponseTags = (promptConfig.responseTags + feelTags).distinct().take(8),
                availableTriggerTags = (promptConfig.triggerTags + triggerTags).distinct().take(6),
                hasCheckIn = prev.hasCheckIn
            )
        }

        return WearDoseSnapshotDto(
            todayIso = widgetSnapshot.todayIso,
            updatedAtMillis = nowMillis,
            hasMedications = widgetSnapshot.hasMedications,
            todayTakenCount = widgetSnapshot.todayTakenCount,
            todayScheduledCount = widgetSnapshot.todayScheduledCount,
            nextUpcoming = upcomingDto,
            tomorrowFirstDoseLabel = widgetSnapshot.tomorrowFirstDoseLabel,
            previousDosesToday = previousDtos
        )
    }
}

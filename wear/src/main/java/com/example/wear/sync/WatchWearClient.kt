package com.example.wear.sync

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

/**
 * Bidirectional Wearable Data Layer client for the Wear OS companion app.
 */
class WatchWearClient(context: Context) {

    private val appContext = context.applicationContext
    private val dataClient: DataClient = Wearable.getDataClient(appContext)
    private val messageClient = Wearable.getMessageClient(appContext)
    private val nodeClient = Wearable.getNodeClient(appContext)
    private val capabilityClient = Wearable.getCapabilityClient(appContext)

    private val dataListener = DataClient.OnDataChangedListener { events: DataEventBuffer ->
        try {
            for (event in events) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearSyncPaths.DATA_WATCH_SNAPSHOT
                ) {
                    val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                    val json = dataMap.getString(WearSyncPaths.KEY_SNAPSHOT_JSON)
                    if (!json.isNullOrBlank()) {
                        WatchSnapshotStore.saveSnapshotJson(appContext, json)
                    }
                }
            }
        } finally {
            events.release()
        }
    }

    fun startListening() {
        runCatching {
            dataClient.addListener(dataListener)
        }
    }

    fun stopListening() {
        runCatching {
            dataClient.removeListener(dataListener)
        }
    }

    suspend fun loadLatestDataItem(): Boolean {
        if (!isWearableApiAvailable()) return false
        return runCatching {
            val uri = Uri.Builder()
                .scheme("wear")
                .path(WearSyncPaths.DATA_WATCH_SNAPSHOT)
                .build()
            val buffer = dataClient.getDataItems(uri).await()
            var loadedAny = false
            try {
                for (item in buffer) {
                    val json = DataMapItem.fromDataItem(item).dataMap
                        .getString(WearSyncPaths.KEY_SNAPSHOT_JSON)
                    if (!json.isNullOrBlank()) {
                        WatchSnapshotStore.saveSnapshotJson(appContext, json)
                        loadedAny = true
                    }
                }
            } finally {
                buffer.release()
            }
            loadedAny
        }.getOrDefault(false)
    }

    suspend fun requestSyncFromPhone(): Boolean {
        return sendMessageToPhone(WearSyncPaths.MSG_REQUEST_SYNC, ByteArray(0))
    }

    suspend fun takeDose(upcoming: WearUpcomingDoseDto, amount: Double): Boolean {
        val payload = WatchSnapshotStore.moshi
            .adapter(WearTakeDoseRequest::class.java)
            .toJson(
                WearTakeDoseRequest(
                    medicationId = upcoming.medicationId,
                    scheduleId = upcoming.scheduleId,
                    scheduledHour = upcoming.scheduledHour,
                    scheduledMinute = upcoming.scheduledMinute,
                    doseAmount = amount
                )
            )
        return sendMessageToPhone(WearSyncPaths.MSG_TAKE_DOSE, payload.toByteArray(Charsets.UTF_8))
    }

    suspend fun skipDose(upcoming: WearUpcomingDoseDto): Boolean {
        val payload = WatchSnapshotStore.moshi
            .adapter(WearSkipDoseRequest::class.java)
            .toJson(
                WearSkipDoseRequest(
                    medicationId = upcoming.medicationId,
                    scheduleId = upcoming.scheduleId,
                    scheduledHour = upcoming.scheduledHour,
                    scheduledMinute = upcoming.scheduledMinute
                )
            )
        return sendMessageToPhone(WearSyncPaths.MSG_SKIP_DOSE, payload.toByteArray(Charsets.UTF_8))
    }

    suspend fun delayDose(upcoming: WearUpcomingDoseDto, delayMinutes: Int): Boolean {
        val payload = WatchSnapshotStore.moshi
            .adapter(WearDelayDoseRequest::class.java)
            .toJson(
                WearDelayDoseRequest(
                    medicationId = upcoming.medicationId,
                    scheduleId = upcoming.scheduleId,
                    scheduledHour = upcoming.scheduledHour,
                    scheduledMinute = upcoming.scheduledMinute,
                    delayMinutes = delayMinutes
                )
            )
        return sendMessageToPhone(WearSyncPaths.MSG_DELAY_DOSE, payload.toByteArray(Charsets.UTF_8))
    }

    suspend fun saveCheckIn(
        logId: Long,
        responseTags: List<String>,
        triggerTags: List<String>,
        note: String,
        modifiedDoseAmount: Double?
    ): Boolean {
        val payload = WatchSnapshotStore.moshi
            .adapter(WearSaveCheckInRequest::class.java)
            .toJson(
                WearSaveCheckInRequest(
                    logId = logId,
                    responseTags = responseTags,
                    triggerTags = triggerTags,
                    note = note,
                    modifiedDoseAmount = modifiedDoseAmount
                )
            )
        return sendMessageToPhone(WearSyncPaths.MSG_SAVE_CHECKIN, payload.toByteArray(Charsets.UTF_8))
    }

    suspend fun openOnPhone(type: String = "home", scheduleId: Long? = null, logId: Long? = null): Boolean {
        val payload = WatchSnapshotStore.moshi
            .adapter(WearOpenOnPhoneRequest::class.java)
            .toJson(WearOpenOnPhoneRequest(type = type, scheduleId = scheduleId, logId = logId))
        return sendMessageToPhone(WearSyncPaths.MSG_OPEN_ON_PHONE, payload.toByteArray(Charsets.UTF_8))
    }

    private suspend fun isWearableApiAvailable(): Boolean {
        return runCatching {
            GoogleApiAvailability.getInstance()
                .checkApiAvailability(dataClient)
                .await()
            true
        }.getOrDefault(false)
    }

    private suspend fun findPhoneNodeIds(): List<String> {
        val capable = runCatching {
            capabilityClient
                .getCapability(WearSyncPaths.CAPABILITY_PHONE_APP, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
                .map { it.id }
        }.getOrDefault(emptyList())
        if (capable.isNotEmpty()) return capable

        return runCatching {
            nodeClient.connectedNodes.await().map { it.id }
        }.getOrDefault(emptyList())
    }

    private suspend fun sendMessageToPhone(path: String, data: ByteArray): Boolean {
        if (!isWearableApiAvailable()) return false
        val nodeIds = findPhoneNodeIds()
        if (nodeIds.isEmpty()) return false
        var sentAny = false
        for (nodeId in nodeIds) {
            val ok = runCatching {
                messageClient.sendMessage(nodeId, path, data).await()
                true
            }.getOrDefault(false)
            if (ok) sentAny = true
        }
        return sentAny
    }
}

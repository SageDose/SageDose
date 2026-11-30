package com.example.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

/**
 * Receives background Data Layer updates from the phone so the watch cache stays current
 * even while the companion app is closed.
 */
class WatchWearListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        try {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearSyncPaths.DATA_WATCH_SNAPSHOT
                ) {
                    val json = DataMapItem.fromDataItem(event.dataItem)
                        .dataMap
                        .getString(WearSyncPaths.KEY_SNAPSHOT_JSON)
                    if (!json.isNullOrBlank()) {
                        WatchSnapshotStore.saveSnapshotJson(applicationContext, json)
                    }
                }
            }
        } finally {
            dataEvents.release()
        }
    }
}

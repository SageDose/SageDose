package com.example.wear.sync

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists the latest medication snapshot synced from the phone so the watch app renders
 * immediately on launch and updates live when new Data Layer events arrive.
 */
object WatchSnapshotStore {

    private const val PREFS_NAME = "sagedose_watch_cache"
    private const val KEY_SNAPSHOT_JSON = "snapshot_json"

    internal val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val snapshotAdapter = moshi.adapter(WearDoseSnapshotDto::class.java)

    private val _snapshot = MutableStateFlow<WearDoseSnapshotDto?>(null)
    val snapshot: StateFlow<WearDoseSnapshotDto?> = _snapshot.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val json = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SNAPSHOT_JSON, null)
        if (!json.isNullOrBlank()) {
            val parsed = runCatching { snapshotAdapter.fromJson(json) }.getOrNull()
            if (parsed != null) {
                _snapshot.value = parsed
            }
        }
    }

    fun saveSnapshotJson(context: Context, json: String) {
        val parsed = runCatching { snapshotAdapter.fromJson(json) }.getOrNull() ?: return
        loaded = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SNAPSHOT_JSON, json)
            .apply()
        _snapshot.value = parsed
    }
}

package com.example.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.wear.sync.WatchSnapshotStore
import com.example.wear.sync.WatchWearClient
import com.example.wear.ui.WearSageDoseApp
import com.example.wear.ui.theme.SageDoseWearTheme
import kotlinx.coroutines.launch

class WearMainActivity : ComponentActivity() {

    private lateinit var wearClient: WatchWearClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchSnapshotStore.ensureLoaded(this)
        wearClient = WatchWearClient(this)

        setContent {
            val snapshot by WatchSnapshotStore.snapshot.collectAsStateWithLifecycle()
            SageDoseWearTheme {
                WearSageDoseApp(
                    snapshot = snapshot,
                    wearClient = wearClient
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        wearClient.startListening()
        lifecycleScope.launch {
            wearClient.loadLatestDataItem()
            wearClient.requestSyncFromPhone()
        }
    }

    override fun onPause() {
        super.onPause()
        wearClient.stopListening()
    }
}

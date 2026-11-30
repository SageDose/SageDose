package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notifications.NotificationHelper
import com.example.ui.SageDoseRoot
import com.example.ui.SageDoseViewModel
import com.example.ui.theme.SageDoseTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SageDoseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val prefs = state.preferences
            SageDoseTheme(
                themeMode = prefs.themeMode,
                colorPalette = prefs.colorPalette,
                useDynamicColor = prefs.useDynamicColor,
                amoledDark = prefs.amoledDark,
                headingStyle = prefs.headingStyle,
                customPrimaryArgb = prefs.customPrimaryArgb,
                customSecondaryArgb = prefs.customSecondaryArgb,
                customTertiaryArgb = prefs.customTertiaryArgb
            ) {
                SageDoseRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val delayScheduleId = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_DELAY_SCHEDULE_ID, -1L) ?: -1L
        if (delayScheduleId > 0L) {
            viewModel.requestOpenDelayForSchedule(delayScheduleId)
            intent?.removeExtra(NotificationHelper.EXTRA_OPEN_DELAY_SCHEDULE_ID)
        }
        val quickTakeScheduleId = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID, -1L) ?: -1L
        if (quickTakeScheduleId > 0L) {
            viewModel.requestOpenQuickTakeForSchedule(quickTakeScheduleId)
            intent?.removeExtra(NotificationHelper.EXTRA_OPEN_QUICK_TAKE_SCHEDULE_ID)
        }
        val checkInLogId = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_CHECKIN_LOG_ID, -1L) ?: -1L
        if (checkInLogId > 0L) {
            viewModel.requestOpenCheckInForLog(checkInLogId)
            intent?.removeExtra(NotificationHelper.EXTRA_OPEN_CHECKIN_LOG_ID)
        }
        val openExtraDose = intent?.getBooleanExtra(NotificationHelper.EXTRA_OPEN_EXTRA_DOSE, false) ?: false
        if (openExtraDose) {
            viewModel.requestOpenExtraDose()
            intent?.removeExtra(NotificationHelper.EXTRA_OPEN_EXTRA_DOSE)
        }
    }
}

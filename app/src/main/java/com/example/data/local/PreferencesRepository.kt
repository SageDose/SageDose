package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppColorPalette
import com.example.data.model.HeadingStyle
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sageDoseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sagedose_preferences"
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorPalette: AppColorPalette = AppColorPalette.BOTANICAL_SAGE,
    /** When true on Android 12+, adapts colors to the device wallpaper via Material You. */
    val useDynamicColor: Boolean = false,
    /** Uses pure black surfaces in Dark Mode for OLED / AMOLED displays. */
    val amoledDark: Boolean = false,
    val headingStyle: HeadingStyle = HeadingStyle.EDITORIAL,
    val customPrimaryArgb: Int = DEFAULT_CUSTOM_PRIMARY_ARGB,
    val customSecondaryArgb: Int = DEFAULT_CUSTOM_SECONDARY_ARGB,
    val customTertiaryArgb: Int = DEFAULT_CUSTOM_TERTIARY_ARGB,
    /** Empty string = System Default, "SILENT" = Silent, otherwise Ringtone URI string. */
    val soundUri: String = "",
    val soundTitle: String = "System Default",
    val activeChannelId: String = DEFAULT_REMINDER_CHANNEL_ID,
    val refillAlertHour: Int = 9,
    val refillAlertMinute: Int = 0,
    val showExactRandomizedTime: Boolean = false,
    /** Keeps dose reminders pinned in the notification shade until taken, skipped, or delayed. */
    val stickyRemindersEnabled: Boolean = true,
    /** Periodic repeat nudge cadence in minutes (0 = Off, 10, 15, or 30). */
    val repeatNudgeMinutes: Int = 15,
    /** Double-dose safety confirmation cooldown in minutes (0 = Off, 120, 180, 240). */
    val doubleDoseGuardMinutes: Int = 180
) {
    companion object {
        const val SOUND_SILENT = "SILENT"
        const val DEFAULT_REMINDER_CHANNEL_ID = "sagedose_dose_reminders_default"
        const val DEFAULT_CUSTOM_PRIMARY_ARGB = 0xFF2B6E68.toInt()
        const val DEFAULT_CUSTOM_SECONDARY_ARGB = 0xFF547285.toInt()
        const val DEFAULT_CUSTOM_TERTIARY_ARGB = 0xFFD4774B.toInt()
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_PALETTE = stringPreferencesKey("color_palette")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val AMOLED_DARK = booleanPreferencesKey("amoled_dark")
        val HEADING_STYLE = stringPreferencesKey("heading_style")
        val CUSTOM_PRIMARY_ARGB = intPreferencesKey("custom_primary_argb")
        val CUSTOM_SECONDARY_ARGB = intPreferencesKey("custom_secondary_argb")
        val CUSTOM_TERTIARY_ARGB = intPreferencesKey("custom_tertiary_argb")
        val SOUND_URI = stringPreferencesKey("sound_uri")
        val SOUND_TITLE = stringPreferencesKey("sound_title")
        val ACTIVE_CHANNEL_ID = stringPreferencesKey("active_channel_id")
        val REFILL_ALERT_HOUR = intPreferencesKey("refill_alert_hour")
        val REFILL_ALERT_MINUTE = intPreferencesKey("refill_alert_minute")
        val SHOW_EXACT_RANDOM_TIME = booleanPreferencesKey("show_exact_random_time")
        val STICKY_REMINDERS_ENABLED = booleanPreferencesKey("sticky_reminders_enabled")
        val REPEAT_NUDGE_MINUTES = intPreferencesKey("repeat_nudge_minutes")
        val DOUBLE_DOSE_GUARD_MINUTES = intPreferencesKey("double_dose_guard_minutes")
    }

    val preferencesFlow: Flow<UserPreferences> = context.sageDoseDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val paletteStr = prefs[Keys.COLOR_PALETTE] ?: AppColorPalette.BOTANICAL_SAGE.name
        val headingStr = prefs[Keys.HEADING_STYLE] ?: HeadingStyle.EDITORIAL.name
        UserPreferences(
            themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM),
            colorPalette = runCatching { AppColorPalette.valueOf(paletteStr) }.getOrDefault(AppColorPalette.BOTANICAL_SAGE),
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            amoledDark = prefs[Keys.AMOLED_DARK] ?: false,
            headingStyle = runCatching { HeadingStyle.valueOf(headingStr) }.getOrDefault(HeadingStyle.EDITORIAL),
            customPrimaryArgb = prefs[Keys.CUSTOM_PRIMARY_ARGB] ?: UserPreferences.DEFAULT_CUSTOM_PRIMARY_ARGB,
            customSecondaryArgb = prefs[Keys.CUSTOM_SECONDARY_ARGB] ?: UserPreferences.DEFAULT_CUSTOM_SECONDARY_ARGB,
            customTertiaryArgb = prefs[Keys.CUSTOM_TERTIARY_ARGB] ?: UserPreferences.DEFAULT_CUSTOM_TERTIARY_ARGB,
            soundUri = prefs[Keys.SOUND_URI] ?: "",
            soundTitle = prefs[Keys.SOUND_TITLE] ?: "System Default",
            activeChannelId = prefs[Keys.ACTIVE_CHANNEL_ID] ?: UserPreferences.DEFAULT_REMINDER_CHANNEL_ID,
            refillAlertHour = prefs[Keys.REFILL_ALERT_HOUR] ?: 9,
            refillAlertMinute = prefs[Keys.REFILL_ALERT_MINUTE] ?: 0,
            showExactRandomizedTime = prefs[Keys.SHOW_EXACT_RANDOM_TIME] ?: false,
            stickyRemindersEnabled = prefs[Keys.STICKY_REMINDERS_ENABLED] ?: true,
            repeatNudgeMinutes = prefs[Keys.REPEAT_NUDGE_MINUTES] ?: 15,
            doubleDoseGuardMinutes = prefs[Keys.DOUBLE_DOSE_GUARD_MINUTES] ?: 180
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setColorPalette(palette: AppColorPalette) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.COLOR_PALETTE] = palette.name
            prefs[Keys.USE_DYNAMIC_COLOR] = false
        }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setAmoledDark(enabled: Boolean) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.AMOLED_DARK] = enabled
        }
    }

    suspend fun setHeadingStyle(style: HeadingStyle) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.HEADING_STYLE] = style.name
        }
    }

    suspend fun setCustomPaletteColors(
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int
    ) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_PRIMARY_ARGB] = primaryArgb or 0xFF000000.toInt()
            prefs[Keys.CUSTOM_SECONDARY_ARGB] = secondaryArgb or 0xFF000000.toInt()
            prefs[Keys.CUSTOM_TERTIARY_ARGB] = tertiaryArgb or 0xFF000000.toInt()
            prefs[Keys.COLOR_PALETTE] = AppColorPalette.CUSTOM.name
            prefs[Keys.USE_DYNAMIC_COLOR] = false
        }
    }

    suspend fun setNotificationSound(soundUri: String, soundTitle: String, newChannelId: String) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.SOUND_URI] = soundUri
            prefs[Keys.SOUND_TITLE] = soundTitle
            prefs[Keys.ACTIVE_CHANNEL_ID] = newChannelId
        }
    }

    suspend fun setRefillAlertTime(hour: Int, minute: Int) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.REFILL_ALERT_HOUR] = hour
            prefs[Keys.REFILL_ALERT_MINUTE] = minute
        }
    }

    suspend fun setShowExactRandomizedTime(show: Boolean) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.SHOW_EXACT_RANDOM_TIME] = show
        }
    }

    suspend fun setStickyRemindersEnabled(enabled: Boolean) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.STICKY_REMINDERS_ENABLED] = enabled
        }
    }

    suspend fun setRepeatNudgeMinutes(minutes: Int) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.REPEAT_NUDGE_MINUTES] = minutes.coerceAtLeast(0)
        }
    }

    suspend fun setDoubleDoseGuardMinutes(minutes: Int) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.DOUBLE_DOSE_GUARD_MINUTES] = minutes.coerceAtLeast(0)
        }
    }

    /**
     * Atomically restores appearance, custom palette, refill timing, reminder behavior,
     * and validated notification sound settings from a Backup v4 payload.
     */
    suspend fun restorePreferences(restored: UserPreferences) {
        context.sageDoseDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = restored.themeMode.name
            prefs[Keys.COLOR_PALETTE] = restored.colorPalette.name
            prefs[Keys.USE_DYNAMIC_COLOR] = restored.useDynamicColor
            prefs[Keys.AMOLED_DARK] = restored.amoledDark
            prefs[Keys.HEADING_STYLE] = restored.headingStyle.name
            prefs[Keys.CUSTOM_PRIMARY_ARGB] = restored.customPrimaryArgb or 0xFF000000.toInt()
            prefs[Keys.CUSTOM_SECONDARY_ARGB] = restored.customSecondaryArgb or 0xFF000000.toInt()
            prefs[Keys.CUSTOM_TERTIARY_ARGB] = restored.customTertiaryArgb or 0xFF000000.toInt()
            prefs[Keys.SOUND_URI] = restored.soundUri
            prefs[Keys.SOUND_TITLE] = restored.soundTitle.ifBlank { "System Default" }
            prefs[Keys.ACTIVE_CHANNEL_ID] = restored.activeChannelId.ifBlank {
                UserPreferences.DEFAULT_REMINDER_CHANNEL_ID
            }
            prefs[Keys.REFILL_ALERT_HOUR] = restored.refillAlertHour.coerceIn(0, 23)
            prefs[Keys.REFILL_ALERT_MINUTE] = restored.refillAlertMinute.coerceIn(0, 59)
            prefs[Keys.SHOW_EXACT_RANDOM_TIME] = restored.showExactRandomizedTime
            prefs[Keys.STICKY_REMINDERS_ENABLED] = restored.stickyRemindersEnabled
            prefs[Keys.REPEAT_NUDGE_MINUTES] = restored.repeatNudgeMinutes.coerceIn(0, 120)
            prefs[Keys.DOUBLE_DOSE_GUARD_MINUTES] = restored.doubleDoseGuardMinutes.coerceIn(0, 720)
        }
    }
}

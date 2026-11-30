package com.example.widget

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight private store for temporary inline dose adjustments made directly on the
 * home screen widget before the user taps "Take". Auto-resets on a new calendar day.
 */
internal object WidgetOverrideStore {

    private const val PREFS_NAME = "sagedose_widget_state"
    private const val KEY_DAY_ISO = "active_day_iso"
    private const val KEY_PREFIX = "pending_dose_"

    private fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun ensureCurrentDay(sp: SharedPreferences, todayIso: String) {
        val storedDay = sp.getString(KEY_DAY_ISO, null)
        if (storedDay != todayIso) {
            sp.edit().clear().putString(KEY_DAY_ISO, todayIso).apply()
        }
    }

    fun getPendingAmount(context: Context, todayIso: String, scheduleId: Long): Double? {
        val sp = prefs(context)
        ensureCurrentDay(sp, todayIso)
        val raw = sp.getString("$KEY_PREFIX$scheduleId", null) ?: return null
        return raw.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    fun setPendingAmount(context: Context, todayIso: String, scheduleId: Long, amount: Double) {
        val sp = prefs(context)
        ensureCurrentDay(sp, todayIso)
        sp.edit().putString("$KEY_PREFIX$scheduleId", amount.toString()).apply()
    }

    fun clearPendingAmount(context: Context, scheduleId: Long) {
        prefs(context).edit().remove("$KEY_PREFIX$scheduleId").apply()
    }
}

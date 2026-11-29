package com.example.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object DateTimeFormatters {

    private val numberFormat = DecimalFormat("#,##0.##")

    fun formatAmount(value: Double): String = numberFormat.format(value)

    fun formatDose(amount: Double, unit: String): String {
        val formatted = formatAmount(amount)
        return "$formatted $unit"
    }

    fun formatDoseRange(
        minAmount: Double,
        maxAmount: Double?,
        unit: String,
        isAsNeeded: Boolean = false
    ): String {
        val base = if (maxAmount != null && maxAmount > minAmount) {
            "${formatAmount(minAmount)}–${formatAmount(maxAmount)} $unit"
        } else {
            formatDose(minAmount, unit)
        }
        return if (isAsNeeded) "$base (as needed)" else base
    }

    fun localZoneOffsetSeconds(
        epochMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        return timeZone.getOffset(epochMillis) / 1000
    }

    fun formatZoneOffset(offsetSeconds: Int): String {
        val sign = if (offsetSeconds >= 0) "+" else "-"
        val totalMinutes = abs(offsetSeconds) / 60
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return String.format(Locale.US, "UTC%s%02d:%02d", sign, hours, minutes)
    }

    fun todayIsoDate(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(nowMillis))
    }

    fun isoDateDaysAgo(
        daysAgo: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return fmt.format(cal.time)
    }

    fun epochMillisForIsoDateAndTime(
        isoDate: String,
        hour24: Int,
        minute: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val parts = isoDate.split("-")
        val cal = Calendar.getInstance(timeZone).apply {
            if (parts.size == 3) {
                val y = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                val d = parts[2].toIntOrNull()
                if (y != null && m != null && d != null) {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, (m - 1).coerceIn(0, 11))
                    set(Calendar.DAY_OF_MONTH, d.coerceIn(1, 31))
                }
            }
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun formatFullDateHeader(nowMillis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date(nowMillis))
    }

    fun formatIsoDateShort(isoDate: String): String {
        return runCatching {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
            if (date != null) {
                SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
            } else {
                isoDate
            }
        }.getOrDefault(isoDate)
    }

    fun formatIsoDateLong(isoDate: String): String {
        return runCatching {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
            if (date != null) {
                SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(date)
            } else {
                isoDate
            }
        }.getOrDefault(isoDate)
    }

    fun formatDayOfMonth(isoDate: String): String {
        return runCatching {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
            if (date != null) {
                SimpleDateFormat("d", Locale.getDefault()).format(date)
            } else {
                ""
            }
        }.getOrDefault("")
    }

    fun formatTime12h(hour24: Int, minute: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
    }

    fun formatTimestampTime(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(epochMillis))
    }

    fun formatTimestampDateTime(epochMillis: Long): String {
        return SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(epochMillis))
    }

    fun formatTimestampDate(epochMillis: Long): String {
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMillis))
    }

    fun formatWindowRange(hour24: Int, minute: Int, jitterMinutes: Int): String {
        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            add(Calendar.MINUTE, -jitterMinutes)
        }
        val endCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            add(Calendar.MINUTE, jitterMinutes)
        }
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        return "${fmt.format(startCal.time)} – ${fmt.format(endCal.time)}"
    }

    fun greetingForCurrentHour(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val hour = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
        return when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun timeOfDayBucket(hour24: Int): String {
        return when {
            hour24 < 12 -> "Morning"
            hour24 < 17 -> "Afternoon"
            else -> "Evening"
        }
    }

    fun formatElapsedSince(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val diffMinutes = ((nowMillis - timestampMillis) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMinutes < 1L -> "Just now"
            diffMinutes < 60L -> "${diffMinutes}m ago"
            diffMinutes < 24L * 60L -> {
                val hours = diffMinutes / 60L
                val mins = diffMinutes % 60L
                if (mins == 0L) "${hours}h ago" else "${hours}h ${mins}m ago"
            }
            else -> {
                val days = diffMinutes / (24L * 60L)
                val hours = (diffMinutes % (24L * 60L)) / 60L
                if (hours == 0L) "${days}d ago" else "${days}d ${hours}h ago"
            }
        }
    }

    fun formatFutureDateInDays(
        daysFromNow: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, daysFromNow.coerceAtLeast(0))
        }
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return fmt.format(cal.time)
    }

    /**
     * Computes exact calendar days between two YYYY-MM-DD strings in UTC so DST
     * spring-forward (23h) and fall-back (25h) transitions never produce off-by-one day counts.
     */
    fun daysBetweenIsoDates(earlierIso: String, laterIso: String): Int {
        return runCatching {
            val utcFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val d1 = utcFmt.parse(earlierIso)?.time ?: return@runCatching 0
            val d2 = utcFmt.parse(laterIso)?.time ?: return@runCatching 0
            ((d2 - d1) / 86_400_000L).toInt()
        }.getOrDefault(0)
    }
}

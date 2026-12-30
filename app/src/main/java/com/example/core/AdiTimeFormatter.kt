package com.example.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Unified 12-hour Arabic time formatter used across clocks, messages, statuses,
 * calls, and notifications.
 *
 * Examples:
 *  - formatTime12h(date, includeSeconds = true)  -> "01:04:37 ص" / "01:04:37 م"
 *  - formatTime12h(date, includeSeconds = false) -> "01:04 ص" / "01:04 م"
 */
object AdiTimeFormatter {
    private val time12NoSec = ThreadLocal.withInitial { SimpleDateFormat("hh:mm", Locale.US) }
    private val time12WithSec = ThreadLocal.withInitial { SimpleDateFormat("hh:mm:ss", Locale.US) }
    private val dateShortFmt = ThreadLocal.withInitial { SimpleDateFormat("dd/MM", Locale.US) }
    private val dateFullFmt = ThreadLocal.withInitial { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    private val isoDateFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    fun periodAr(date: Date): String {
        val cal = Calendar.getInstance().apply { time = date }
        return if (cal.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
    }

    fun clockOnly12h(date: Date, includeSeconds: Boolean = false): String {
        val fmt = if (includeSeconds) {
            time12WithSec.get() ?: SimpleDateFormat("hh:mm:ss", Locale.US)
        } else {
            time12NoSec.get() ?: SimpleDateFormat("hh:mm", Locale.US)
        }
        return fmt.format(date)
    }

    fun formatTime12h(date: Date, includeSeconds: Boolean = false): String {
        return "${clockOnly12h(date, includeSeconds)} ${periodAr(date)}"
    }

    fun formatDateTime12h(date: Date, includeYear: Boolean = false): String {
        val dFmt = if (includeYear) {
            dateFullFmt.get() ?: SimpleDateFormat("dd/MM/yyyy", Locale.US)
        } else {
            dateShortFmt.get() ?: SimpleDateFormat("dd/MM", Locale.US)
        }
        return "${dFmt.format(date)} ${formatTime12h(date)}"
    }

    fun formatIsoDateTime12h(date: Date): String {
        val fmt = isoDateFmt.get() ?: SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return "${fmt.format(date)} ${formatTime12h(date)}"
    }

    fun formatRoomTimestamp(date: Date): String {
        val nowCal = Calendar.getInstance()
        val msgCal = Calendar.getInstance().apply { time = date }
        return when {
            nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR) -> formatTime12h(date)
            nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) - msgCal.get(Calendar.DAY_OF_YEAR) == 1 -> "أمس"
            else -> (dateShortFmt.get() ?: SimpleDateFormat("dd/MM", Locale.US)).format(date)
        }
    }
}

package com.manews.app.ui.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object RelativeTimeFormatter {

    fun format(isoDateString: String?): String {
        if (isoDateString.isNullOrBlank()) return ""
        return try {
            val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = format.parse(isoDateString) ?: return isoDateString
            val now = System.currentTimeMillis()
            val diffMs = now - date.time

            val diffSeconds = diffMs / 1000
            val diffMinutes = diffSeconds / 60
            val diffHours = diffMinutes / 60
            val diffDays = diffHours / 24

            when {
                diffMinutes < 1 -> "Vừa xong"
                diffMinutes < 60 -> "$diffMinutes phút trước"
                diffHours < 24 -> "$diffHours giờ trước"
                diffDays < 7 -> "$diffDays ngày trước"
                else -> {
                    val displayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                    displayFormat.format(date)
                }
            }
        } catch (e: Exception) {
            isoDateString
        }
    }
}

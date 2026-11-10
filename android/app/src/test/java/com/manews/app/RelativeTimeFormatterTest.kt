package com.manews.app

import com.manews.app.ui.common.RelativeTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class RelativeTimeFormatterTest {

    @Test
    fun testEmptyOrNullDate() {
        assertEquals("", RelativeTimeFormatter.format(null))
        assertEquals("", RelativeTimeFormatter.format(""))
        assertEquals("", RelativeTimeFormatter.format("   "))
    }

    @Test
    fun testInvalidDateReturnsOriginal() {
        assertEquals("not-a-date", RelativeTimeFormatter.format("not-a-date"))
    }

    @Test
    fun testRecentDateReturnsJustNow() {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val nowIso = format.format(Date())
        assertEquals("Vừa xong", RelativeTimeFormatter.format(nowIso))
    }

    @Test
    fun testOneHourAgo() {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val oneHourAgo = Date(System.currentTimeMillis() - 65 * 60 * 1000)
        val formatted = RelativeTimeFormatter.format(format.format(oneHourAgo))
        assertEquals("1 giờ trước", formatted)
    }
}

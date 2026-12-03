package com.manews.app.ui.common

import java.text.Normalizer

/*
 * Rewrites Vietnamese text so the speech engine pronounces it properly. Only spoken text changes, never what
 * is shown. Only unambiguous cases belong here; keep in step with web/public/app/speech.js.
 */

private const val START = """(?<![\p{L}\p{N}])"""
private const val END = """(?![\p{L}\p{N}])"""

private val ABBREVIATIONS = listOf(
    """TP\.?\s?HCM""" to "Thành phố Hồ Chí Minh",
    """TP(?:\.\s*|\s+)(?=\p{Lu})""" to "Thành phố ",
    "UBND" to "Ủy ban nhân dân",
    "HĐND" to "Hội đồng nhân dân",
    "TAND" to "Tòa án nhân dân",
    "VKSND" to "Viện kiểm sát nhân dân",
    "ĐBQH" to "đại biểu Quốc hội",
    "GD(?:&|-| và )ĐT" to "Giáo dục và Đào tạo",
    "GTVT" to "Giao thông Vận tải",
    "THPT" to "trung học phổ thông",
    "THCS" to "trung học cơ sở",
    "BHXH" to "bảo hiểm xã hội",
    "BHYT" to "bảo hiểm y tế",
    "CSGT" to "cảnh sát giao thông",
    "TNGT" to "tai nạn giao thông",
    "PCCC" to "phòng cháy chữa cháy",
    "HLV" to "huấn luyện viên",
    "CLB" to "câu lạc bộ",
    "CĐV" to "cổ động viên",
    "ĐTQG" to "đội tuyển quốc gia"
).map { (pattern, spoken) ->
    // A pattern ending in a lookahead already says what must follow it
    val end = if (pattern.endsWith("""(?=\p{Lu})""")) "" else END
    Regex(START + "(?:" + pattern + ")" + end) to spoken
}

/** Units are only expanded right after a number. */
private val UNITS = listOf(
    "km/h" to "ki lô mét trên giờ",
    "km[2²]" to "ki lô mét vuông",
    "m[2²]" to "mét vuông",
    "m[3³]" to "mét khối",
    "ha" to "héc ta",
    "USD" to "đô la Mỹ"
).map { (unit, spoken) -> Regex("""(?<=\d)\s?(?:$unit)$END""") to " $spoken" }

/** Road/rail markers such as "Km877+600". */
private val KILOMETRE_POST = Regex("""$START[Kk][Mm]\s?(\d+)\+(\d+)""")

/** "3/12" is a date only after a word of time; elsewhere it may be a score or a fraction. */
private val DATE = Regex(
    """$START([Nn]gày|[Ss]áng|[Tt]rưa|[Cc]hiều|[Tt]ối|[Đđ]êm)\s(0?[1-9]|[12]\d|3[01])/(0?[1-9]|1[0-2])(?:/(\d{4}))?(?![\p{N}/])"""
)

private val MONTH_AND_YEAR = Regex("""$START([Tt]háng)\s(0?[1-9]|1[0-2])/(\d{4})(?![\p{N}/])""")

fun normalizeVietnameseForSpeech(text: String): String {
    var spoken = Normalizer.normalize(text, Normalizer.Form.NFC)
    spoken = DATE.replace(spoken) { match ->
        val (word, day, month, year) = match.destructured
        "$word ${day.toInt()} tháng ${month.toInt()}" + if (year.isEmpty()) "" else " năm $year"
    }
    spoken = MONTH_AND_YEAR.replace(spoken) { match ->
        val (word, month, year) = match.destructured
        "$word ${month.toInt()} năm $year"
    }
    spoken = KILOMETRE_POST.replace(spoken) { "ki lô mét ${it.groupValues[1]} cộng ${it.groupValues[2]}" }
    for ((pattern, replacement) in ABBREVIATIONS + UNITS) spoken = pattern.replace(spoken, replacement)
    return spoken
}

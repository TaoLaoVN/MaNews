package com.manews.app.ui.common

private val LABELS = mapOf(
    "thoi-su" to "Thời sự",
    "the-gioi" to "Thế giới",
    "kinh-te" to "Kinh tế",
    "cong-nghe" to "Công nghệ",
    "the-thao" to "Thể thao",
    "giai-tri" to "Giải trí",
    "suc-khoe" to "Sức khỏe",
    "chuyen-la" to "Chuyện lạ",
    "giao-duc" to "Giáo dục",
    "phap-luat" to "Pháp luật",
    "du-lich" to "Du lịch",
    "khoa-hoc" to "Khoa học",
    "doi-song" to "Đời sống",
    "xe" to "Xe",
    "bat-dong-san" to "Bất động sản"
)

/** Turns a raw category slug ("thoi-su") into a readable label ("Thời sự"); unknown slugs are prettified. */
fun categoryLabel(raw: String): String {
    val key = raw.trim().lowercase()
    LABELS[key]?.let { return it }
    if (!key.contains('-') || key.any { !it.isLetterOrDigit() && it != '-' }) return raw
    return key.replace('-', ' ').replaceFirstChar { it.uppercase() }
}

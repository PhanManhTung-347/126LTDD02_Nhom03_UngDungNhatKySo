package com.example.nhom03_nhatkyso.domain.model

import java.text.Normalizer
import java.util.Locale
import java.util.UUID

object CategoryRules {
    const val MAX_CATEGORIES = 50
    const val MAX_NAME = 40
    const val MAX_DESCRIPTION = 120
    val iconKeys = listOf("sport", "book", "work", "game", "travel", "spark", "music", "food", "heart", "other")
    val colorKeys = listOf("teal", "blue", "violet", "rose", "amber", "slate")

    fun clean(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFC)
        .trim().replace(Regex("\\s+"), " ")

    fun key(value: String): String = clean(value).lowercase(Locale.ROOT)

    fun defaults(userId: String): List<ActivityCategory> {
        require(userId.isNotBlank())
        fun item(system: String, name: String, description: String, icon: String, color: String) =
            ActivityCategory(UUID.nameUUIDFromBytes("$userId:category:$system".toByteArray(Charsets.UTF_8)).toString(),
                userId, name, description, icon, color, system)
        return listOf(
            item("sport", "Thể thao", "Chạy bộ, đi bộ và rèn luyện", "sport", "teal"),
            item("study", "Học tập", "Học bài, đọc sách", "book", "blue"),
            item("work", "Công việc", "Làm việc, họp nhóm", "work", "violet"),
            item("leisure", "Giải trí", "Thư giãn, gặp gỡ", "game", "rose"),
            item("travel", "Di chuyển", "Những chuyến đi", "travel", "amber"),
            item("other", "Khác", "Hoạt động chưa phân loại", "other", "slate")
        )
    }
}
package com.example.nhom03_nhatkyso.feature.user.ai

import com.example.nhom03_nhatkyso.core.validation.NksValidation

object AiRequestRules {
    fun error(input: AiInput, task: AiTask): String? {
        if (input.owner.isBlank()) return "Phiên người dùng không hợp lệ. Hãy mở lại màn hình."
        val allowed = when (input.mode) {
            "diary" -> setOf(AiTask.DRAFT, AiTask.POLISH, AiTask.TITLES, AiTask.QUESTIONS)
            "moment" -> setOf(AiTask.CAPTION)
            "week" -> setOf(AiTask.WEEK)
            else -> return "Chức năng AI không hợp lệ."
        }
        if (task !in allowed) return "Tác vụ AI không phù hợp với màn hình này."
        NksValidation.text(input.title, "Tiêu đề", 120)?.let { return it }
        val limit = when (input.mode) { "moment" -> 2000; "week" -> 30000; else -> 20000 }
        NksValidation.text(input.body, "Nội dung gửi AI", limit)?.let { return it }
        if (task !in setOf(AiTask.QUESTIONS, AiTask.CAPTION) && input.body.isBlank())
            return "Hãy viết vài dòng hoặc thêm dữ liệu trước khi dùng gợi ý."
        if (task == AiTask.CAPTION && input.photo.isBlank()) return "Hãy chọn một ảnh trước."
        if (task == AiTask.WEEK) {
            for ((value, label, max) in listOf(
                Triple(input.range, "Khoảng thời gian", 100),
                Triple(input.counts, "Số liệu tuần", 500),
                Triple(input.moods, "Cảm xúc trong tuần", 1000)
            )) NksValidation.text(value, label, max)?.let { return it }
        }
        return null
    }
}
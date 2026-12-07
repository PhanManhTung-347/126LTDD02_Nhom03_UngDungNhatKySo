package com.example.nhom03_nhatkyso.feature.user.ai

import androidx.fragment.app.Fragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object AiWeekSnapshot {
    fun create(fragment: Fragment, weekTimestamp: Long = System.currentTimeMillis()): AiInput {
        val container = fragment.appContainer()
        val owner = container.session?.id ?: "local"
        val start = Calendar.getInstance().apply {
            timeInMillis = weekTimestamp
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7))
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 7) }
        val startMs = start.timeInMillis
        val endMs = end.timeInMillis
        val now = System.currentTimeMillis()
        fun inWeek(time: Long) = time >= startMs && time < endMs && time <= now
        val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        // Dữ liệu cũ có bản ghi trùng ngày: lấy bản cập nhật mới nhất.
        val diaries = container.diaryRepository.entries.value.filter {
            it.userId == owner && !it.isDeleted && !it.isDraft && inWeek(it.createdAt)
        }.groupBy { dayFormat.format(it.createdAt) }.values.map { sameDay ->
            sameDay.maxByOrNull { it.updatedAt }!!
        }.sortedBy { it.createdAt }
        val activities = container.activityRepository.entries.value.filter {
            it.userId == owner && !it.isDeleted && it.endedAt != null && inWeek(it.startedAt)
        }.sortedBy { it.startedAt }
        val moments = container.momentRepository.entries.value.count {
            it.userId == owner && !it.isDeleted && inWeek(it.createdAt)
        }
        require(diaries.isNotEmpty() || activities.isNotEmpty()) {
            "Tuần này chưa có nhật ký hoặc hoạt động hoàn thành để nhìn lại."
        }
        require(activities.size <= 300) { "Tuần có hơn 300 hoạt động. Hãy giảm phạm vi dữ liệu trước khi gửi AI." }
        val text = buildString {
            diaries.forEach {
                append("Ngày: ${dayFormat.format(it.createdAt)}\nTiêu đề: ${it.title}\n")
                append("Cảm xúc tự chọn: ${it.mood.orEmpty()}\n${it.content}\n\n")
            }
            activities.forEach {
                append("Hoạt động: ${it.title} · ${it.category} · ${it.durationMillis / 60000} phút\n")
            }
        }
        require(text.length <= 30000) {
            "Nội dung tuần vượt 30.000 ký tự cho một lần gửi AI. Nhật ký vẫn được giữ nguyên."
        }
        val dateFormat = SimpleDateFormat("dd/MM", Locale("vi", "VN"))
        val lastDay = (end.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) }
        return AiInput(
            owner = owner, mode = "week", body = text,
            range = "${dateFormat.format(start.time)} – ${dateFormat.format(lastDay.time)}",
            counts = "${diaries.size} ngày viết · ${activities.size} hoạt động · $moments khoảnh khắc",
            moods = diaries.mapNotNull { it.mood?.takeIf(String::isNotBlank) }
                .groupingBy { it }.eachCount().entries.joinToString(" · ") { "${it.key}: ${it.value} ngày" },
            sourceSummary = diaries.take(7).joinToString("\n") { "• ${it.title}" }
                .ifBlank { activities.take(7).joinToString("\n") { "• ${it.title}" } }
        )
    }
}
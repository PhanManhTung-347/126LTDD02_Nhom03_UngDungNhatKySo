package com.example.nhom03_nhatkyso.feature.user.profile

import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ProfileMoodCount(val name: String, val count: Int)
data class ProfileCategoryCount(val name: String, val count: Int)

data class ProfileOverview(
    val diaryDays: Int,
    val moments: Int,
    val finishedActivities: Int,
    val totalDurationMillis: Long,
    val currentStreak: Int,
    val longestStreak: Int,
    val favoriteMoments: Int,
    val locatedMoments: Int,
    val diaryPhotos: Int,
    val firstRecordedAt: Long?,
    val diaryMoods: List<ProfileMoodCount>,
    val momentMoods: List<ProfileMoodCount>,
    val categories: List<ProfileCategoryCount>
)

object ProfileOverviewCalculator {
    val moodNames = listOf("Vui vẻ", "Bình yên", "Hào hứng", "Mệt mỏi", "Buồn", "Lo lắng", "Chưa chọn / khác")

    fun calculate(
        userId: String,
        diaries: List<DiaryEntry>,
        moments: List<MomentEntry>,
        activities: List<ActivityEntry>,
        now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): ProfileOverview {
        // Dữ liệu cũ có thể trùng ngày: chọn bản cập nhật mới nhất, không sửa/xóa dữ liệu gốc.
        val daily = diaries.filter { it.userId == userId && !it.isDeleted && !it.isDraft }
            .groupBy { localDay(it.createdAt, zone) }
            .mapValues { (_, entries) -> entries.maxWithOrNull(compareBy<DiaryEntry> { it.updatedAt }.thenBy { it.id })!! }
        val photos = moments.filter { it.userId == userId && !it.isDeleted }
        val done = activities.filter { it.userId == userId && !it.isDeleted && it.endedAt != null }
        val today = localDay(now, zone)
        val days = daily.keys.filter { it <= today }.sorted()
        var best = 0
        var run = 0
        var previous: Long? = null
        days.forEach { day ->
            run = if (previous != null && day == previous!! + 1) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        var streak = 0
        var cursor = when {
            today in daily -> today
            today - 1 in daily -> today - 1
            else -> Long.MIN_VALUE
        }
        while (cursor in daily) { streak++; cursor-- }
        val first = (daily.values.map { it.createdAt } + photos.map { it.createdAt } + done.map { it.startedAt })
            .minOrNull()
        val categories = done.groupingBy { it.category.trim().ifBlank { "Chưa phân loại" } }
            .eachCount().map { ProfileCategoryCount(it.key, it.value) }
            .sortedWith(compareByDescending<ProfileCategoryCount> { it.count }.thenBy { it.name })
        return ProfileOverview(
            diaryDays = daily.size,
            moments = photos.size,
            finishedActivities = done.size,
            // Cộng mili giây trước; chỉ đổi sang phút khi hiển thị để không mất phút lẻ của từng hoạt động.
            totalDurationMillis = done.sumOf { it.durationMillis.coerceAtLeast(0L) },
            currentStreak = streak,
            longestStreak = best,
            favoriteMoments = photos.count { it.isFavorite },
            locatedMoments = photos.count {
                val lat = it.latitude
                val lng = it.longitude
                lat != null && lng != null && lat.isFinite() && lng.isFinite() &&
                        lat in -90.0..90.0 && lng in -180.0..180.0
            },
            diaryPhotos = daily.values.sumOf { it.photoUris.filter(String::isNotBlank).distinct().size },
            firstRecordedAt = first,
            diaryMoods = countMoods(daily.values.map { it.mood }),
            momentMoods = countMoods(photos.map { it.mood }),
            categories = categories
        )
    }

    private fun countMoods(values: List<String?>): List<ProfileMoodCount> {
        val counts = values.groupingBy { canonicalMood(it) }.eachCount()
        return moodNames.map { ProfileMoodCount(it, counts[it] ?: 0) }
    }

    private fun canonicalMood(raw: String?): String = when (raw?.trim()?.lowercase(Locale("vi", "VN"))) {
        "vui", "vui vẻ" -> "Vui vẻ"
        "bình yên" -> "Bình yên"
        "hào hứng" -> "Hào hứng"
        "mệt mỏi" -> "Mệt mỏi"
        "buồn", "buồn bã" -> "Buồn"
        "lo lắng" -> "Lo lắng"
        else -> "Chưa chọn / khác"
    }

    /** Ngày lịch địa phương -> chỉ số ngày UTC. Không lấy chênh lệch hai mốc nửa đêm (tránh lỗi DST). */
    private fun localDay(timestamp: Long, zone: TimeZone): Long {
        val local = Calendar.getInstance(zone).apply { timeInMillis = timestamp }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis / 86_400_000L
    }
}
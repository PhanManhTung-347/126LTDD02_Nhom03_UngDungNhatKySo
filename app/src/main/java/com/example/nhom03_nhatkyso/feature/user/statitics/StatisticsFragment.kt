package com.example.nhom03_nhatkyso.feature.user.statistics

import com.example.nhom03_nhatkyso.feature.user.sharing.bindNotificationBell
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.asLiveData
import com.example.nhom03_nhatkyso.R
import androidx.appcompat.content.res.AppCompatResources
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserStatisticsBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import com.google.android.material.textview.MaterialTextView
import java.util.Calendar
import java.util.Locale

class StatisticsFragment : BaseBindingFragment<FragmentUserStatisticsBinding>(
    R.layout.fragment_user_statistics,
    FragmentUserStatisticsBinding::bind
) {
    private enum class Period { WEEK, MONTH }
    private data class Bucket(val start: Long, val end: Long, val label: String)

    private var period = Period.WEEK
    private var aiWeekCard: View? = null
    private var offset = 0 // 0 = hiện tại, -1 = kỳ trước
    private val currentUserId get() = appContainer().session?.id ?: "local"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        period = if (savedInstanceState?.getString("period") == Period.MONTH.name)
            Period.MONTH else Period.WEEK
        offset = savedInstanceState?.getInt("offset") ?: 0

        configureToolbar(binding.toolbar, "Thống kê", back = false, large = true, white = true)
        bindNotificationBell(binding.toolbar)

        binding.btnWeek.setOnClickListener {
            period = Period.WEEK; offset = 0; render()
        }
        binding.btnMonth.setOnClickListener {
            period = Period.MONTH; offset = 0; render()
        }
        binding.btnPrevious.setOnClickListener {
            offset -= 1; render()
        }
        binding.btnNext.setOnClickListener {
            if (offset < 0) { offset += 1; render() }
        }

        // Dữ liệu JSON hiện có được expose bằng StateFlow; không tạo bản sao số liệu.
        appContainer().diaryRepository.entries.asLiveData()
            .observe(viewLifecycleOwner) { render() }
        appContainer().activityRepository.entries.asLiveData()
            .observe(viewLifecycleOwner) { render() }
        appContainer().momentRepository.entries.asLiveData()
            .observe(viewLifecycleOwner) { render() }
        aiWeekCard = com.example.nhom03_nhatkyso.feature.user.ai.AiEntryPoints.week(
            this, binding.tvInsightTitle.parent as View, "Về thống kê"
        ) { selectedRange().first }
        render()
    }

    private fun render() {
        if (!isAdded || view == null) return
        aiWeekCard?.isVisible = period == Period.WEEK
        val (start, end) = selectedRange()
        val diaries = appContainer().diaryRepository.entries.value.filter {
            it.userId == currentUserId && !it.isDeleted && !it.isDraft &&
                    it.createdAt in start until end
        }
        val activities = appContainer().activityRepository.entries.value.filter {
            it.userId == currentUserId && !it.isDeleted && it.endedAt != null &&
                    it.startedAt in start until end
        }
        val moments = appContainer().momentRepository.entries.value.filter {
            it.userId == currentUserId && !it.isDeleted && it.createdAt in start until end
        }
        val daysInRange = dayCount(start, end)
        val activeDays = (
                diaries.map { dayKey(it.createdAt) } +
                        activities.map { dayKey(it.startedAt) } +
                        moments.map { dayKey(it.createdAt) }
                ).toSet().size
        val totalMillis = activities.sumOf { it.durationMillis.coerceAtLeast(0L) }

        binding.btnWeek.isSelected = period == Period.WEEK
        binding.btnMonth.isSelected = period == Period.MONTH
        binding.btnNext.isEnabled = offset < 0
        binding.btnNext.alpha = if (offset < 0) 1f else 0.35f
        val endDay = Calendar.getInstance().apply { timeInMillis = end; add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        binding.tvRange.text = if (period == Period.WEEK) {
            "${DateUtils.format(start, "dd/MM")} – ${DateUtils.format(endDay, "dd/MM/yyyy")}"
        } else {
            DateUtils.format(start, "'Tháng' M, yyyy")
        }
        binding.tvHeroPeriod.text = if (period == Period.WEEK) "TUẦN CỦA BẠN" else "THÁNG CỦA BẠN"
        binding.tvHeroDuration.text = formatDuration(totalMillis)
        binding.tvHeroCaption.text = if (activities.isEmpty())
            "Bắt đầu một hoạt động để thấy hành trình của bạn ở đây."
        else "${activities.size} hoạt động đã hoàn thành · ${moments.size} khoảnh khắc"
        binding.tvActivityValue.text = activities.size.toString()
        binding.tvDayValue.text = "$activeDays/$daysInRange"
        binding.tvMomentValue.text = moments.size.toString()
        binding.tvChartCaption.text = if (period == Period.WEEK)
            "Theo ngày bắt đầu hoạt động" else "Theo từng khoảng 7 ngày"

        val buckets = buildBuckets(start, end)
        val minutes = buckets.map { bucket ->
            activities.filter { it.startedAt in bucket.start until bucket.end }
                .sumOf { it.durationMillis.coerceAtLeast(0L) } / 60_000L
        }
        renderChart(buckets, minutes)
        renderMoods(diaries, moments)
        binding.tvInsightTitle.text = when {
            activities.isEmpty() -> "Bắt đầu ghi lại nhịp sống"
            period == Period.WEEK -> "Ngày nhiều năng lượng nhất"
            else -> "Khoảng năng động nhất"
        }
        binding.tvInsightBody.text = if (activities.isEmpty()) {
            "Các hoạt động hoàn thành sẽ xuất hiện trong biểu đồ này."
        } else {
            val strongest = buckets.indices.maxByOrNull { minutes[it] } ?: 0
            "${buckets[strongest].label} · ${formatDuration(minutes[strongest] * 60_000L)} hoạt động"
        }
    }

    private fun selectedRange(): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (period == Period.WEEK) {
            val daysFromMonday = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            cal.add(Calendar.DAY_OF_YEAR, -daysFromMonday)
            cal.add(Calendar.WEEK_OF_YEAR, offset)
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, offset)
        }
        val start = cal.timeInMillis
        cal.add(if (period == Period.WEEK) Calendar.WEEK_OF_YEAR else Calendar.MONTH, 1)
        return start to cal.timeInMillis
    }

    private fun buildBuckets(start: Long, end: Long): List<Bucket> {
        val cursor = Calendar.getInstance().apply { timeInMillis = start }
        val result = mutableListOf<Bucket>()
        if (period == Period.WEEK) {
            val labels = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
            repeat(7) { index ->
                val from = cursor.timeInMillis
                cursor.add(Calendar.DAY_OF_YEAR, 1)
                result += Bucket(from, cursor.timeInMillis, labels[index])
            }
        } else {
            while (cursor.timeInMillis < end) {
                val from = cursor.timeInMillis
                val first = cursor.get(Calendar.DAY_OF_MONTH)
                cursor.add(Calendar.DAY_OF_YEAR, 7)
                val until = minOf(cursor.timeInMillis, end)
                val last = Calendar.getInstance().apply {
                    timeInMillis = until; add(Calendar.DAY_OF_YEAR, -1)
                }.get(Calendar.DAY_OF_MONTH)
                result += Bucket(from, until, "$first–$last")
            }
        }
        return result
    }

    private fun renderChart(buckets: List<Bucket>, minutes: List<Long>) {
        val colors = listOf(R.color.nks_accent, R.color.nks_stats_coral,
            R.color.nks_stats_indigo, R.color.nks_stats_purple, R.color.nks_accent)
        val max = (minutes.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val highlighted = minutes.indices.maxByOrNull { minutes[it] } ?: -1
        binding.chartContainer.removeAllViews()
        buckets.forEachIndexed { index, bucket ->
            val column = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }
            val number = label(minutes[index])
            val valueText = statText(number, 11, R.color.nks_secondary).apply {
                gravity = Gravity.CENTER; maxLines = 1
            }
            column.addView(valueText, LinearLayout.LayoutParams(-1, dp(20)))
            val barSpace = android.widget.FrameLayout(requireContext())
            column.addView(barSpace, LinearLayout.LayoutParams(-1, dp(132)))
            val height = if (minutes[index] == 0L) dp(5) else
                (dp(18) + (dp(108) * minutes[index] / max).toInt())
            val bar = View(requireContext()).apply {
                background = rounded(
                    if (index == highlighted && minutes[index] > 0L) R.color.nks_stats_coral
                    else colors[index % colors.size], 9
                )
                contentDescription = "${bucket.label}: ${label(minutes[index])}"
            }
            barSpace.addView(bar, android.widget.FrameLayout.LayoutParams(
                dp(if (period == Period.WEEK) 26 else 34), height,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ))
            column.addView(statText(bucket.label, 12, R.color.nks_secondary).apply {
                gravity = Gravity.CENTER; maxLines = 1
            }, LinearLayout.LayoutParams(-1, dp(25)))
            binding.chartContainer.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
        }
        binding.tvChartEmpty.isVisible = minutes.all { it == 0L }
    }

    private fun renderMoods(diaries: List<DiaryEntry>, moments: List<MomentEntry>) {
        val occurrences = (diaries.mapNotNull { it.mood?.takeIf(String::isNotBlank) } +
                moments.mapNotNull { it.mood.takeIf(String::isNotBlank) })
        val counts = occurrences.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        binding.moodContainer.removeAllViews()
        binding.tvMoodEmpty.isVisible = counts.isEmpty()
        binding.tvMoodNote.text = "${occurrences.size} lần ghi cảm xúc từ nhật ký và khoảnh khắc"
        counts.take(4).forEachIndexed { index, (name, count) ->
            val color = MoodPalette.color(name)
            val percent = count * 100 / occurrences.size.coerceAtLeast(1)
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(4), 0, dp(10))
            }
            val title = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            title.addView(statText(name, 14, MoodPalette.color(name)).apply {
                val icon = AppCompatResources.getDrawable(requireContext(), MoodPalette.icon(name))
                icon?.setTint(ContextCompat.getColor(requireContext(), MoodPalette.color(name)))
                setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
                compoundDrawablePadding = dp(8)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            title.addView(statText("$percent%", 14, color))
            row.addView(title)
            val track = android.widget.FrameLayout(requireContext()).apply {
                background = rounded(R.color.nks_stats_track, 5)
            }
            row.addView(track, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(8) })
            // Dùng weight trong một LinearLayout để tỷ lệ không phụ thuộc chiều rộng thiết bị.
            val fill = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            track.addView(fill, android.widget.FrameLayout.LayoutParams(-1, -1))
            fill.addView(View(requireContext()).apply { background = rounded(color, 5) },
                LinearLayout.LayoutParams(0, -1, percent.toFloat()))
            fill.addView(View(requireContext()), LinearLayout.LayoutParams(0, -1, (100 - percent).toFloat()))
            binding.moodContainer.addView(row)
        }
    }

    private fun statText(value: String, size: Int, color: Int) =
        MaterialTextView(requireContext()).apply {
            text = value
            textSize = size.toFloat()
            typeface = androidx.core.content.res.ResourcesCompat.getFont(
                requireContext(), R.font.inter_semibold
            )
            setTextColor(ContextCompat.getColor(requireContext(), color))
            includeFontPadding = false
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(ContextCompat.getColor(requireContext(), color))
        cornerRadius = dp(radius).toFloat()
    }

    private fun dayKey(time: Long): String = DateUtils.format(time, "yyyy-MM-dd")

    private fun dayCount(start: Long, end: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = start }
        var total = 0
        while (cal.timeInMillis < end) { total++; cal.add(Calendar.DAY_OF_YEAR, 1) }
        return total
    }

    private fun label(minutes: Long): String = if (minutes == 0L) "0p" else
        String.format(Locale.forLanguageTag("vi-VN"), "%.1fh", minutes / 60.0)

    private fun formatDuration(millis: Long): String {
        val minutes = millis.coerceAtLeast(0L) / 60_000L
        return if (minutes < 60) "$minutes phút"
        else if (minutes % 60 == 0L) "${minutes / 60} giờ"
        else "${minutes / 60} giờ ${minutes % 60} phút"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("period", period.name)
        outState.putInt("offset", offset)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroyView() {
        aiWeekCard = null
        super.onDestroyView()
    }

}
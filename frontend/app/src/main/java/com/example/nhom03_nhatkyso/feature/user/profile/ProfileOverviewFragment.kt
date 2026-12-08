package com.example.nhom03_nhatkyso.feature.user.profile

import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserProfileOverviewBinding
import com.example.nhom03_nhatkyso.databinding.ViewProfileOverviewBarBinding
import com.example.nhom03_nhatkyso.databinding.ViewProfileOverviewMetricBinding
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

class ProfileOverviewFragment : BaseBindingFragment<FragmentUserProfileOverviewBinding>(
    R.layout.fragment_user_profile_overview, FragmentUserProfileOverviewBinding::bind
) {
    private val vm: ProfileOverviewViewModel by viewModels {
        val container = appContainer()
        viewModelFactory { ProfileOverviewViewModel(checkNotNull(container.session).id,
            container.diaryRepository, container.momentRepository, container.activityRepository) }
    }
    private var showMomentMoods = false
    private var current: ProfileOverview? = null
    private val numbers = NumberFormat.getIntegerInstance(Locale("vi", "VN"))

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        userSessionOrLogin() ?: return
        showMomentMoods = savedInstanceState?.getBoolean("overview.momentMoods") ?: false
        setupToolbar()
        binding.btnDiaryMoods.setOnClickListener { showMomentMoods = false; renderMoods() }
        binding.btnMomentMoods.setOnClickListener { showMomentMoods = true; renderMoods() }
        binding.btnActivities.setOnClickListener {
            if (rootNav().currentDestination?.id == R.id.profileOverviewFragment)
                rootNav().navigate(R.id.activityListFragment)
        }
        binding.btnMoments.setOnClickListener {
            if (rootNav().currentDestination?.id == R.id.profileOverviewFragment)
                rootNav().navigate(R.id.momentListFragment)
        }
        vm.overview.observe(viewLifecycleOwner) { data -> current = data; render(data) }
    }

    private fun setupToolbar() {
        configureToolbar(binding.toolbar, "Tổng quan cá nhân", action = R.drawable.ic_nks_notice_info,
            actionDescription = "Cách tính thống kê") {
            showNksDialog("Dữ liệu được tính thế nào?",
                "• Toàn bộ dữ liệu của tài khoản hiện tại, không giới hạn tuần hoặc tháng.\n\n" +
                        "• Ngày nhật ký: mỗi ngày có nhật ký đã lưu tính một lần, kể cả nhật ký được tạo khi lưu hoạt động hoặc khoảnh khắc. Không khẳng định đây là số ngày tự gõ nội dung.\n\n" +
                        "• Hoạt động: chỉ tính bản đã kết thúc, chưa bị xóa. Thời gian là thời lượng hoạt động đã lưu, không tính thời gian tạm dừng.\n\n" +
                        "• Cảm xúc: xem riêng theo ngày nhật ký hoặc theo khoảnh khắc. Bản nháp và dữ liệu đã xóa không được tính.\n\n" +
                        "• Nếu dữ liệu cũ trùng ngày nhật ký, dùng bản cập nhật mới nhất trong ngày.\n\n" +
                        "• Chuỗi ngày theo múi giờ thiết bị; ngày tương lai không kéo dài chuỗi. " +
                        "Ảnh nhật ký là số tệp đính kèm, không phải số khoảnh khắc.")
        }
    }

    private fun render(data: ProfileOverview) {
        binding.tvLoading.isVisible = false
        binding.tvDiaryDays.text = number(data.diaryDays)
        binding.tvSince.text = data.firstRecordedAt?.let {
            "Dấu ấn đầu tiên · ${DateUtils.format(it, "dd/MM/yyyy")}"
        } ?: "Một câu chuyện mới đang chờ bạn bắt đầu."
        metric(binding.statMoments, number(data.moments), "Khoảnh khắc", R.color.nks_cat_violet)
        metric(binding.statActivities, number(data.finishedActivities), "Hoạt động đã lưu", R.color.nks_cat_teal)
        metric(binding.statDuration, duration(data.totalDurationMillis), "Thời gian hoạt động", R.color.nks_pf_amber)
        metric(binding.statPhotos, number(data.diaryPhotos), "Ảnh đính kèm nhật ký", R.color.nks_pf_red)
        metric(binding.statCurrentStreak, "${number(data.currentStreak)} ngày", "Chuỗi hiện tại", R.color.nks_cat_teal)
        metric(binding.statLongestStreak, "${number(data.longestStreak)} ngày", "Chuỗi dài nhất", R.color.nks_cat_violet)
        binding.statCurrentStreak.root.setBackgroundResource(R.drawable.bg_nks_pf_teal)
        binding.statLongestStreak.root.setBackgroundResource(R.drawable.bg_nks_pf_violet)
        binding.statCurrentStreak.tvValue.textSize = 22f
        binding.statLongestStreak.tvValue.textSize = 22f
        binding.tvMomentDetails.text = "${number(data.favoriteMoments)} khoảnh khắc yêu thích\n" +
                "${number(data.locatedMoments)} khoảnh khắc có tọa độ hợp lệ"
        renderMoods()
        binding.categoryContainer.removeAllViews()
        val total = data.finishedActivities
        data.categories.take(5).forEach { category ->
            addBar(binding.categoryContainer, category.name, category.count, total,
                R.drawable.ic_nks_notice_check, R.color.nks_cat_teal)
        }
        val remaining = data.categories.drop(5)
        binding.tvCategoryNote.text = when {
            total == 0 -> "Chưa có hoạt động đã kết thúc. Bắt đầu một hoạt động để lưu thêm dấu ấn."
            remaining.isNotEmpty() -> "Hiển thị 5 nhóm nhiều hoạt động nhất. Còn ${number(remaining.sumOf { it.count })} hoạt động trong ${remaining.size} nhóm khác."
            else -> "Phân bố theo số hoạt động đã kết thúc; không tính hoạt động đang ghi hoặc đã hủy."
        }
    }

    private fun renderMoods() {
        val data = current ?: return
        select(binding.btnDiaryMoods, !showMomentMoods)
        select(binding.btnMomentMoods, showMomentMoods)
        val values = if (showMomentMoods) data.momentMoods else data.diaryMoods
        val total = values.sumOf { it.count }
        binding.tvMoodSummary.text = if (total == 0) "Chưa có dữ liệu cảm xúc ở nguồn này"
        else if (showMomentMoods) "${number(total)} khoảnh khắc · toàn bộ thời gian"
        else "${number(total)} ngày nhật ký · toàn bộ thời gian"
        binding.moodContainer.removeAllViews()
        values.forEach { item ->
            val unknown = item.name == "Chưa chọn / khác"
            addBar(binding.moodContainer, item.name, item.count, total,
                if (unknown) R.drawable.ic_nks_notice_info else MoodPalette.icon(item.name),
                if (unknown) R.color.nks_pf_secondary else MoodPalette.color(item.name))
        }
        binding.tvMoodNote.text = if (showMomentMoods)
            "Mỗi khoảnh khắc tính một lần. Tỷ lệ bao gồm nhóm chưa chọn/khác, làm tròn đến một chữ số thập phân."
        else "Mỗi ngày nhật ký tính một lần theo bản cập nhật mới nhất. Tỷ lệ bao gồm nhóm chưa chọn/khác; không cộng thêm cảm xúc khoảnh khắc."
    }

    private fun addBar(parent: LinearLayout, name: String, count: Int, total: Int, icon: Int, colorRes: Int) {
        val row = ViewProfileOverviewBarBinding.inflate(layoutInflater, parent, false)
        val color = ContextCompat.getColor(requireContext(), colorRes)
        val ratio = if (total == 0) 0.0 else count.toDouble() / total
        row.imgIcon.setImageResource(icon)
        row.imgIcon.imageTintList = ColorStateList.valueOf(color)
        row.tvName.text = name
        row.tvCount.text = "${number(count)} · ${String.format(Locale("vi", "VN"), "%.1f", ratio * 100)}%"
        row.progress.progressTintList = ColorStateList.valueOf(color)
        row.progress.progressBackgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(requireContext(), R.color.nks_pf_line))
        row.progress.progress = (ratio * 1000).roundToInt()
        row.progress.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        parent.addView(row.root)
    }

    private fun select(button: MaterialButton, selected: Boolean) {
        button.isSelected = selected
        button.contentDescription = "${button.text}, ${if (selected) "đang chọn" else "chưa chọn"}"
        button.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
            if (selected) R.color.nks_pf_ink else R.color.nks_pf_background))
        button.setTextColor(ContextCompat.getColor(requireContext(),
            if (selected) R.color.nks_white else R.color.nks_pf_secondary))
    }

    private fun metric(ui: ViewProfileOverviewMetricBinding, value: String, label: String, color: Int) {
        ui.tvValue.text = value
        ui.tvLabel.text = label
        ui.tvValue.setTextColor(ContextCompat.getColor(requireContext(), color))
    }

    private fun number(value: Int) = numbers.format(value)
    private fun duration(millis: Long): String {
        val minutes = millis / 60_000L
        return when {
            millis == 0L -> "0 phút"
            minutes == 0L -> "< 1 phút"
            minutes < 60 -> "${numbers.format(minutes)} phút"
            else -> "${numbers.format(minutes / 60)} giờ ${minutes % 60}p"
        }
    }

    override fun onResume() {
        super.onResume()
        if (view != null && appContainer().session != null) setupToolbar()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("overview.momentMoods", showMomentMoods)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        current = null
        super.onDestroyView()
    }
}
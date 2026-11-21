package com.example.nhom03_nhatkyso.feature.user.diary

import com.example.nhom03_nhatkyso.feature.user.sharing.bindNotificationBell
import com.example.nhom03_nhatkyso.feature.user.sharing.SharingPage
import com.example.nhom03_nhatkyso.feature.user.sharing.openSharing
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserDiaryListBinding
import com.example.nhom03_nhatkyso.databinding.ViewCommonListItemBinding
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.google.android.material.textview.MaterialTextView
import java.util.Calendar
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
class DiaryListFragment : BaseBindingFragment<FragmentUserDiaryListBinding>(R.layout.fragment_user_diary_list, FragmentUserDiaryListBinding::bind) {

    private val vm: DiaryViewModel by viewModels { viewModelFactory { DiaryViewModel(appContainer().diaryRepository) } }
    private var selectedDay = System.currentTimeMillis()
    private val month = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }
    private var entries: List<DiaryEntry> = emptyList()
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selectedDay = savedInstanceState?.getLong("selectedDay")
            ?: System.currentTimeMillis()
        month.timeInMillis = savedInstanceState?.getLong("month")
            ?: selectedDay
        month.set(Calendar.DAY_OF_MONTH, 1)
        configureToolbar(binding.toolbar, getString(R.string.diary), back = false, large = true, white = true,
            action = R.drawable.ic_nks_plus, actionDescription = getString(R.string.add)) {
            rootNav().navigate(R.id.diaryFormFragment, bundleOf("day" to selectedDay))
        }
        bindNotificationBell(binding.toolbar)
        binding.btnReceivedShares.setOnClickListener { openSharing(SharingPage.RECEIVED) }
        binding.btnDiaryTab.isSelected = true
        binding.btnMomentTab.setOnClickListener {
            rootNav().navigate(R.id.momentListFragment)
        }
        binding.btnPreviousMonth.setOnClickListener {
            month.add(Calendar.MONTH, -1)
            selectedDay = month.timeInMillis
            renderCalendar()
            renderEntries()
        }
        binding.btnNextMonth.setOnClickListener {
            month.add(Calendar.MONTH, 1)
            selectedDay = month.timeInMillis
            renderCalendar()
            renderEntries()
        }
        binding.btnTimeline.setOnClickListener {
            val items = entries
                .filter { DateUtils.sameDay(it.createdAt, selectedDay) }
                .sortedBy { it.createdAt }
            showMessage(
                "Dòng thời gian · ${DateUtils.format(selectedDay, "dd/MM/yyyy")}",
                items.joinToString("\n\n") { it.title }
                    .ifBlank { "Ngày này chưa có nhật ký." }
            )
        }
        vm.entries.observe(viewLifecycleOwner) { all ->
            val userId = appContainer().session?.id ?: "local"
            entries = all.filter {
                it.userId == userId && !it.isDeleted && !it.isDraft
            }
            renderCalendar()
            renderEntries()
        }
    }
    private fun renderCalendar() {
        binding.tvMonth.text = DateUtils.format(month.timeInMillis, "'Tháng' M, yyyy")
        val grid = binding.calendarGrid
        grid.removeAllViews()
        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { col, label ->
            grid.addView(cell(label, 0, col, 40, false, true))
        }
        val first = month.clone() as Calendar
        first.set(Calendar.DAY_OF_MONTH, 1)
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val count = ((offset + first.getActualMaximum(Calendar.DAY_OF_MONTH) + 6) / 7) * 7
        first.add(Calendar.DAY_OF_MONTH, -offset)
        repeat(count) { i ->
            val date = first.timeInMillis
            val selected = DateUtils.sameDay(date, selectedDay)
            val muted = first.get(Calendar.MONTH) != month.get(Calendar.MONTH)
            val v = cell(first.get(Calendar.DAY_OF_MONTH).toString(), i / 7 + 1, i % 7, 56, selected, muted)
            v.contentDescription = DateUtils.format(date, "EEEE, dd/MM/yyyy")
            v.setOnClickListener {
                selectedDay = date
                month.timeInMillis = date
                month.set(Calendar.DAY_OF_MONTH, 1)
                renderCalendar()
                renderEntries()
            }
            grid.addView(v)
            first.add(Calendar.DAY_OF_MONTH, 1)
        }
    }
    private fun cell(label: String, row: Int, col: Int, cellHeight: Int, selected: Boolean, muted: Boolean) =
        MaterialTextView(requireContext()).apply {
            id = View.generateViewId()
            text = label
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextAppearance(if (row == 0) R.style.TextAppearance_Nks_Caption else R.style.TextAppearance_Nks_Label)
            setTextColor(ContextCompat.getColor(requireContext(), if (selected) R.color.nks_white else if (muted) R.color.nks_secondary else R.color.nks_ink))
            if (selected) background = android.graphics.drawable.InsetDrawable(
                ContextCompat.getDrawable(requireContext(), R.drawable.bg_nks_navy), 0, dp(4), 0, dp(4))
            layoutParams = GridLayout.LayoutParams(GridLayout.spec(row), GridLayout.spec(col, 1f)).apply {
                width = 0; this.height = dp(cellHeight)
            }
            if (row > 0) { isClickable = true; isFocusable = true; isSelected = selected }
        }
    private fun renderEntries() {
        binding.tvSelectedDate.text =
            DateUtils.format(selectedDay, "EEEE, dd 'tháng' M")
        binding.entryContainer.removeAllViews()

        val selectedEntries = entries
            .filter { DateUtils.sameDay(it.createdAt, selectedDay) }
            .sortedByDescending { it.updatedAt }

        if (selectedEntries.isEmpty()) {
            val box = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                setBackgroundResource(R.drawable.bg_nks_card_line)
            }
            val title = MaterialTextView(requireContext()).apply {
                text = "Nhật ký hôm nay vẫn trống"
                setTextAppearance(R.style.TextAppearance_Nks_Heading)
            }
            val subtitle = MaterialTextView(requireContext()).apply {
                text = "Viết vài dòng về hôm nay."
                setTextAppearance(R.style.TextAppearance_Nks_Body)
                setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.nks_secondary)
                )
            }
            val button = MaterialButton(requireContext()).apply {
                text = "Viết nhật ký"
                setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.nks_white)
                )
                backgroundTintList = ContextCompat.getColorStateList(
                    requireContext(), R.color.nks_navy
                )
                cornerRadius = dp(12)
                setOnClickListener {
                    rootNav().navigate(
                        R.id.diaryFormFragment,
                        bundleOf("day" to selectedDay)
                    )
                }
            }

            box.addView(title)
            box.addView(subtitle)
            box.addView(
                button,
                LinearLayout.LayoutParams(-1, dp(52)).apply {
                    topMargin = dp(12)
                }
            )
            binding.entryContainer.addView(box)
        }

        selectedEntries.forEach { entry ->
            val item = ViewCommonListItemBinding.inflate(
                layoutInflater,
                binding.entryContainer,
                false
            )
            item.tvTitle.text = entry.title
            item.tvSubtitle.text = listOfNotNull(
                entry.mood,
                entry.photoUris.takeIf { it.isNotEmpty() }
                    ?.let { "${it.size} ảnh" }
            ).joinToString(" · ")
            item.root.setBackgroundResource(R.drawable.bg_nks_card_line)
            item.root.layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(12)
            }
            item.root.setOnClickListener {
                rootNav().navigate(
                    R.id.diaryDetailFragment,
                    bundleOf("entryId" to entry.id)
                )
            }
            binding.entryContainer.addView(item.root)
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("selectedDay", selectedDay); outState.putLong("month", month.timeInMillis)
        super.onSaveInstanceState(outState)
    }
}

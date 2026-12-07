package com.example.nhom03_nhatkyso.feature.user.diary

import com.example.nhom03_nhatkyso.feature.user.diary.viewmodel.DiarySyncViewModel

import com.example.nhom03_nhatkyso.feature.user.diary.viewmodel.DiaryViewModel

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
import com.example.nhom03_nhatkyso.databinding.ViewDiaryListHeaderBinding
import com.example.nhom03_nhatkyso.databinding.ViewDiaryListFooterBinding
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.feature.user.diary.adapter.DiaryEntryAdapter
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.view.ViewGroup
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.google.android.material.textview.MaterialTextView
import java.util.Calendar
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.example.nhom03_nhatkyso.data.local.room.entity.SyncOutboxEntity
class DiaryListFragment : BaseBindingFragment<FragmentUserDiaryListBinding>(R.layout.fragment_user_diary_list, FragmentUserDiaryListBinding::bind) {

    private val vm: DiaryViewModel by viewModels { viewModelFactory { DiaryViewModel(appContainer().diaryRepository) } }
    private val syncVm: DiarySyncViewModel by viewModels {
        viewModelFactory { DiarySyncViewModel(appContainer().diarySyncRepository) }
    }
    private var headerBinding: ViewDiaryListHeaderBinding? = null
    private val header get() = checkNotNull(headerBinding)
    private var footerBinding: ViewDiaryListFooterBinding? = null
    private val footer get() = checkNotNull(footerBinding)
    private var entryAdapter: DiaryEntryAdapter? = null

    private var selectedDay = System.currentTimeMillis()
    private val month = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }
    private var entries: List<DiaryEntry> = emptyList()
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.diaryList.layoutManager = LinearLayoutManager(requireContext())
        headerBinding = ViewDiaryListHeaderBinding.inflate(layoutInflater, binding.diaryList, false)
        footerBinding = ViewDiaryListFooterBinding.inflate(layoutInflater, binding.diaryList, false)
        val diaries = DiaryEntryAdapter { id ->
            rootNav().navigate(R.id.diaryDetailFragment, bundleOf("entryId" to id))
        }
        entryAdapter = diaries
        binding.diaryList.adapter = ConcatAdapter(
            FixedRowAdapter(header.root), diaries, FixedRowAdapter(footer.root)
        )

        val syncOwner = appContainer().session?.takeIf { it.role == UserRole.USER && !it.isLocal }?.id
        header.btnSyncDiaries.isVisible = syncOwner != null
        header.btnSyncDiaries.setOnClickListener { syncOwner?.let(syncVm::synchronize) }
        header.btnEnrollExisting.isVisible = syncOwner != null
        header.btnEnrollExisting.setOnClickListener {
            if (syncOwner != null) MaterialAlertDialogBuilder(requireContext())
                .setTitle("Đưa dữ liệu đã lưu vào hàng đợi?")
                .setMessage("Thao tác áp dụng cho dữ liệu của tài khoản này trên máy. Xử lý xung đột nếu máy chủ đã có bản khác.")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Đưa vào hàng đợi") { _, _ -> syncVm.enrollExisting(syncOwner) }.show()
        }
        header.btnSyncProblems.isVisible = syncOwner != null
        header.btnSyncProblems.setOnClickListener { syncOwner?.let(syncVm::loadBlocked) }
        syncVm.busy.observe(viewLifecycleOwner) {
            header.btnSyncDiaries.isEnabled = !it
            header.btnSyncProblems.isEnabled = !it
            header.btnEnrollExisting.isEnabled = !it
        }
        syncVm.blocked.observe(viewLifecycleOwner) { rows ->
            if (rows != null && syncOwner != null) {
                syncVm.consumeBlocked()
                showSyncProblems(syncOwner, rows)
            }
        }
        syncVm.notice.observe(viewLifecycleOwner) { notice ->
            if (notice != null) {
                syncVm.consumeNotice()
                showMessage(notice.title, notice.message)
            }
        }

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
        header.btnReceivedShares.setOnClickListener { openSharing(SharingPage.RECEIVED) }
        header.btnDiaryTab.isSelected = true
        header.btnMomentTab.setOnClickListener {
            rootNav().navigate(R.id.momentListFragment)
        }
        header.btnPreviousMonth.setOnClickListener {
            month.add(Calendar.MONTH, -1)
            selectedDay = month.timeInMillis
            renderCalendar()
            renderEntries()
        }
        header.btnNextMonth.setOnClickListener {
            month.add(Calendar.MONTH, 1)
            selectedDay = month.timeInMillis
            renderCalendar()
            renderEntries()
        }
        footer.btnTimeline.setOnClickListener {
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
    private fun showSyncProblems(owner: String, entries: List<SyncOutboxEntity>) {
        if (entries.isEmpty()) {
            showMessage("Hàng đợi đồng bộ", "Không có mục bị chặn cần xử lý.")
            return
        }
        val labels = entries.map { row ->
            val title = org.json.JSONObject(row.payload).optJSONObject("data")
                ?.let { it.optString("title").ifBlank { it.optString("name") } }
                .orEmpty().ifBlank { row.remoteId.take(8) }
            "${row.kind} · $title"
        }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext()).setTitle("Mục cần xử lý")
            .setItems(labels) { _, index ->
                val row = entries[index]
                val code = row.problem.orEmpty().substringBefore(':')
                val dialog = MaterialAlertDialogBuilder(requireContext())
                    .setTitle(labels[index])
                    .setMessage((row.problem ?: "Thao tác bị chặn.") + "\n\n" +
                        if (code == "duplicate_day") "Sao chép nội dung cần giữ trước. Chọn bản máy chủ sẽ bỏ bản trùng trên máy."
                        else "Nếu giữ bản máy, thay đổi sẽ được gửi lại khi bạn bấm Đồng bộ.")
                    .setNegativeButton("Để sau", null)
                if (code != "duplicate_day") {
                    dialog.setPositiveButton("Giữ máy và thử lại") { _, _ -> syncVm.resolve(owner, row, "local") }
                }
                if (code == "stale_version" || code == "duplicate_day") {
                    dialog.setNeutralButton("Dùng bản máy chủ") { _, _ -> syncVm.resolve(owner, row, "server") }
                }
                dialog.show()
            }.setNegativeButton("Đóng", null).show()
    }

    private fun renderCalendar() {
        header.tvMonth.text = DateUtils.format(month.timeInMillis, "'Tháng' M, yyyy")
        val grid = header.calendarGrid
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
        header.tvSelectedDate.text =
            DateUtils.format(selectedDay, "EEEE, dd 'tháng' M")
        footer.entryContainer.removeAllViews()

        val selectedEntries = entries
            .filter { DateUtils.sameDay(it.createdAt, selectedDay) }
            .sortedByDescending { it.updatedAt }

        entryAdapter?.submitList(selectedEntries)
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
            footer.entryContainer.addView(box)
        }

    }

    private class FixedRowAdapter(private val row: View) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 1
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val container = android.widget.FrameLayout(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(-1, -2)
            }
            return object : RecyclerView.ViewHolder(container) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val container = holder.itemView as android.widget.FrameLayout
            if (row.parent === container) return
            (row.parent as? ViewGroup)?.removeView(row)
            container.addView(row, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
    }

    override fun onDestroyView() {
        binding.diaryList.adapter = null
        entryAdapter = null
        headerBinding = null
        footerBinding = null
        super.onDestroyView()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("selectedDay", selectedDay); outState.putLong("month", month.timeInMillis)
        super.onSaveInstanceState(outState)
    }
}

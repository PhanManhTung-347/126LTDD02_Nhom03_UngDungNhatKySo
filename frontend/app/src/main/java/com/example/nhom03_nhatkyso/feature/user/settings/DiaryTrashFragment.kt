package com.example.nhom03_nhatkyso.feature.user.settings

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserDiaryTrashBinding
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class DiaryTrashFragment : BaseBindingFragment<FragmentUserDiaryTrashBinding>(
    R.layout.fragment_user_diary_trash, FragmentUserDiaryTrashBinding::bind
) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Thùng rác")
        appContainer().diaryRepository.entries.asLiveData().observe(viewLifecycleOwner) { all ->
            val userId = appContainer().session?.id ?: return@observe
            val deleted = all.filter { it.userId == userId && it.isDeleted }
                .sortedByDescending { it.updatedAt }
            binding.tvEmpty.visibility = if (deleted.isEmpty()) View.VISIBLE else View.GONE
            binding.trashList.removeAllViews()
            deleted.forEach { entry -> binding.trashList.addView(createCard(entry)) }
        }
    }

    private fun createCard(entry: DiaryEntry): View {
        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundResource(R.drawable.bg_nks_card_line)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        card.addView(TextView(requireContext()).apply {
            text = entry.title.ifBlank { "Nhật ký không có tiêu đề" }
            setTextAppearance(R.style.TextAppearance_Nks_Label)
        })
        card.addView(TextView(requireContext()).apply {
            text = "Ngày ${DateUtils.format(entry.createdAt, "dd/MM/yyyy")} · Đã xóa"
            setTextAppearance(R.style.TextAppearance_Nks_Caption)
            setPadding(0, dp(4), 0, dp(8))
        })
        card.addView(MaterialButton(requireContext()).apply {
            text = "Khôi phục nhật ký"
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.nks_navy))
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.nks_soft))
            setOnClickListener { restore(entry) }
        })
        return card
    }

    private fun restore(entry: DiaryEntry) {
        val repository = appContainer().diaryRepository
        if (repository.entries.value.any { it.userId == entry.userId && !it.isDeleted &&
                    DateUtils.sameDay(it.createdAt, entry.createdAt) }) {
            showNksDialog("Ngày đã có nhật ký", "Mỗi ngày chỉ có một nhật ký. Hãy kiểm tra nhật ký cùng ngày trước khi khôi phục.", NksDialogTone.WARNING)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                repository.saveDiary(entry.copy(isDeleted = false, updatedAt = System.currentTimeMillis()))
                showNksDialog("Đã khôi phục", "Nhật ký đã trở lại danh sách của bạn.", NksDialogTone.SUCCESS)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                showNksDialog("Chưa khôi phục được", error.message ?: "Vui lòng thử lại.", NksDialogTone.WARNING)
            }
        }
    }
}
package com.example.nhom03_nhatkyso.feature.user.diary

import com.example.nhom03_nhatkyso.feature.user.diary.viewmodel.DiaryViewModel

import com.example.nhom03_nhatkyso.feature.user.activity.addActivitySummary
import com.example.nhom03_nhatkyso.feature.user.activity.displayCategory
import com.example.nhom03_nhatkyso.feature.user.activity.openActivityDetails
import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import com.example.nhom03_nhatkyso.feature.user.sharing.bindSharingEntry
import com.example.nhom03_nhatkyso.feature.user.sharing.installSharingEngagement
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.example.nhom03_nhatkyso.core.validation.ImageValidation
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.asLiveData
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.DialogDeleteDiaryBinding
import com.example.nhom03_nhatkyso.databinding.FragmentUserDiaryDetailBinding
import com.example.nhom03_nhatkyso.databinding.ViewCommonListItemBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import com.example.nhom03_nhatkyso.feature.user.tracking.ActivityViewModel

class DiaryDetailFragment : BaseBindingFragment<FragmentUserDiaryDetailBinding>(
    R.layout.fragment_user_diary_detail,
    FragmentUserDiaryDetailBinding::bind
) {
    private val diaryVm: DiaryViewModel by viewModels {
        viewModelFactory {
            DiaryViewModel(appContainer().diaryRepository)
        }
    }

    private val activityVm: ActivityViewModel by viewModels {
        viewModelFactory {
            ActivityViewModel(
                appContainer().activityRepository,
                appContainer().diaryRepository,
                appContainer().activityLocationRepository
            )
        }
    }

    private var currentEntry: DiaryEntry? = null
    private var deleteDialog: Dialog? = null
    private var isDeleting = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val entryId = arguments?.getString("entryId")
        val sharedRef = entryId?.let { SharedRef(SharedKind.DIARY, it) }
        bindSharingEntry(binding.shareEntry, sharedRef)
        sharedRef?.let { installSharingEngagement(binding.sharingEngagement, it, ownerOnly = true) }
        val userId = appContainer().session?.id ?: "local"

        configureToolbar(
            bar = binding.toolbar,
            title = "Chi tiết nhật ký",
            action = R.drawable.ic_nks_delete,
            actionDescription = "Xóa nhật ký",
            onAction = {
                currentEntry?.let { entry ->
                    showDeleteConfirmation(entry, userId)
                }
            }
        )

        binding.btnEdit.setOnClickListener {
            val entry = currentEntry ?: return@setOnClickListener

            rootNav().navigate(
                R.id.diaryFormFragment,
                bundleOf("entryId" to entry.id)
            )
        }

        binding.btnAddMoment.setOnClickListener {
            currentEntry?.let { rootNav().navigate(R.id.momentFormFragment, bundleOf("day" to it.createdAt)) }
        }

        diaryVm.entries.observe(viewLifecycleOwner) { entries ->
            val entry = entries.firstOrNull {
                it.id == entryId &&
                        it.userId == userId &&
                        !it.isDeleted &&
                        !it.isDraft
            }

            if (entry == null) {
                currentEntry = null

                if (!isDeleting) {
                    showMessage(
                        "Không tìm thấy nhật ký",
                        "Nhật ký có thể đã bị xóa hoặc không còn tồn tại."
                    ) {
                        findNavController().popBackStack()
                    }
                }
                return@observe
            }

            currentEntry = entry
            renderEntry(entry)
            renderActivities(appContainer().activityRepository.entries.value, entry, userId)
            renderMoments(appContainer().momentRepository.entries.value, entry, userId)
        }

        activityVm.entries.observe(viewLifecycleOwner) { activities ->
            val entry = currentEntry ?: return@observe
            renderActivities(activities, entry, userId)
        }

        appContainer().momentRepository.entries.asLiveData().observe(viewLifecycleOwner) { moments ->
            currentEntry?.let { renderMoments(moments, it, userId) }
        }

        diaryVm.busy.observe(viewLifecycleOwner) { busy ->
            binding.btnEdit.isEnabled = !busy
        }

        diaryVm.error.observe(viewLifecycleOwner) { error ->
            if (!error.isNullOrBlank() && isDeleting) {
                isDeleting = false
                deleteDialog?.dismiss()
                deleteDialog = null

                showMessage("Chưa xóa được nhật ký", error)
                diaryVm.clearError()
            }
        }

        diaryVm.deleted.observe(viewLifecycleOwner) { deleted ->
            if (deleted) {
                diaryVm.consumeDeleted()
                deleteDialog?.dismiss()
                deleteDialog = null
                findNavController().popBackStack()
            }
        }
    }

    private fun renderActivities(activities: List<ActivityEntry>, entry: DiaryEntry, userId: String) {
        val sameDay = activities.filter {
            it.userId == userId && !it.isDeleted && it.endedAt != null &&
                    DateUtils.sameDay(it.startedAt, entry.createdAt)
        }.sortedBy { it.startedAt }
        binding.tvTimeline.isVisible = sameDay.isEmpty()
        binding.tvTimeline.text = "Chưa có hoạt động được ghi trong ngày này."
        binding.activityTimeline.removeAllViews()
        val categories = appContainer().categoryRepository.categories.value.filter { it.userId == userId }
        sameDay.forEach { activity ->
            val category = activity.displayCategory(categories)
            val range = "${DateUtils.format(activity.startedAt, "HH:mm")} – " +
                DateUtils.format(activity.endedAt ?: activity.startedAt, "HH:mm")
            val description = "$range · ${activity.durationMillis / 60_000} phút · ${category?.name ?: activity.category}"
            binding.activityTimeline.addActivitySummary(layoutInflater, activity, description, category) {
                openActivityDetails(activity.id)
            }
        }
    }

    private fun renderMoments(moments: List<MomentEntry>, entry: DiaryEntry, userId: String) {
        val sameDay = moments.filter {
            it.userId == userId && !it.isDeleted && DateUtils.sameDay(it.createdAt, entry.createdAt)
        }.sortedBy { it.createdAt }
        binding.tvMomentEmpty.isVisible = sameDay.isEmpty()
        binding.momentTimeline.removeAllViews()
        sameDay.forEach { moment ->
            val row = ViewCommonListItemBinding.inflate(layoutInflater, binding.momentTimeline, false)
            row.tvTitle.text = moment.title
            row.tvSubtitle.text = "${DateUtils.format(moment.createdAt, "HH:mm")} · ${moment.mood}"
            val icon = AppCompatResources.getDrawable(requireContext(), MoodPalette.icon(moment.mood))
            icon?.setTint(ContextCompat.getColor(requireContext(), MoodPalette.color(moment.mood)))
            row.tvSubtitle.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
            row.tvSubtitle.compoundDrawablePadding = dp(6)
            row.root.setBackgroundResource(R.drawable.bg_nks_card_line)
            row.root.contentDescription = "Xem và sửa khoảnh khắc ${moment.title}"
            row.root.setOnClickListener {
                rootNav().navigate(R.id.momentDetailFragment, bundleOf("momentId" to moment.id))
            }
            binding.momentTimeline.addView(row.root,
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
    }

    private fun renderEntry(entry: DiaryEntry) {
        binding.tvTitle.text = entry.title

        binding.tvContent.text = entry.content.ifBlank {
            "Chưa có nội dung nhật ký."
        }

        binding.tvMeta.text = listOfNotNull(
            DateUtils.format(
                entry.createdAt,
                "dd 'tháng' M, yyyy · HH:mm"
            ),
            entry.mood?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")

        val mood = entry.mood.orEmpty()
        binding.tvMeta.backgroundTintList = ContextCompat.getColorStateList(requireContext(), MoodPalette.surface(mood))
        binding.tvMeta.setTextColor(ContextCompat.getColor(requireContext(), MoodPalette.color(mood)))

        val photoUri = entry.photoUris.firstOrNull()
        binding.imgPhoto.isVisible = photoUri != null

        if (photoUri == null) {
            binding.imgPhoto.tag = null
            binding.imgPhoto.setImageDrawable(null)
        } else if (binding.imgPhoto.tag != photoUri) {
            ImageValidation.preview(viewLifecycleOwner, binding.imgPhoto, photoUri)
        }
    }

    private fun showDeleteConfirmation(
        entry: DiaryEntry,
        userId: String
    ) {
        val dialog = Dialog(requireContext())
        val dialogBinding = DialogDeleteDiaryBinding.inflate(layoutInflater)

        dialogBinding.tvDeleteDescription.text =
            "“${entry.title}” sẽ bị xóa khỏi danh sách. " +
                    "Hoạt động và khoảnh khắc cùng ngày vẫn được giữ."

        dialogBinding.btnKeepDiary.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnConfirmDelete.setOnClickListener {
            isDeleting = true
            dialogBinding.btnConfirmDelete.isEnabled = false
            diaryVm.delete(entry, userId)
        }

        dialog.setContentView(dialogBinding.root)
        dialog.setCanceledOnTouchOutside(true)

        dialog.window?.setBackgroundDrawable(
            ColorDrawable(Color.TRANSPARENT)
        )
        dialog.window?.addFlags(
            WindowManager.LayoutParams.FLAG_DIM_BEHIND
        )
        dialog.window?.setDimAmount(0.56f)

        dialog.show()

        val horizontalMargin =
            (48 * resources.displayMetrics.density).toInt()
        val dialogWidth =
            resources.displayMetrics.widthPixels - horizontalMargin

        dialog.window?.setLayout(
            dialogWidth,
            WindowManager.LayoutParams.WRAP_CONTENT
        )

        deleteDialog = dialog
    }

    override fun onDestroyView() {
        deleteDialog?.dismiss()
        deleteDialog = null
        super.onDestroyView()
    }
}
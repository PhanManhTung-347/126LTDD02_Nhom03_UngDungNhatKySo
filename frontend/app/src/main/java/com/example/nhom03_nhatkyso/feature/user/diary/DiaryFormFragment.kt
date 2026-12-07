package com.example.nhom03_nhatkyso.feature.user.diary

import com.example.nhom03_nhatkyso.feature.user.diary.viewmodel.DiaryViewModel

import kotlinx.coroutines.CancellationException

import kotlinx.coroutines.launch

import androidx.lifecycle.lifecycleScope

import com.example.nhom03_nhatkyso.core.validation.*

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserDiaryFormBinding
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.google.android.material.imageview.ShapeableImageView
import java.util.Calendar

class DiaryFormFragment : BaseBindingFragment<FragmentUserDiaryFormBinding>(
    R.layout.fragment_user_diary_form,
    FragmentUserDiaryFormBinding::bind
) {

    private val vm: DiaryViewModel by viewModels {
        viewModelFactory {
            DiaryViewModel(appContainer().diaryRepository)
        }
    }

    private var sharingPicker: com.example.nhom03_nhatkyso.feature.user.sharing.SharingDraftPicker? = null
    private var applyingShare = false
    private var checkingPhotos = false
    private var existing: DiaryEntry? = null
    private var day: Long = System.currentTimeMillis()
    private var mood: String = "Bình yên"

    private val selectedPhotoUris = mutableListOf<String>()

    private val pickPhotos =
        registerForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            if (uris.isNullOrEmpty()) return@registerForActivityResult

            var skipped = 0
            uris.forEach { uri ->
                try {
                    requireContext().contentResolver
                        .takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                } catch (_: SecurityException) {
                    // Một số nguồn ảnh chỉ cấp quyền tạm thời.
                }

                val photoUri = uri.toString()

                if (selectedPhotoUris.size < MAX_PHOTOS &&
                    photoUri !in selectedPhotoUris
                ) {
                    selectedPhotoUris.add(photoUri)
                } else if (photoUri !in selectedPhotoUris) skipped++
            }

            if (view != null) {
                renderSelectedPhotos()
                if (skipped > 0) showMessage("Giới hạn ảnh", "Đã bỏ qua $skipped ảnh vì mỗi nhật ký tối đa $MAX_PHOTOS ảnh.")
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val userId = appContainer().session?.id ?: "local"
        val entryId = savedInstanceState?.getString("savedDiaryId") ?: arguments?.getString(ARG_ENTRY_ID)

        ValidationUi.watch(binding.tilTitle, NksValidation.TITLE_MAX, NksValidation::title)
        ValidationUi.watch(binding.tilContent, NksValidation.CONTENT_MAX, NksValidation::content)
        val requestedDay = savedInstanceState?.getLong(STATE_DAY)?.takeIf { it > 0 }
            ?: arguments?.getLong(ARG_DAY)?.takeIf { it > 0 } ?: System.currentTimeMillis()
        existing = entryId?.let { id ->
            appContainer().diaryRepository.entries.value.firstOrNull { entry ->
                entry.id == id &&
                        entry.userId == userId &&
                        !entry.isDeleted
            }
        }

        if (entryId == null) existing = appContainer().diaryRepository.entries.value.firstOrNull {
            it.userId == userId && !it.isDeleted && DateUtils.sameDay(it.createdAt, requestedDay)
        }
        if (entryId != null && existing == null) {
            showMessage(
                "Không tìm thấy nhật ký",
                "Nhật ký có thể đã bị xóa hoặc không còn tồn tại."
            ) {
                findNavController().popBackStack()
            }
            return
        }

        configureToolbar(
            binding.toolbar,
            if (existing == null) "Thêm nhật ký" else "Chỉnh sửa nhật ký"
        )

        day = savedInstanceState?.getLong(STATE_DAY)?.takeIf { it > 0L }
            ?: existing?.createdAt
                    ?: arguments?.getLong(ARG_DAY)?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()

        mood = savedInstanceState?.getString(STATE_MOOD)
            ?: existing?.mood
                    ?: "Bình yên"

        selectedPhotoUris.clear()
        val restoredPhotos = savedInstanceState
            ?.getStringArrayList(STATE_PHOTOS)
            ?: existing?.photoUris?.let { ArrayList(it) }

        selectedPhotoUris.addAll(restoredPhotos.orEmpty())

        if (savedInstanceState == null) {
            binding.edtTitle.setText(existing?.title.orEmpty())
            binding.edtContent.setText(existing?.content.orEmpty())
        }

        binding.btnSaveDiary.text =
            if (existing == null) "Lưu nhật ký" else "Lưu thay đổi"

        binding.tvLinkNote.text =
            "Hoạt động và khoảnh khắc trong ngày sẽ được liên kết với nhật ký này."

        sharingPicker = com.example.nhom03_nhatkyso.feature.user.sharing.SharingDraftPicker(
            this, com.example.nhom03_nhatkyso.domain.model.SharedKind.DIARY,
            existing?.let { com.example.nhom03_nhatkyso.domain.model.SharedRef(
                com.example.nhom03_nhatkyso.domain.model.SharedKind.DIARY, it.id) },
            savedInstanceState, binding.btnDate.parent as LinearLayout, 1)
        renderDateAndMood()
        renderSelectedPhotos()

        binding.btnDate.setOnClickListener {
            showDatePicker()
        }

        moodButtons().forEach { button ->
            button.setOnClickListener {
                mood = button.text.toString()
                renderDateAndMood()
            }
        }

        binding.btnAddPhoto.setOnClickListener {
            if (selectedPhotoUris.size >= MAX_PHOTOS) {
                showMessage(
                    "Đã đủ ảnh",
                    "Mỗi nhật ký có thể đính kèm tối đa $MAX_PHOTOS ảnh."
                )
            } else {
                pickPhotos.launch(arrayOf("image/*"))
            }
        }

        binding.btnSaveDiary.setOnClickListener {
            if (applyingShare || checkingPhotos || vm.busy.value == true) return@setOnClickListener
            val title = binding.edtTitle.text?.toString().orEmpty()
            val content = binding.edtContent.text?.toString().orEmpty()
            if (!ValidationUi.show(binding.tilTitle to NksValidation.title(title),
                    binding.tilContent to NksValidation.content(content))) return@setOnClickListener
            val photos = selectedPhotoUris.toList()
            val error = NksValidation.day(day) ?: NksValidation.photos(photos) ?: NksValidation.mood(mood)
            if (error != null) { showMessage("Kiểm tra dữ liệu", error); return@setOnClickListener }
            val ctx = requireContext().applicationContext
            val savedDay = day
            val savedMood = mood
            checkingPhotos = true
            binding.btnSaveDiary.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    photos.filterNot { it in existing?.photoUris.orEmpty() }.forEach { ImageValidation.check(ctx, it) }
                    vm.save(userId, title, content, savedMood, photos, savedDay, existing?.id)
                } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) { showMessage("Chưa lưu được ảnh", error.message ?: "Hãy chọn lại ảnh.") } finally {
                    checkingPhotos = false
                    if (this@DiaryFormFragment.view != null) binding.btnSaveDiary.isEnabled = vm.busy.value != true && !applyingShare
                }
            }
        }

        vm.error.observe(viewLifecycleOwner) { message ->
            if (message != null) { vm.clearError(); showMessage("Chưa lưu được nhật ký", message) }
        }

        vm.busy.observe(viewLifecycleOwner) { isBusy ->
            binding.btnSaveDiary.isEnabled = !isBusy && !checkingPhotos && !applyingShare
            binding.btnAddPhoto.isEnabled = !isBusy
            binding.btnDate.isEnabled = !isBusy && existing == null
        }

        vm.saved.observe(viewLifecycleOwner) { wasSaved ->
            if (wasSaved) {
                vm.consumeSaved()
                val saved = vm.lastSavedEntry ?: return@observe
                existing = saved
                applyingShare = true
                binding.btnSaveDiary.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        sharingPicker?.apply(com.example.nhom03_nhatkyso.domain.model.SharedRef(
                            com.example.nhom03_nhatkyso.domain.model.SharedKind.DIARY, saved.id))
                        findNavController().popBackStack()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        showMessage("Đã lưu nhật ký; chưa cập nhật chia sẻ", error.message ?: "Hãy chọn lại nhóm rồi bấm Lưu.")
                    } finally {
                        applyingShare = false
                        if (this@DiaryFormFragment.view != null) binding.btnSaveDiary.isEnabled = true
                    }
                }
            }
        }
        com.example.nhom03_nhatkyso.feature.user.ai.AiEntryPoints.diary(
            this, binding.tilContent, binding.edtTitle, binding.edtContent
        )

    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = day
        }

        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                calendar.set(
                    year,
                    month,
                    dayOfMonth,
                    12,
                    0,
                    0
                )
                calendar.set(Calendar.MILLISECOND, 0)

                day = calendar.timeInMillis
                renderDateAndMood()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }

    private fun renderDateAndMood() {
        binding.tvDate.text = DateUtils.format(day, "EEEE, dd/MM/yyyy")

        moodButtons().forEach { button ->
            MoodPalette.decorate(button, button.text.toString() == mood)
        }

        binding.tvPhotos.text =
            "Ảnh kỷ niệm (${selectedPhotoUris.size}/$MAX_PHOTOS)"
    }

    private fun renderSelectedPhotos() {
        binding.photoStrip.removeAllViews()

        selectedPhotoUris.forEachIndexed { index, photoUri ->
            val image = ShapeableImageView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(
                    dp(116),
                    dp(96)
                ).apply {
                    marginEnd = dp(12)
                }

                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "Ảnh nhật ký ${index + 1}"

                ImageValidation.preview(viewLifecycleOwner, this, photoUri)

                setOnLongClickListener {
                    selectedPhotoUris.remove(photoUri)
                    renderSelectedPhotos()
                    true
                }
            }

            binding.photoStrip.addView(image)
        }

        renderDateAndMood()
    }

    private fun moodButtons() = listOf(
        binding.btnMoodHappy,
        binding.btnMoodCalm,
        binding.btnMoodExcited,
        binding.btnMoodTired,
        binding.btnMoodSad,
        binding.btnMoodAnxious
    )

    override fun onSaveInstanceState(outState: Bundle) {
        sharingPicker?.save(outState)
        vm.lastSavedEntry?.let { outState.putString("savedDiaryId", it.id) }
        outState.putLong(STATE_DAY, day)
        outState.putString(STATE_MOOD, mood)
        outState.putStringArrayList(
            STATE_PHOTOS,
            ArrayList(selectedPhotoUris)
        )
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val MAX_PHOTOS = 10

        private const val ARG_ENTRY_ID = "entryId"
        private const val ARG_DAY = "day"

        private const val STATE_DAY = "diaryForm.day"
        private const val STATE_MOOD = "diaryForm.mood"
        private const val STATE_PHOTOS = "diaryForm.photos"
    }
}
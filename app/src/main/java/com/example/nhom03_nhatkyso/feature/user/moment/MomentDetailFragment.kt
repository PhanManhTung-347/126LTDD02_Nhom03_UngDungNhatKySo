package com.example.nhom03_nhatkyso.feature.user.moment

import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import com.example.nhom03_nhatkyso.feature.user.sharing.bindSharingEntry
import com.example.nhom03_nhatkyso.feature.user.sharing.installSharingEngagement
import android.net.Uri
import com.example.nhom03_nhatkyso.core.validation.ImageValidation
import android.content.Intent
import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import com.example.nhom03_nhatkyso.core.ui.MoodPalette
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserMomentDetailBinding
import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MomentDetailFragment : BaseBindingFragment<FragmentUserMomentDetailBinding>(
    R.layout.fragment_user_moment_detail,
    FragmentUserMomentDetailBinding::bind
) {
    private var current: MomentEntry? = null
    private var deleting = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val id = arguments?.getString("momentId")
        val sharedRef = id?.let { SharedRef(SharedKind.MOMENT, it) }
        bindSharingEntry(binding.shareEntry, sharedRef)
        sharedRef?.let { installSharingEngagement(binding.sharingEngagement, it, ownerOnly = true) }
        val userId = appContainer().session?.id ?: "local"
        configureToolbar(binding.toolbar, "Khoảnh khắc", action = R.drawable.ic_nks_delete,
            actionDescription = "Xóa khoảnh khắc") {
            val moment = current ?: return@configureToolbar
            AlertDialog.Builder(requireContext())
                .setTitle("Xóa khoảnh khắc?")
                .setMessage("“${moment.title}” sẽ biến mất khỏi thư viện. Nhật ký và hoạt động cùng ngày vẫn được giữ.")
                .setNegativeButton("Giữ lại", null)
                .setPositiveButton("Xóa") { _, _ ->
                    deleting = true
                    viewLifecycleOwner.lifecycleScope.launch {
                        try {
                            appContainer().momentRepository.save(moment.copy(isDeleted = true))
                            findNavController().popBackStack()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            deleting = false
                            showMessage("Chưa xóa được", error.message ?: "Vui lòng thử lại.")
                        }
                    }
                }.show().getButton(android.content.DialogInterface.BUTTON_POSITIVE).setTextColor(
                    androidx.core.content.ContextCompat.getColor(requireContext(), R.color.nks_red))
        }
        binding.btnEdit.setOnClickListener {
            current?.let { rootNav().navigate(R.id.momentFormFragment, bundleOf("momentId" to it.id)) }
        }
        binding.btnFavorite.setOnClickListener {
            val moment = current ?: return@setOnClickListener
            binding.btnFavorite.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    appContainer().momentRepository.save(moment.copy(isFavorite = !moment.isFavorite))
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    showMessage("Chưa cập nhật được", error.message ?: "Vui lòng thử lại.")
                } finally {
                    binding.btnFavorite.isEnabled = true
                }
            }
        }
        appContainer().momentRepository.entries.asLiveData().observe(viewLifecycleOwner) { entries ->
            val moment = entries.firstOrNull { it.id == id && it.userId == userId && !it.isDeleted }
            if (moment == null) {
                if (!deleting) showMessage("Không tìm thấy khoảnh khắc", "Ảnh đã bị xóa hoặc không còn tồn tại.") {
                    findNavController().popBackStack()
                }
            } else {
                current = moment
                render(moment)
            }
        }
    }

    private fun render(moment: MomentEntry) {
        if (binding.imgPhoto.tag != moment.photoUri) {
            ImageValidation.preview(viewLifecycleOwner, binding.imgPhoto, moment.photoUri)
        }
        binding.tvDate.text = DateUtils.format(moment.createdAt, "HH:mm · dd/MM/yyyy")
        binding.tvTitle.text = moment.title
        binding.tvMood.text = moment.mood
        binding.tvMood.backgroundTintList = ContextCompat.getColorStateList(requireContext(), MoodPalette.surface(moment.mood))
        binding.tvMood.setTextColor(ContextCompat.getColor(requireContext(), MoodPalette.color(moment.mood)))
        binding.tvMood.setCompoundDrawablesRelativeWithIntrinsicBounds(
            AppCompatResources.getDrawable(requireContext(), MoodPalette.icon(moment.mood)), null, null, null)
        binding.tvMood.compoundDrawablePadding = (8 * resources.displayMetrics.density).toInt()
        binding.tvMood.compoundDrawableTintList =
            android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), MoodPalette.color(moment.mood)))
        binding.tvNote.text = moment.note.ifBlank { "Một bức ảnh đáng nhớ trong ngày." }
        binding.tvPlace.isVisible = moment.place.isNotBlank()
        binding.tvPlace.text = moment.place
        binding.tvPlace.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_polish_pin, 0, 0, 0)
        binding.tvPlace.compoundDrawablePadding = (10 * resources.displayMetrics.density).toInt()
        binding.tvPlace.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(
            com.example.nhom03_nhatkyso.core.ui.PolishUi.teal)
        binding.btnOpenMap.isVisible = moment.latitude != null && moment.longitude != null
        binding.btnOpenMap.setOnClickListener {
            val lat = moment.latitude ?: return@setOnClickListener
            val lon = moment.longitude ?: return@setOnClickListener
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$lat,$lon")))
            } catch (_: ActivityNotFoundException) {
                showMessage("Không có ứng dụng bản đồ", "Tọa độ: $lat, $lon")
            }
        }
        val activity = moment.activityId?.let { id ->
            appContainer().activityRepository.entries.value.firstOrNull {
                it.id == id && it.userId == moment.userId && !it.isDeleted
            }
        }
        binding.tvLinkedActivity.isVisible = activity != null
        binding.tvLinkedActivity.text = activity?.title.orEmpty()
        binding.tvLinkedActivity.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_polish_clock, 0, 0, 0)
        binding.tvLinkedActivity.compoundDrawablePadding = (10 * resources.displayMetrics.density).toInt()
        binding.tvLinkedActivity.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(
            com.example.nhom03_nhatkyso.core.ui.PolishUi.teal)
        binding.tvLinkedActivity.setOnClickListener {
            if (activity?.endedAt != null) rootNav().navigate(
                R.id.activityDetailFragment, bundleOf("activityId" to activity.id)
            )
        }
        val polish = com.example.nhom03_nhatkyso.core.ui.PolishUi(requireContext())
        polish.styleButton(binding.btnFavorite, false,
            if (moment.isFavorite) com.example.nhom03_nhatkyso.core.ui.PolishUi.rose else com.example.nhom03_nhatkyso.core.ui.PolishUi.muted,
            if (moment.isFavorite) com.example.nhom03_nhatkyso.core.ui.PolishUi.roseSoft else android.graphics.Color.WHITE)
        binding.btnFavorite.text = if (moment.isFavorite) "Đã lưu kỷ niệm" else "Lưu vào kỷ niệm"
    }
}

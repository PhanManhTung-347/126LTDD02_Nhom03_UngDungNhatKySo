package com.example.nhom03_nhatkyso.feature.user.activity

import com.example.nhom03_nhatkyso.core.validation.*

import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.core.ui.listenNksDialog
import com.example.nhom03_nhatkyso.core.ui.NksDialogTone
import com.example.nhom03_nhatkyso.feature.user.category.ActivityCategoryPicker
import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserActivityDetailBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityLocationPoint
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

class ActivityDetailFragment : Fragment(R.layout.fragment_user_activity_detail) {
    private var binding: FragmentUserActivityDetailBinding? = null
    private var saving = false
    private var selectedCategoryId: String? = null
    private var categoryPicker: ActivityCategoryPicker? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = FragmentUserActivityDetailBinding.bind(view)
        binding = ui
        configureToolbar(ui.toolbar, "Chi tiết hoạt động")
        val userId = userSessionOrLogin()?.id ?: return
        listenNksDialog("activity.detail.close") { rootNav().popBackStack() }
        val id = arguments?.getString("activityId")
        val repository = appContainer().activityRepository
        val entry = repository.entries.value.firstOrNull {
            it.id == id && it.userId == userId && !it.isDeleted && it.endedAt != null
        }
        if (entry == null) {
            showNksDialog("Không tìm thấy hoạt động", "Hoạt động có thể đã bị xóa.",
                requestKey = "activity.detail.close")
            return
        }

        ui.tvActivityTime.text = "${DateUtils.format(entry.startedAt, "dd/MM/yyyy · HH:mm")} – ${DateUtils.format(entry.endedAt ?: entry.startedAt, "HH:mm")}"
        ui.tvActivityDuration.text = "${entry.durationMillis / 60_000} phút · ${entry.category}"
        ui.edtTitle.setText(savedInstanceState?.getString("draft.title") ?: entry.title)
        ui.edtNote.setText(savedInstanceState?.getString("draft.note") ?: entry.note)
        selectedCategoryId = savedInstanceState?.getString("draft.categoryId") ?: entry.categoryId
        categoryPicker = ActivityCategoryPicker(ui.edtCategory) { selectedCategoryId = it }
        appContainer().categoryRepository.categories.asLiveData().observe(viewLifecycleOwner) { all ->
            categoryPicker?.submit(all.filter { it.userId == userId }, selectedCategoryId)
        }
        ui.btnManageCategories.setOnClickListener { rootNav().navigate(R.id.activityCategoryListFragment) }

        ui.btnOpenMap.isVisible = false
        appContainer().activityLocationRepository.points.asLiveData().observe(viewLifecycleOwner) { all ->
            val route = all.filter { it.activityId == entry.id && it.userId == userId }.sortedBy { it.recordedAt }
            ui.tvGpsSummary.text = when {
                !entry.gpsEnabled -> "GPS không được bật cho hoạt động này."
                route.isEmpty() -> "Chưa có điểm GPS. Thiết bị cần bật Vị trí và có tín hiệu trong lúc hoạt động."
                else -> {
                    val distance = approximateDistance(route)
                    val last = route.last()
                    "Đã ghi ${route.size} điểm GPS · khoảng ${String.format(Locale.ROOT, "%.2f", distance / 1000f)} km\n" +
                            "Điểm cuối: ${String.format(Locale.ROOT, "%.5f", last.latitude)}, ${String.format(Locale.ROOT, "%.5f", last.longitude)} · sai số ±${last.accuracyMeters.toInt()} m"
                }
            }
            ui.btnOpenMap.isVisible = route.isNotEmpty()
            ui.btnOpenMap.setOnClickListener {
                val last = route.lastOrNull() ?: return@setOnClickListener
                val coordinate = "${last.latitude},${last.longitude}"
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$coordinate")))
                } catch (_: ActivityNotFoundException) {
                    showNksDialog("Không có ứng dụng bản đồ", "Điểm cuối: $coordinate")
                }
            }
        }

        ui.btnAddMoment.setOnClickListener {
            rootNav().navigate(R.id.momentFormFragment, bundleOf(
                "activityId" to entry.id, "day" to entry.startedAt
            ))
        }
        appContainer().momentRepository.entries.asLiveData().observe(viewLifecycleOwner) { moments ->
            val attached = moments.filter { it.activityId == entry.id &&
                    it.userId == userId && !it.isDeleted }.sortedBy { it.createdAt }
            ui.tvMomentEmpty.isVisible = attached.isEmpty()
            ui.momentStrip.removeAllViews()
            attached.forEach { moment ->
                val card = MaterialCardView(requireContext()).apply {
                    radius = dp(16).toFloat()
                    cardElevation = 0f
                    strokeWidth = dp(1)
                    strokeColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.nks_line)
                    setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.nks_white))
                    isClickable = true
                    setOnClickListener {
                        rootNav().navigate(R.id.momentDetailFragment, bundleOf("momentId" to moment.id))
                    }
                }
                val column = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
                column.addView(ImageView(requireContext()).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = "Ảnh ${moment.title}"
                    setImageURI(Uri.parse(moment.photoUri))
                }, LinearLayout.LayoutParams(-1, dp(104)))
                column.addView(MaterialTextView(requireContext()).apply {
                    text = moment.title
                    setTextAppearance(R.style.TextAppearance_Nks_Label)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(dp(10), dp(8), dp(10), dp(10))
                })
                card.addView(column)
                ui.momentStrip.addView(card, LinearLayout.LayoutParams(dp(140), -2).apply {
                    marginEnd = dp(12)
                })
            }
        }

        ValidationUi.watch(ui.tilTitle, NksValidation.TITLE_MAX, NksValidation::title)
        ui.btnSave.setOnClickListener {
            if (saving) return@setOnClickListener
            val title = ui.edtTitle.text?.toString()?.trim().orEmpty()
            val category = categoryPicker?.selected
            val note = ui.edtNote.text?.toString().orEmpty()
            val error = NksValidation.title(title) ?: NksValidation.note(note)
            if (error != null) {
                ui.tilTitle.error = error
                return@setOnClickListener
            }
            if (category == null) {
                showNksDialog("Chọn danh mục", "Vui lòng chọn danh mục của hoạt động.", NksDialogTone.WARNING)
                return@setOnClickListener
            }
            ui.tilTitle.error = null
            saving = true
            ui.btnSave.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    // Đọc bản mới nhất trước khi lưu, giữ nguyên giờ, GPS và liên kết nhật ký.
                    val latest = repository.entries.value.firstOrNull { it.id == entry.id && it.userId == userId && !it.isDeleted }
                        ?: error("Hoạt động không còn tồn tại")
                    repository.saveActivity(latest.copy(title = title, category = category.name, categoryId = category.id,
                        note = note.trim()))
                    ui.tvActivityDuration.text = "${latest.durationMillis / 60_000} phút · ${category.name}"
                    showNksDialog("Đã lưu", "Thông tin hoạt động đã được cập nhật.", NksDialogTone.SUCCESS)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    showNksDialog("Không thể lưu", error.message ?: "Vui lòng thử lại.", NksDialogTone.WARNING)
                } finally {
                    saving = false
                    ui.btnSave.isEnabled = true
                }
            }
        }
    }

    private fun approximateDistance(route: List<ActivityLocationPoint>): Float {
        val distance = FloatArray(1)
        var total = 0f
        route.zipWithNext().forEach { (a, b) ->
            if (a.accuracyMeters <= 100f && b.accuracyMeters <= 100f) {
                Location.distanceBetween(a.latitude, a.longitude, b.latitude, b.longitude, distance)
                total += distance[0]
            }
        }
        return total
    }

    override fun onSaveInstanceState(outState: Bundle) {
        binding?.let { ui ->
            outState.putString("draft.title", ui.edtTitle.text?.toString())
            outState.putString("draft.note", ui.edtNote.text?.toString())
        }
        outState.putString("draft.categoryId", selectedCategoryId)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        categoryPicker = null
        binding = null
        super.onDestroyView()
    }
}
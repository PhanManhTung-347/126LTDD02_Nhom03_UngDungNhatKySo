package com.example.nhom03_nhatkyso.feature.user.tracking

import android.app.Dialog
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.asLiveData
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.feature.user.UserShellFragment
import com.example.nhom03_nhatkyso.feature.user.moment.MomentPhotoFile
import com.example.nhom03_nhatkyso.feature.user.moment.MomentPhotoSourceDialog
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserActivityTrackingBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.Locale

class ActivityTrackingFragment :
    BaseBindingFragment<FragmentUserActivityTrackingBinding>(
        R.layout.fragment_user_activity_tracking,
        FragmentUserActivityTrackingBinding::bind
    ) {

    private val viewModel: ActivityViewModel by activityViewModels {
        viewModelFactory {
            ActivityViewModel(
                appContainer().activityRepository,
                appContainer().diaryRepository,
                appContainer().activityLocationRepository
            )
        }
    }

    private var didNavigateBack = false
    private var startedGpsForId: String? = null
    private var pendingActivityId: String? = null
    private var pendingCameraFile: File? = null
    private var pendingCameraUri: Uri? = null

    private val chooseMomentPhoto = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                requireContext().contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Provider có thể không hỗ trợ giữ quyền lâu dài.
            }
            openMomentForm(uri)
        }
    }
    private val takeMomentPhoto = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) openMomentForm(uri)
        else pendingCameraFile?.delete()
        pendingCameraFile = null
        pendingCameraUri = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.bindUser(appContainer().session?.id ?: "local")
        viewModel.busy.observe(viewLifecycleOwner) { busy ->
            binding.btnPauseResume.isEnabled = !busy
            binding.btnCancelActivity.isEnabled = !busy
            binding.btnSaveActivity.isEnabled = !busy
            binding.btnMoment.isEnabled = !busy
            binding.btnNote.isEnabled = !busy
        }
        pendingActivityId = savedInstanceState?.getString("pendingActivityId")
        pendingCameraFile = savedInstanceState?.getString("pendingCameraPath")?.let(::File)
        pendingCameraUri = savedInstanceState?.getString("pendingCameraUri")?.let(Uri::parse)

        configureToolbar(
            binding.toolbar,
            "Theo dõi hoạt động"
        )

        appContainer().activityLocationRepository.points.asLiveData().observe(viewLifecycleOwner) { points ->
            val active = viewModel.activeActivity.value
            binding.tvGpsPoints.text = if (active != null && active.gpsEnabled) {
                "Đã lưu ${points.count { it.activityId == active.id }} điểm vị trí. Vị trí chỉ được ghi khi đang hoạt động."
            } else "Hoạt động này không bật ghi GPS."
        }

        binding.btnPauseResume.setOnClickListener {
            viewModel.pauseOrResume()
        }

        binding.btnCancelActivity.setOnClickListener {
            showConfirmationDialog(isCancel = true)
        }

        binding.btnSaveActivity.setOnClickListener {
            showConfirmationDialog(isCancel = false)
        }

        binding.btnMoment.setOnClickListener {
            val active = viewModel.activeActivity.value ?: return@setOnClickListener
            pendingActivityId = active.id
            MomentPhotoSourceDialog.show(this,
                onCamera = {
                    try {
                        val (file, uri) = MomentPhotoFile.create(requireContext())
                        pendingCameraFile = file
                        pendingCameraUri = uri
                        takeMomentPhoto.launch(uri)
                    } catch (error: Exception) {
                        pendingCameraFile?.delete()
                        showMessage("Không mở được camera", error.message ?: "Vui lòng thử lại.")
                    }
                },
                onGallery = { chooseMomentPhoto.launch(arrayOf("image/*")) }
            )
        }

        binding.btnNote.setOnClickListener {
            val active = viewModel.activeActivity.value ?: return@setOnClickListener
            val input = EditText(requireContext()).apply {
                setText(active.note)
                hint = "Điều bạn muốn nhớ về hoạt động"
                minLines = 3
                setPadding(dp(20), dp(12), dp(20), dp(12))
            }
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Ghi chú hoạt động")
                .setView(input)
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Lưu ghi chú") { _, _ ->
                    viewModel.updateNote(input.text.toString())
                }.show()
        }

        viewModel.activeActivity.observe(viewLifecycleOwner) { activity ->
            if (activity == null) {
                if (!didNavigateBack) {
                    didNavigateBack = true
                    val completed = viewModel.consumeCompletedActivity()
                    val nav = findNavController()
                    if (completed != null) {
                        nav.getBackStackEntry(R.id.userShellFragment).savedStateHandle[UserShellFragment.OPEN_JOURNEY] =
                            Bundle().apply {
                                putLong("day", completed.startedAt)
                                putString("activityId", completed.id)
                            }
                        nav.popBackStack(R.id.userShellFragment, false)
                    } else {
                        nav.popBackStack()
                    }
                }
            } else {
                renderActivity(activity)
                if (activity.gpsEnabled && startedGpsForId != activity.id) {
                    try {
                        ContextCompat.startForegroundService(requireContext(),
                            Intent(requireContext(), com.example.nhom03_nhatkyso.feature.user.activity.LocationTrackingService::class.java).apply {
                                putExtra(com.example.nhom03_nhatkyso.feature.user.activity.LocationTrackingService.EXTRA_ACTIVITY_ID, activity.id)
                            })
                        startedGpsForId = activity.id
                    } catch (_: Exception) {
                        binding.tvGpsStatus.text = "GPS chưa khởi chạy · kiểm tra quyền vị trí"
                    }
                }
            }
        }

        viewModel.elapsedMillis.observe(viewLifecycleOwner) { elapsed ->
            binding.tvTimer.text = formatDuration(elapsed ?: 0L)
        }

        viewModel.error.observe(viewLifecycleOwner) { error ->
            if (!error.isNullOrBlank()) {
                showMessage("Có lỗi", error)
                viewModel.clearError()
            }
        }
    }

    private fun openMomentForm(uri: Uri) {
        val userId = appContainer().session?.id ?: "local"
        val active = appContainer().activityRepository.entries.value.firstOrNull {
            it.id == pendingActivityId && it.userId == userId && !it.isDeleted && it.endedAt == null
        }
        if (active == null) {
            showMessage("Hoạt động đã kết thúc", "Hãy thêm khoảnh khắc từ trang nhật ký.")
            return
        }
        rootNav().navigate(R.id.momentFormFragment, bundleOf(
            "photoUri" to uri.toString(),
            "activityId" to active.id,
            "day" to active.startedAt
        ))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingActivityId", pendingActivityId)
        outState.putString("pendingCameraPath", pendingCameraFile?.absolutePath)
        outState.putString("pendingCameraUri", pendingCameraUri?.toString())
        super.onSaveInstanceState(outState)
    }

    private fun renderActivity(activity: ActivityEntry) {
        binding.tvGpsStatus.text = when {
            !activity.gpsEnabled -> "GPS không bật"
            activity.isPaused -> "GPS đã tạm dừng"
            else -> "GPS đang ghi hành trình"
        }
        binding.tvGpsPoints.text = if (activity.gpsEnabled) {
            "Đã lưu ${appContainer().activityLocationRepository.points.value.count { it.activityId == activity.id }} điểm vị trí."
        } else "Hoạt động này không bật ghi GPS."
        binding.tvActivityTitle.text = activity.title
        binding.tvStartedAt.text =
            "Bắt đầu lúc ${DateUtils.format(activity.startedAt, "HH:mm")}"

        binding.tvActivityStatus.text =
            if (activity.isPaused) "ĐÃ TẠM DỪNG" else "ĐANG HOẠT ĐỘNG"

        binding.btnPauseResume.text =
            if (activity.isPaused) "Tiếp tục" else "Tạm dừng"
    }

    private fun showConfirmationDialog(isCancel: Boolean) {
        val dialog = Dialog(requireContext())
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val content = layoutInflater.inflate(
            R.layout.dialog_activity_confirmation,
            null,
            false
        )

        dialog.setContentView(content)
        dialog.setCancelable(true)

        val icon = content.findViewById<TextView>(R.id.tvDialogIcon)
        val title = content.findViewById<TextView>(R.id.tvDialogTitle)
        val message = content.findViewById<TextView>(R.id.tvDialogMessage)
        val backButton = content.findViewById<Button>(R.id.btnDialogBack)
        val confirmButton =
            content.findViewById<Button>(R.id.btnDialogConfirm)

        if (isCancel) {
            icon.text = "×"
            icon.setTextColor(Color.parseColor("#B83D49"))
            icon.setBackgroundResource(R.drawable.bg_dialog_icon_red)

            title.text = "Hủy hoạt động này?"
            message.text =
                "Thời gian đang ghi sẽ không được lưu. " +
                        "Những khoảnh khắc đã lưu vẫn được giữ."
            backButton.text = "Tiếp tục"
            confirmButton.text = "Hủy hoạt động"
            confirmButton.setBackgroundResource(
                R.drawable.bg_activity_cancel_button
            )
        } else {
            icon.text = "✓"
            icon.setTextColor(Color.parseColor("#28705B"))
            icon.setBackgroundResource(R.drawable.bg_dialog_icon_green)

            title.text = "Lưu hoạt động này?"
            message.text =
                "Thời gian và ghi chú sẽ được lưu vào nhật ký ngày này."
            backButton.text = "Tiếp tục"
            confirmButton.text = "Lưu hoạt động"
            confirmButton.setBackgroundResource(
                R.drawable.bg_activity_save_button
            )
        }

        backButton.setOnClickListener {
            dialog.dismiss()
        }

        confirmButton.setOnClickListener {
            dialog.dismiss()

            if (isCancel) {
                viewModel.cancel()
            } else {
                viewModel.finish()
            }
        }

        dialog.show()

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.45f)
            setLayout(
                resources.displayMetrics.widthPixels - dp(40),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun formatDuration(durationMillis: Long): String {
        val seconds = durationMillis / 1000L
        val hours = seconds / 3600L
        val minutes = (seconds % 3600L) / 60L
        val remainingSeconds = seconds % 60L

        return String.format(
            Locale.ROOT,
            "%02d:%02d:%02d",
            hours,
            minutes,
            remainingSeconds
        )
    }
}
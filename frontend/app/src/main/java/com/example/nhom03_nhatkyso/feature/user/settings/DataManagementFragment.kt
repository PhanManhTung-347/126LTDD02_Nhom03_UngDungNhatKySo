package com.example.nhom03_nhatkyso.feature.user.settings

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.data.local.backup.SettingsBackupManager
import com.example.nhom03_nhatkyso.databinding.FragmentUserDataManagementBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class DataManagementFragment : BaseBindingFragment<FragmentUserDataManagementBinding>(
    R.layout.fragment_user_data_management, FragmentUserDataManagementBinding::bind
) {
    private val backup by lazy {
        SettingsBackupManager(requireContext(), appContainer())
    }
    private var restoreUri: Uri? = null
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            restoreUri = uri
            if (activityRunning()) {
                showNksDialog("Hoạt động đang chạy", "Hãy kết thúc hoạt động trước khi khôi phục dữ liệu.", NksDialogTone.WARNING)
            } else showNksDialog("Khôi phục bản sao lưu?",
                "Dữ liệu sẽ được thay bằng tệp bạn chọn. Các bài của bạn sẽ về chế độ riêng tư sau khi khôi phục.",
                NksDialogTone.DANGER, "Khôi phục", "Hủy", RESTORE_KEY)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Quản lý dữ liệu")
        restoreUri = savedInstanceState?.getString("restoreUri")?.let(Uri::parse)
        listenNksDialog(RESTORE_KEY) { restoreUri?.let(::restore) }
        listenNksDialog(CLEAR_KEY) { clearAll() }
        binding.itemCloud.root.isVisible = appContainer().session?.let { !it.isLocal } == true
        binding.itemCloud.tvTitle.text = "Dữ liệu trên máy chủ"
        binding.itemCloud.tvSubtitle.text = "Sao lưu, phục hồi và dung lượng"
        binding.itemCloud.root.setOnClickListener { rootNav().navigate(R.id.cloudToolsFragment) }
        binding.itemExport.tvTitle.text = "Sao lưu ra tệp"
        binding.itemExport.tvSubtitle.text = "Lưu một bản sao vào tệp"
        binding.itemExport.root.setOnClickListener { rootNav().navigate(R.id.backupPreviewFragment) }
        binding.itemRestore.tvTitle.text = "Khôi phục bản sao lưu"
        binding.itemRestore.tvSubtitle.text = "Chọn tệp sao lưu trên thiết bị"
        binding.itemRestore.root.setOnClickListener {
            picker.launch(arrayOf("application/octet-stream", "application/zip", "*/*"))
        }
        binding.itemTrash.tvTitle.text = "Thùng rác"
        binding.itemTrash.tvSubtitle.text = "Nhật ký đã xóa · Có thể khôi phục"
        binding.itemTrash.root.setOnClickListener { rootNav().navigate(R.id.diaryTrashFragment) }
        binding.btnClear.setOnClickListener {
            if (activityRunning()) {
                showNksDialog("Hoạt động đang chạy", "Kết thúc hoặc hủy hoạt động trước khi xóa dữ liệu.", NksDialogTone.WARNING)
            } else showNksDialog("Xóa toàn bộ dữ liệu?",
                "Mọi nhật ký, khoảnh khắc, hoạt động, hành trình, mã PIN và cài đặt trên thiết bị sẽ bị xóa. Không thể hoàn tác nếu chưa sao lưu.",
                NksDialogTone.DANGER, "Xóa toàn bộ", "Giữ dữ liệu", CLEAR_KEY)
        }
        renderSize()
    }

    override fun onResume() { super.onResume(); if (view != null) renderSize() }

    private fun activityRunning(): Boolean = appContainer().activityRepository.entries.value.any {
        !it.isDeleted && it.endedAt == null
    }

    private fun restore(uri: Uri) {
        if (activityRunning()) return
        viewLifecycleOwner.lifecycleScope.launch {
            binding.itemRestore.root.isEnabled = false
            try {
                val count = backup.restoreFrom(uri)
                renderSize()
                showNksDialog("Đã khôi phục dữ liệu", "Đã nhập $count mục vào bộ nhớ cục bộ. Ảnh từ thư viện ngoài có thể cần chọn lại.", NksDialogTone.SUCCESS)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                showNksDialog("Chưa khôi phục được", error.message ?: "File không hợp lệ.", NksDialogTone.WARNING)
            } finally { binding.itemRestore.root.isEnabled = true }
        }
    }

    private fun clearAll() {
        if (activityRunning()) return
        val manager = requireContext().getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (!manager.clearApplicationUserData())
            showNksDialog("Chưa xóa được", "Android chưa cho phép xóa dữ liệu. Vui lòng thử lại.", NksDialogTone.WARNING)
        // Khi thành công Android xóa cả app data và kết thúc tiến trình; không đọc repository ở đây.
    }

    private fun renderSize() {
        val base = requireContext().filesDir
        val photos = size(File(base, "moments")) + size(File(base, "profile_avatars"))
        val container = appContainer()
        val database = requireContext().getDatabasePath("nhatkyso.db")
        binding.tvUsed.text = sizeText(photos + database.length() + File(database.path + "-wal").length())
        binding.tvPhotos.text = sizeText(photos)
        binding.tvGps.text = "${container.activityLocationRepository.points.value.size} điểm"
        binding.tvDiary.text = "${container.diaryRepository.entries.value.size} mục"
        binding.tvActivities.text = "${container.activityRepository.entries.value.size} mục"

    }

    private fun size(file: File): Long = when {
        file.isFile -> file.length()
        file.isDirectory -> file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        else -> 0L
    }

    private fun sizeText(bytes: Long): String = when {
        bytes >= 1_048_576 -> String.format(Locale("vi", "VN"), "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024 -> String.format(Locale("vi", "VN"), "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("restoreUri", restoreUri?.toString())
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val RESTORE_KEY = "data.restore.confirm"
        private const val CLEAR_KEY = "data.clear.confirm"
    }
}

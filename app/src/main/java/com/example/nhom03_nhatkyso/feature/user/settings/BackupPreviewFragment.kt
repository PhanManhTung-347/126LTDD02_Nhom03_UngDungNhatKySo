package com.example.nhom03_nhatkyso.feature.user.settings

import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.data.local.backup.SettingsBackupManager
import com.example.nhom03_nhatkyso.databinding.FragmentUserBackupPreviewBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class BackupPreviewFragment : BaseBindingFragment<FragmentUserBackupPreviewBinding>(
    R.layout.fragment_user_backup_preview, FragmentUserBackupPreviewBinding::bind
) {
    private var exporting = false
    private val manager by lazy { SettingsBackupManager(requireContext(), appContainer()) }
    private val picker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) export(uri) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Sao lưu ra tệp")
        val container = appContainer()
        val diaryCount = container.diaryRepository.entries.value.count { !it.isDeleted }
        val photoCount = container.momentRepository.entries.value.count { !it.isDeleted }
        val activityCount = container.activityRepository.entries.value.count { !it.isDeleted && it.endedAt != null }
        binding.tvDataCount.text = "$diaryCount nhật ký · $photoCount khoảnh khắc · $activityCount hoạt động"
        val database = requireContext().getDatabasePath("nhatkyso.db")
        val base = requireContext().filesDir
        val bytes = database.length() + File(database.path + "-wal").length() + listOf("moments", "profile_avatars")
            .sumOf { name -> File(base, name).walkTopDown().filter { it.isFile }.sumOf { it.length() } }
        binding.tvEstimated.text = if (bytes >= 1_048_576)
            String.format(Locale("vi", "VN"), "Khoảng %.1f MB trước khi nén", bytes / 1_048_576.0)
        else "Khoảng ${bytes / 1024} KB trước khi nén"
        binding.btnCreateBackup.setOnClickListener {
            picker.launch("NhatKySo-${System.currentTimeMillis()}.nksbackup")
        }
    }

    private fun export(uri: Uri) {
        if (exporting || view == null) return
        if (appContainer().activityRepository.entries.value.any { !it.isDeleted && it.endedAt == null }) {
            showNksDialog("Hoạt động đang ghi", "Hãy lưu hoặc hủy hoạt động trước khi xuất bản sao lưu.")
            return
        }
        exporting = true
        binding.btnCreateBackup.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val count = manager.exportTo(uri)
                showNksDialog("Đã tạo bản sao lưu", "Đã lưu $count mục vào tệp đã chọn. Hãy cất tệp ở nơi riêng tư vì chưa được mã hóa.", NksDialogTone.SUCCESS)
            } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) {
                showNksDialog("Không tạo được tệp sao lưu",
                    "Dữ liệu trong ứng dụng vẫn còn trên thiết bị. Kiểm tra dung lượng và quyền ghi. ${error.message.orEmpty()}",
                    NksDialogTone.WARNING)
            } finally { exporting = false; if (view != null) binding.btnCreateBackup.isEnabled = true }
        }
    }
}
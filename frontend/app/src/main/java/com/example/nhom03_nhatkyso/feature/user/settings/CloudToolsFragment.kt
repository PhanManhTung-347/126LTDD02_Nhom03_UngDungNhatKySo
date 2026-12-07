package com.example.nhom03_nhatkyso.feature.user.settings

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentCloudToolsBinding
import com.example.nhom03_nhatkyso.feature.auth.SessionNavigator
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class CloudToolsFragment : BaseBindingFragment<FragmentCloudToolsBinding>(
    R.layout.fragment_cloud_tools, FragmentCloudToolsBinding::bind
) {
    private val vm: CloudToolsViewModel by viewModels {
        viewModelFactory { CloudToolsViewModel(appContainer().cloudTools, checkNotNull(appContainer().session).id) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val session = userSessionOrLogin() ?: return
        if (session.isLocal) {
            showMessage("Tài khoản trực tuyến", "Hãy đăng nhập để sử dụng chức năng máy chủ.") { rootNav().popBackStack() }
            return
        }
        val account = arguments?.getBoolean("account") == true
        configureToolbar(binding.toolbar, if (account) "Tài khoản trực tuyến" else "Dữ liệu trên máy chủ")
        binding.accountTools.isVisible = account
        binding.dataTools.isVisible = !account
        binding.btnCreateBackup.setOnClickListener { vm.create() }
        binding.btnListBackups.setOnClickListener { vm.list(restore = false) }
        binding.btnRestoreBackup.setOnClickListener { vm.list(restore = true) }
        binding.btnUsage.setOnClickListener { vm.usage() }
        binding.btnCleanup.setOnClickListener { vm.cleanup(preview = true) }
        binding.btnDevices.setOnClickListener { vm.devices() }
        binding.btnPassword.setOnClickListener {
            vm.password(binding.currentPassword.text.toString(), binding.newPassword.text.toString(),
                binding.repeatPassword.text.toString())
            binding.currentPassword.text?.clear()
            binding.newPassword.text?.clear()
            binding.repeatPassword.text?.clear()
        }
        vm.state.observe(viewLifecycleOwner) { state ->
            binding.status.text = if (state.busy) "Đang xử lý…" else ""
            listOf(binding.btnCreateBackup, binding.btnListBackups, binding.btnRestoreBackup, binding.btnUsage,
                binding.btnCleanup, binding.btnDevices, binding.btnPassword).forEach { it.isEnabled = !state.busy }
            state.event?.let {
                vm.consume()
                renderEvent(it)
            }
        }
    }

    private fun renderEvent(event: CloudEvent) {
        when (event) {
            is CloudEvent.Message -> showMessage("Nhật Ký Số", event.text)
            is CloudEvent.Backups -> showBackups(event)
            is CloudEvent.Devices -> showDevices(event)
            is CloudEvent.CleanupPreview -> {
                val data = event.data
                if (data.count == 0) showMessage("Dọn ảnh", "Không có ảnh đủ điều kiện.")
                else MaterialAlertDialogBuilder(requireContext()).setTitle("Dọn ảnh trên máy chủ?")
                    .setMessage("Lô hiện tại có ${data.count} ảnh (${data.bytes} byte) đủ điều kiện dọn.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Dọn một lô") { _, _ -> vm.cleanup(preview = false) }.show()
            }
            CloudEvent.PasswordChanged -> {
                Toast.makeText(requireContext(), "Đã đổi mật khẩu. Hãy đăng nhập lại.", Toast.LENGTH_LONG).show()
                SessionNavigator.logout(requireActivity())
            }
        }
    }

    private fun showBackups(event: CloudEvent.Backups) {
        val entries = if (event.restorable) event.data.entries.filter { it.ready } else event.data.entries
        if (entries.isEmpty()) {
            showMessage("Bản sao lưu", "Chưa có bản sao phù hợp.")
            return
        }
        val labels = entries.map { "${it.createdAt} · ${it.status} · ${it.bytes} byte" }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext()).setTitle("Bản sao lưu")
            .setItems(labels) { _, index ->
                if (event.restorable) MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Phục hồi bản sao đã chọn?")
                    .setMessage("Dữ liệu trên máy chủ sẽ được thay bằng bản sao. Quyền chia sẻ của bài hiện tại sẽ được thu hồi.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Phục hồi") { _, _ ->
                        vm.restore(entries[index].id, event.data.version)
                    }.show()
            }.setNegativeButton("Đóng", null).show()
    }

    private fun showDevices(event: CloudEvent.Devices) {
        if (event.data.isEmpty()) {
            showMessage("Thiết bị", "Chưa có thiết bị.")
            return
        }
        val labels = event.data.map { "${it.name}\n${it.seen} · ${if (it.revoked) "Đã thu hồi" else "Chưa thu hồi"}" }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext()).setTitle("Thiết bị đăng nhập")
            .setItems(labels) { _, index ->
                val device = event.data[index]
                if (!device.revoked) MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Thu hồi phiên của ${device.name}?")
                    .setMessage("Thiết bị cần đăng nhập lại.")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Thu hồi") { _, _ -> vm.revoke(device.id) }.show()
            }.setNegativeButton("Đóng", null).show()
    }
}

package com.example.nhom03_nhatkyso.feature.user.profile

import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import com.example.nhom03_nhatkyso.core.validation.*

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.showNksDialog
import com.example.nhom03_nhatkyso.core.ui.listenNksDialog
import com.example.nhom03_nhatkyso.core.ui.NksDialogTone
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nhom03_nhatkyso.core.ui.viewModelFactory
import com.example.nhom03_nhatkyso.databinding.DialogProfilePhotoSourceBinding
import com.example.nhom03_nhatkyso.databinding.FragmentUserProfileEditBinding
import com.example.nhom03_nhatkyso.feature.user.moment.MomentPhotoFile
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch

class ProfileEditFragment : BaseBindingFragment<FragmentUserProfileEditBinding>(
    R.layout.fragment_user_profile_edit, FragmentUserProfileEditBinding::bind
) {
    private val vm: ProfileEditViewModel by viewModels {
        viewModelFactory { ProfileEditViewModel(appContainer().profileRepository,
            appContainer().profilePhotoStore, checkNotNull(appContainer().session)) }
    }
    private var avatar: ProfileAvatarBinder? = null
    private var photoDialog: BottomSheetDialog? = null
    private var pendingCameraUri: String? = null

    private val choosePhoto = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && appContainer().session != null) vm.selectPhoto(uri.toString())
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val source = pendingCameraUri ?: return@registerForActivityResult
        pendingCameraUri = null
        if (success && appContainer().session != null) vm.selectPhoto(source, fromCamera = true)
        else viewLifecycleOwner.lifecycleScope.launch { appContainer().profilePhotoStore.deleteCameraSource(source) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ValidationUi.watch(binding.tilFullName, 80) { NksValidation.fullName(it) }
        ValidationUi.watch(binding.tilDisplayName, 80) { NksValidation.displayName(it) }
        ValidationUi.watch(binding.tilBio, 200) { NksValidation.text(it, "Giới thiệu", 200) }
        userSessionOrLogin() ?: return
        configureToolbar(binding.toolbar, "Chỉnh sửa hồ sơ")
        listenNksDialog("profile.discard") {
            if (vm.busy.value != true) vm.discard()
        }
        binding.avatar.root.setBackgroundResource(R.drawable.bg_profile_edit_circle)
        avatar = ProfileAvatarBinder(viewLifecycleOwner, binding.avatar, appContainer().profilePhotoStore)
        pendingCameraUri = savedInstanceState?.getString("profile.camera")
        val restored = savedInstanceState?.takeIf { it.containsKey("profile.fullName") }?.let {
            ProfileDraft(it.getString("profile.fullName").orEmpty(), it.getString("profile.displayName").orEmpty(),
                it.getString("profile.bio").orEmpty(), it.getString("profile.avatar"))
        }
        vm.load(restored)
        binding.edtFullName.doAfterTextChanged { vm.changeName(it?.toString().orEmpty()) }
        binding.edtDisplayName.doAfterTextChanged { vm.changeDisplayName(it?.toString().orEmpty()) }
        binding.edtBio.doAfterTextChanged { vm.changeBio(it?.toString().orEmpty()) }
        binding.btnAvatar.setOnClickListener { showPhotoOptions() }
        binding.btnSaveProfile.setOnClickListener { vm.save() }
        vm.draft.observe(viewLifecycleOwner) { value ->
            if (value == null) return@observe
            setTextIfDifferent(binding.edtFullName, value.fullName)
            setTextIfDifferent(binding.edtDisplayName, value.displayName)
            setTextIfDifferent(binding.edtBio, value.bio)
            avatar?.bind(value.fullName, value.avatarPath)
        }
        vm.busy.observe(viewLifecycleOwner) { busy ->
            val enabled = !busy && vm.draft.value != null
            binding.btnSaveProfile.isEnabled = enabled
            binding.btnAvatar.isEnabled = enabled
            binding.edtFullName.isEnabled = enabled
            binding.edtDisplayName.isEnabled = enabled
            binding.edtBio.isEnabled = enabled
            binding.btnSaveProfile.text = if (busy) "Đang xử lý…" else "Lưu thay đổi"
        }
        vm.errors.observe(viewLifecycleOwner) {
            binding.tilFullName.error = it["fullName"]
            binding.tilDisplayName.error = it["displayName"]
            binding.tilBio.error = it["bio"]
        }
        vm.error.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                vm.clearError()
                showNksDialog("Chưa hoàn tất", message)
            }
        }
        vm.discarded.observe(viewLifecycleOwner) { discarded ->
            if (discarded) { vm.consumeDiscarded(); findNavController().popBackStack() }
        }
        vm.saved.observe(viewLifecycleOwner) { saved ->
            if (saved) {
                vm.consumeSaved()
                Toast.makeText(requireContext(), "Đã lưu hồ sơ", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (vm.busy.value == true) {
                        Toast.makeText(requireContext(), "Đang xử lý, vui lòng chờ một chút.", Toast.LENGTH_SHORT).show()
                    } else if (vm.hasChanges) {
                        requireActivity().currentFocus?.clearFocus()
                        WindowCompat.getInsetsController(requireActivity().window, binding.root)
                            .hide(WindowInsetsCompat.Type.ime())
                        showNksDialog(
                            title = "Bỏ thay đổi hồ sơ?",
                            body = "Thông tin bạn vừa chỉnh sửa chưa được lưu. Nếu rời trang, những thay đổi này sẽ bị bỏ.",
                            tone = NksDialogTone.DANGER,
                            confirmText = "Bỏ thay đổi",
                            cancelText = "Tiếp tục chỉnh sửa",
                            requestKey = "profile.discard"
                        )
                    } else findNavController().popBackStack()
                }
            })
    }

    private fun setTextIfDifferent(edit: EditText, value: String) {
        if (edit.text.toString() != value) {
            edit.setText(value)
            edit.setSelection(edit.text.length)
        }
    }

    private fun showPhotoOptions() {
        if (vm.busy.value == true || photoDialog?.isShowing == true) return
        val dialog = BottomSheetDialog(requireContext())
        val ui = DialogProfilePhotoSourceBinding.inflate(layoutInflater)
        dialog.setContentView(ui.root)
        ui.btnCamera.setOnClickListener {
            dialog.dismiss()
            try {
                val (_, uri) = MomentPhotoFile.create(requireContext())
                pendingCameraUri = uri.toString()
                takePhoto.launch(uri)
            } catch (error: Exception) {
                pendingCameraUri?.let { source ->
                    viewLifecycleOwner.lifecycleScope.launch { appContainer().profilePhotoStore.deleteCameraSource(source) }
                }
                pendingCameraUri = null
                showNksDialog("Không mở được camera", error.message ?: "Bạn có thể chọn ảnh từ thư viện.")
            }
        }
        ui.btnGallery.setOnClickListener { dialog.dismiss(); choosePhoto.launch(arrayOf("image/*")) }
        ui.btnRemove.isEnabled = vm.draft.value?.avatarPath != null
        ui.btnRemove.setOnClickListener { dialog.dismiss(); vm.removePhoto() }
        ui.btnDismiss.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { photoDialog = null }
        photoDialog = dialog
        dialog.show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (appContainer().session != null) vm.draft.value?.let {
            outState.putString("profile.fullName", it.fullName)
            outState.putString("profile.displayName", it.displayName)
            outState.putString("profile.bio", it.bio)
            outState.putString("profile.avatar", it.avatarPath)
        }
        outState.putString("profile.camera", pendingCameraUri)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        photoDialog?.dismiss(); photoDialog = null
        avatar?.clear(); avatar = null
        super.onDestroyView()
    }
}
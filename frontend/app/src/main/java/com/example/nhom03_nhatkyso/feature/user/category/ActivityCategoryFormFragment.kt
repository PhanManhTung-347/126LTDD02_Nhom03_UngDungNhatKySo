package com.example.nhom03_nhatkyso.feature.user.category

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.core.validation.ValidationUi
import com.example.nhom03_nhatkyso.databinding.FragmentUserActivityCategoryFormBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import com.google.android.material.chip.Chip

class ActivityCategoryFormFragment : BaseBindingFragment<FragmentUserActivityCategoryFormBinding>(
    R.layout.fragment_user_activity_category_form, FragmentUserActivityCategoryFormBinding::bind
) {
    private val vm: ActivityCategoryViewModel by viewModels {
        val c = appContainer()
        viewModelFactory { ActivityCategoryViewModel(checkNotNull(c.session).id, c.categoryRepository, c.activityRepository) }
    }
    private val categoryId: String? get() = arguments?.getString("categoryId")
    private var initialized = false
    private var original: List<String> = emptyList()
    private var name = ""
    private var description = ""
    private var icon = "spark"
    private var color = "teal"
    private var protectedOther = false
    private var usedByRunningActivity = false
    private val iconChips = mutableMapOf<String, Chip>()
    private val colorChips = mutableMapOf<String, Chip>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        userSessionOrLogin() ?: return
        initialized = false
        listenNksDialog("category.delete") { categoryId?.let(vm::delete) }
        listenNksDialog("category.discard") { findNavController().popBackStack() }
        listenNksDialog("category.close") { findNavController().popBackStack() }
        ValidationUi.watch(binding.tilName, CategoryRules.MAX_NAME, NksValidation::categoryName)
        ValidationUi.watch(binding.tilDescription, CategoryRules.MAX_DESCRIPTION, ::descriptionError)
        binding.edtName.doAfterTextChanged {
            name = it?.toString().orEmpty()
            if (initialized) preview()
        }
        binding.edtDescription.doAfterTextChanged {
            description = it?.toString().orEmpty()
            if (initialized) preview()
        }
        binding.btnSave.setOnClickListener {
            if (!initialized || vm.busy.value == true) return@setOnClickListener
            if (ValidationUi.show(binding.tilName to NksValidation.categoryName(name),
                    binding.tilDescription to descriptionError(description))) {
                vm.save(categoryId, name, description, icon, color)
            }
        }
        binding.btnDelete.setOnClickListener { confirmDelete() }
        vm.ready.observe(viewLifecycleOwner) { ready ->
            if (ready && !initialized) {
                val existing = categoryId?.let(vm::find)
                if (categoryId != null && existing == null) {
                    showNksDialog("Không tìm thấy danh mục", "Danh mục có thể đã bị xóa.",
                        NksDialogTone.WARNING, requestKey = "category.close")
                    return@observe
                }
                protectedOther = existing?.isOther == true
                original = listOf(existing?.name.orEmpty(), existing?.description.orEmpty(),
                    existing?.iconKey ?: "spark", existing?.colorKey ?: "teal")
                name = savedInstanceState?.getString("draft.name") ?: original[0]
                description = savedInstanceState?.getString("draft.description") ?: original[1]
                icon = (savedInstanceState?.getString("draft.icon") ?: original[2]).takeIf { it in CategoryRules.iconKeys } ?: "spark"
                color = (savedInstanceState?.getString("draft.color") ?: original[3]).takeIf { it in CategoryRules.colorKeys } ?: "teal"
                binding.edtName.setText(name)
                binding.edtDescription.setText(description)
                binding.btnSave.text = if (categoryId == null) "Lưu danh mục" else "Lưu thay đổi"
                binding.btnDelete.isVisible = categoryId != null && !protectedOther
                binding.tvInfo.text = if (protectedOther)
                    "Khác tiếp nhận hoạt động khi bạn xóa một danh mục. Bạn có thể đổi mô tả, biểu tượng và màu; tên và danh mục này được giữ lại."
                else "Danh mục giúp bạn xem lại thời gian đã dành cho từng nhóm hoạt động. Đổi tên sẽ cập nhật cả những hoạt động đã lưu."
                initialized = true
                buildChoices(); toolbar(); preview(); updateEnabled()
            }
        }
        vm.rows.observe(viewLifecycleOwner) { rows ->
            val row = rows.firstOrNull { it.category.id == categoryId }
            usedByRunningActivity = row?.hasRunning == true
            binding.tvUsage.text = when {
                row == null -> "Danh mục mới của bạn"
                row.hasRunning -> "Đang có hoạt động chưa kết thúc · chưa thể đổi tên/xóa"
                else -> "${row.finishedCount} hoạt động đã lưu · ${row.durationMillis / 60_000L} phút"
            }
            updateEnabled()
        }
        vm.busy.observe(viewLifecycleOwner) { updateEnabled() }
        vm.error.observe(viewLifecycleOwner) { error ->
            if (error != null) { vm.clearError(); showNksDialog("Chưa hoàn tất thay đổi", error, NksDialogTone.WARNING) }
        }
        vm.done.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                vm.consumeDone()
                parentFragmentManager.setFragmentResult(ActivityCategoryListFragment.RESULT_CHANGED, bundleOf("message" to message))
                findNavController().popBackStack()
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    vm.busy.value == true -> Toast.makeText(requireContext(), "Đang lưu, vui lòng chờ.", Toast.LENGTH_SHORT).show()
                    initialized && original != listOf(name, description, icon, color) ->
                        showNksDialog("Bỏ thay đổi danh mục?", "Các thay đổi vừa nhập chưa được lưu.",
                            NksDialogTone.DANGER, "Bỏ thay đổi", "Tiếp tục chỉnh", "category.discard")
                    else -> findNavController().popBackStack()
                }
            }
        })
        toolbar(); updateEnabled()
    }

    private fun descriptionError(value: String) = NksValidation.text(value, "Mô tả", CategoryRules.MAX_DESCRIPTION)

    private fun toolbar() = configureToolbar(binding.toolbar,
        if (categoryId == null) "Thêm danh mục" else "Chỉnh sửa danh mục",
        action = if (categoryId != null && !protectedOther) R.drawable.ic_nks_delete else null,
        actionDescription = "Xóa danh mục") { confirmDelete() }

    private fun confirmDelete() {
        if (!initialized || vm.busy.value == true || protectedOther) return
        val entry = categoryId?.let(vm::find) ?: return
        showNksDialog("Xóa danh mục?", "Xóa “${entry.name}”. Các hoạt động thuộc danh mục này sẽ chuyển về “Khác”. " +
                "Thời gian, nhật ký liên kết, khoảnh khắc và GPS của hoạt động vẫn được giữ.",
            NksDialogTone.DANGER, "Xóa danh mục", "Giữ lại", "category.delete")
    }

    private fun buildChoices() {
        iconChips.clear(); colorChips.clear()
        binding.iconChoices.removeAllViews(); binding.colorChoices.removeAllViews()
        fun chip(label: String) = Chip(requireContext()).apply {
            text = label; isCheckable = true; isCheckedIconVisible = false
            setTextAppearance(R.style.TextAppearance_Nks_Pf_Label)
            chipMinHeight = dp(48).toFloat(); chipCornerRadius = dp(14).toFloat()
            ensureAccessibleTouchTarget(dp(48))
        }
        CategoryRules.iconKeys.forEach { key ->
            val item = chip("${CategoryPalette.emoji(key)} ${CategoryPalette.iconLabel(key)}")
            item.setOnClickListener { icon = key; preview() }
            iconChips[key] = item; binding.iconChoices.addView(item)
        }
        CategoryRules.colorKeys.forEach { key ->
            val item = chip("● ${CategoryPalette.colorLabel(key)}")
            item.setOnClickListener { color = key; preview() }
            colorChips[key] = item; binding.colorChoices.addView(item)
        }
    }

    private fun preview() {
        val item = ActivityCategory("preview", "preview", CategoryRules.clean(name).ifBlank { "Tên danh mục" },
            description, icon, color)
        CategoryPalette.badge(binding.tvPreviewIcon, item)
        binding.tvPreviewName.text = item.name
        binding.tvPreviewDescription.text = description.trim().ifBlank { "Những điều bạn dành thời gian mỗi ngày" }
        val (ink, soft) = CategoryPalette.colors(requireContext(), color)
        val white = ContextCompat.getColor(requireContext(), R.color.nks_white)
        val line = ContextCompat.getColor(requireContext(), R.color.nks_line)
        iconChips.forEach { (key, chip) ->
            chip.isChecked = key == icon
            chip.chipBackgroundColor = ColorStateList.valueOf(if (key == icon) soft else white)
            chip.chipStrokeColor = ColorStateList.valueOf(if (key == icon) ink else line)
            chip.chipStrokeWidth = dp(if (key == icon) 2 else 1).toFloat()
        }
        colorChips.forEach { (key, chip) ->
            val (fg, bg) = CategoryPalette.colors(requireContext(), key)
            chip.isChecked = key == color
            chip.setTextColor(fg)
            chip.chipBackgroundColor = ColorStateList.valueOf(bg)
            chip.chipStrokeColor = ColorStateList.valueOf(if (key == color) fg else bg)
            chip.chipStrokeWidth = dp(if (key == color) 2 else 1).toFloat()
        }
    }

    private fun updateEnabled() {
        val enabled = initialized && vm.busy.value != true
        binding.btnSave.isEnabled = enabled; binding.btnDelete.isEnabled = enabled
        binding.edtName.isEnabled = enabled && !protectedOther && !usedByRunningActivity
        binding.edtDescription.isEnabled = enabled
        iconChips.values.forEach { it.isEnabled = enabled }; colorChips.values.forEach { it.isEnabled = enabled }
        binding.progress.isVisible = vm.busy.value == true
    }
    override fun onResume() {
        super.onResume()
        if (view != null && appContainer().session != null) toolbar()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("draft.name", name); outState.putString("draft.description", description)
        outState.putString("draft.icon", icon); outState.putString("draft.color", color)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroyView() {
        iconChips.clear(); colorChips.clear()
        super.onDestroyView()
    }
}
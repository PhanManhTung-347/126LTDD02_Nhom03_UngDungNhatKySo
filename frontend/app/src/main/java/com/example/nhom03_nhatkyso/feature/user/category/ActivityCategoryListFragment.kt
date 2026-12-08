package com.example.nhom03_nhatkyso.feature.user.category

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentUserActivityCategoriesBinding
import com.example.nhom03_nhatkyso.core.ui.userSessionOrLogin
import com.google.android.material.snackbar.Snackbar

class ActivityCategoryListFragment : BaseBindingFragment<FragmentUserActivityCategoriesBinding>(
    R.layout.fragment_user_activity_categories, FragmentUserActivityCategoriesBinding::bind
) {
    private val vm: ActivityCategoryViewModel by viewModels {
        val c = appContainer()
        viewModelFactory { ActivityCategoryViewModel(checkNotNull(c.session).id, c.categoryRepository, c.activityRepository) }
    }
    private var rowsAdapter: ActivityCategoryAdapter? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        userSessionOrLogin() ?: return
        toolbar()
        val adapter = ActivityCategoryAdapter { openForm(it) }
        rowsAdapter = adapter
        binding.recyclerCategories.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerCategories.adapter = adapter
        binding.recyclerCategories.itemAnimator = null
        binding.btnAdd.setOnClickListener { openForm(null) }
        parentFragmentManager.setFragmentResultListener(RESULT_CHANGED, viewLifecycleOwner) { _, result ->
            Snackbar.make(binding.root, result.getString("message").orEmpty(), Snackbar.LENGTH_LONG)
                .setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.nks_cat_teal))
                .setTextColor(ContextCompat.getColor(requireContext(), R.color.nks_white)).show()
        }
        vm.rows.observe(viewLifecycleOwner) { rows ->
            adapter.submitList(rows)
            binding.tvCount.text = "${rows.size} danh mục · Nhóm hoạt động theo cách của bạn"
        }
        vm.busy.observe(viewLifecycleOwner) { busy ->
            binding.progress.isVisible = busy
            binding.btnAdd.isEnabled = !busy && vm.ready.value == true
        }
        vm.ready.observe(viewLifecycleOwner) { ready -> binding.btnAdd.isEnabled = ready && vm.busy.value != true }
        vm.error.observe(viewLifecycleOwner) { error ->
            if (error != null) { vm.clearError(); showNksDialog("Chưa mở được danh mục", error, NksDialogTone.WARNING) }
        }
        binding.tvError.text = vm.storageError
        binding.tvError.isVisible = vm.storageError != null
    }
    private fun toolbar() = configureToolbar(binding.toolbar, "Danh mục hoạt động",
        action = R.drawable.ic_nks_plus, actionDescription = "Thêm danh mục") { openForm(null) }
    private fun openForm(id: String?) {
        if (vm.ready.value != true || vm.busy.value == true) return
        if (rootNav().currentDestination?.id == R.id.activityCategoryListFragment)
            rootNav().navigate(R.id.activityCategoryFormFragment, bundleOf("categoryId" to id))
    }
    override fun onResume() {
        super.onResume()
        if (view != null && appContainer().session != null) toolbar()
    }
    override fun onDestroyView() {
        binding.recyclerCategories.adapter = null
        rowsAdapter = null
        super.onDestroyView()
    }
    companion object { const val RESULT_CHANGED = "category.changed" }
}
package com.example.nhom03_nhatkyso.feature.user.activity

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.databinding.FragmentUserActivityListBinding
import com.example.nhom03_nhatkyso.feature.user.category.CategoryPalette
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

class ActivityListFragment : BaseBindingFragment<FragmentUserActivityListBinding>(
    R.layout.fragment_user_activity_list, FragmentUserActivityListBinding::bind
) {
    private val vm: ActivityListViewModel by viewModels {
        viewModelFactory {
            initializer {
                val app = appContainer()
                ActivityListViewModel(createSavedStateHandle(), checkNotNull(app.session).id,
                    app.activityRepository, app.categoryRepository)
            }
        }
    }

    private var currentFilters = emptyList<ActivityFilter>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Hoạt động của tôi")
        val adapter = ActivitySummaryAdapter(::openActivityDetails)
        binding.activityList.layoutManager = LinearLayoutManager(requireContext())
        binding.activityList.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { state ->
                    binding.tvCount.text = getString(R.string.activity_list_count, state.count)
                    binding.tvEmpty.isVisible = state.rows.isEmpty()
                    adapter.submitList(state.rows)
                    if (currentFilters != state.filters) setupFilters(state)
                }
            }
        }
    }

    private fun setupFilters(state: ActivityListState) {
        currentFilters = state.filters
        val group = binding.activityFilters
        group.setOnCheckedStateChangeListener(null)
        group.removeAllViews()
        val ids = mutableMapOf<Int, String>()
        state.filters.forEach { filter ->
            val (ink, surface) = CategoryPalette.colors(requireContext(), filter.color)
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                text = when (filter.id) {
                    "all" -> getString(R.string.activity_filter_all)
                    "running" -> getString(R.string.activity_filter_running)
                    else -> filter.name
                }
                isCheckable = true
                setTextColor(ink)
                chipBackgroundColor = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(surface, ContextCompat.getColor(context, R.color.nks_white))
                )
                chipStrokeWidth = resources.displayMetrics.density
                chipStrokeColor = ColorStateList.valueOf(ink)
            }
            ids[chip.id] = filter.id
            group.addView(chip)
            if (filter.id == state.selected) group.check(chip.id)
        }
        group.setOnCheckedStateChangeListener { _, checked -> checked.firstOrNull()?.let(ids::get)?.let(vm::select) }
    }

    override fun onDestroyView() {
        binding.activityList.adapter = null
        currentFilters = emptyList()
        super.onDestroyView()
    }
}

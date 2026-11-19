package com.example.nhom03_nhatkyso.feature.user.moment

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.recyclerview.widget.GridLayoutManager
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentUserMomentListBinding
import com.example.nhom03_nhatkyso.feature.user.sharing.bindNotificationBell
import kotlinx.coroutines.launch

class MomentListFragment : BaseBindingFragment<FragmentUserMomentListBinding>(
    R.layout.fragment_user_moment_list, FragmentUserMomentListBinding::bind
) {
    private val day by lazy { arguments?.getLong("day")?.takeIf { it > 0 } }

    private val vm: MomentListViewModel by viewModels {
        viewModelFactory {
            initializer {
                val container = appContainer()
                MomentListViewModel(createSavedStateHandle(), checkNotNull(container.session).id, day,
                    container.momentRepository)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, "Khoảnh khắc", action = R.drawable.ic_nks_plus,
            actionDescription = "Thêm khoảnh khắc", onAction = ::addMoment)
        bindNotificationBell(binding.toolbar)
        binding.btnAll.setOnClickListener { vm.showFavorites(false) }
        binding.btnFavorites.setOnClickListener { vm.showFavorites(true) }
        binding.btnAddMoment.setOnClickListener { addMoment() }
        binding.tvIntro.text = day?.let { "Khoảnh khắc trong ${DateUtils.format(it, "dd/MM/yyyy")}." }
            ?: "Những bức ảnh giữ lại câu chuyện của bạn."

        val columns = (resources.configuration.screenWidthDp / 180).coerceIn(2, 4)
        val adapter = MomentTileAdapter(viewLifecycleOwner) { id ->
            rootNav().navigate(R.id.momentDetailFragment, Bundle().apply { putString("momentId", id) })
        }
        binding.momentGrid.layoutManager = GridLayoutManager(requireContext(), columns)
        binding.momentGrid.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { state ->
                    binding.btnAll.isSelected = !state.favoritesOnly
                    binding.btnFavorites.isSelected = state.favoritesOnly
                    binding.tvEmpty.isVisible = state.moments.isEmpty()
                    binding.tvEmpty.text = if (state.favoritesOnly) "Chưa có khoảnh khắc được đánh dấu kỷ niệm."
                    else "Chưa có khoảnh khắc. Chọn một bức ảnh để bắt đầu."
                    adapter.submitList(state.moments)
                }
            }
        }
    }

    private fun addMoment() {
        val args = day?.let { Bundle().apply { putLong("day", it) } }
        rootNav().navigate(R.id.momentFormFragment, args)
    }

    override fun onDestroyView() {
        binding.momentGrid.adapter = null
        super.onDestroyView()
    }
}

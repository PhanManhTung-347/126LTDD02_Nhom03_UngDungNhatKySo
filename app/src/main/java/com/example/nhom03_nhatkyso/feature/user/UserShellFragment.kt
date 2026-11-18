package com.example.nhom03_nhatkyso.feature.user

import android.os.Bundle
import android.view.View
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.NavigationUI
import androidx.navigation.ui.setupWithNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.databinding.FragmentUserShellBinding

class UserShellFragment : BaseBindingFragment<FragmentUserShellBinding>(
    R.layout.fragment_user_shell, FragmentUserShellBinding::bind
) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val session = (requireActivity().application as com.example.nhom03_nhatkyso.NhatKySoApplication).container.session
        if (session?.role != com.example.nhom03_nhatkyso.domain.model.UserRole.USER) {
            com.example.nhom03_nhatkyso.feature.auth.SessionNavigator.logout(requireActivity())
            return
        }
        val host = childFragmentManager.findFragmentById(R.id.nav_host_user) as NavHostFragment
        val nav = host.navController
        binding.bottomNavigation.setupWithNavController(nav)

        fun openJourney(arguments: Bundle? = null) {
            nav.navigate(R.id.userMap, arguments, NavOptions.Builder()
                .setPopUpTo(nav.graph.findStartDestination().id, false, true)
                .setRestoreState(false)
                .build())
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (item.itemId == R.id.userMap) {
                openJourney()
                true
            } else if (item.itemId == R.id.userProfile) {
                if (nav.currentDestination?.id != R.id.userProfile) {
                    nav.clearBackStack(R.id.userProfile)
                    nav.navigate(R.id.userProfile, null, NavOptions.Builder()
                        .setPopUpTo(nav.graph.findStartDestination().id, false, true)
                        .setRestoreState(false)
                        .setLaunchSingleTop(true)
                        .build())
                }
                true
            } else NavigationUI.onNavDestinationSelected(item, nav)
        }
        val shellState = rootNav().getBackStackEntry(R.id.userShellFragment).savedStateHandle
        shellState.getLiveData<Boolean>(OPEN_DIARY_TAB).observe(viewLifecycleOwner) { open ->
            if (open) {
                shellState[OPEN_DIARY_TAB] = false
                binding.bottomNavigation.selectedItemId = R.id.userDiaryListFragment
            }
        }
        shellState.getLiveData<Bundle?>(OPEN_JOURNEY).observe(viewLifecycleOwner) { target ->
            if (target != null) {
                shellState.set<Bundle?>(OPEN_JOURNEY, null)
                openJourney(target)
            }
        }
        binding.bottomNavigation.setOnItemReselectedListener { item ->
            if (item.itemId == R.id.userMap) openJourney()
            if (item.itemId == R.id.userProfile && nav.currentDestination?.id != R.id.userProfile)
                nav.popBackStack(R.id.userProfile, false)
        }
    }
    companion object {
        internal const val OPEN_DIARY_TAB = "openDiaryTab"
        internal const val OPEN_JOURNEY = "openJourney"
    }
}

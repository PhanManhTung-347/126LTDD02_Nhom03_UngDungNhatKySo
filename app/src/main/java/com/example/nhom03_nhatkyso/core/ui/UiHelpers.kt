package com.example.nhom03_nhatkyso.core.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.nhom03_nhatkyso.AppContainer
import com.example.nhom03_nhatkyso.NhatKySoApplication
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.ViewCommonToolbarBinding
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.google.android.material.dialog.MaterialAlertDialogBuilder

fun Fragment.appContainer(): AppContainer =
    (requireContext().applicationContext as NhatKySoApplication).container

fun Fragment.rootNav(): NavController =
    (requireActivity().supportFragmentManager.findFragmentById(R.id.nav_host_root)
        as NavHostFragment).navController

fun Fragment.userSessionOrLogin(): UserSession? {
    appContainer().session?.let { return it }
    val nav = rootNav()
    if (nav.currentDestination?.id != R.id.loginFragment) {
        nav.navigate(R.id.loginFragment, null,
            NavOptions.Builder().setPopUpTo(R.id.nav_root, false).setLaunchSingleTop(true).build())
    }
    return null
}

fun <T : ViewModel> viewModelFactory(create: () -> T) = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <V : ViewModel> create(modelClass: Class<V>): V = create() as V
}

fun Fragment.configureToolbar(
    bar: ViewCommonToolbarBinding,
    title: String,
    back: Boolean = true,
    large: Boolean = false,
    white: Boolean = false,
    @DrawableRes action: Int? = null,
    actionDescription: String = "",
    onAction: (() -> Unit)? = null
) {
    bar.tvToolbarTitle.text = title
    bar.tvToolbarTitle.minimumHeight = dp(if (large) 32 else 26)
    bar.tvToolbarTitle.setTextAppearance(if (large) R.style.TextAppearance_Nks_Title else R.style.TextAppearance_Nks_Heading)
    bar.tvToolbarTitle.layoutParams = (bar.tvToolbarTitle.layoutParams as ViewGroup.MarginLayoutParams).apply {
        marginStart = dp(if (!back) 20 else if (large) 56 else 68)
    }
    val barColor = if (white) R.color.nks_white else R.color.nks_background
    bar.root.setBackgroundResource(barColor)
    requireActivity().findViewById<View>(R.id.statusBarBackground).setBackgroundResource(barColor)
    bar.btnBack.isVisible = back
    bar.btnBack.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
    bar.btnAction.isVisible = action != null
    action?.let { bar.btnAction.setImageResource(it) }
    bar.btnAction.contentDescription = actionDescription
    bar.btnAction.setOnClickListener { onAction?.invoke() }
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
fun Fragment.dp(value: Int): Int = requireContext().dp(value)

fun Fragment.showMessage(title: String, body: String, onClose: (() -> Unit)? = null) {
    MaterialAlertDialogBuilder(requireContext()).setTitle(title).setMessage(body)
        .setPositiveButton(R.string.close) { _, _ -> onClose?.invoke() }.show()
}

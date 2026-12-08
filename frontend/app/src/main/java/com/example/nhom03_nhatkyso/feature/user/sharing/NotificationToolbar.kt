package com.example.nhom03_nhatkyso.feature.user.sharing

import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.databinding.ViewCommonToolbarBinding
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun Fragment.bindNotificationBell(toolbar: ViewCommonToolbarBinding) {
    toolbar.notificationSlot.isVisible = true
    val hasAction = toolbar.btnAction.isVisible
    toolbar.btnAction.layoutParams = (toolbar.btnAction.layoutParams as ViewGroup.MarginLayoutParams).apply {
        marginEnd = dp(56)
    }
    toolbar.tvToolbarTitle.layoutParams = (toolbar.tvToolbarTitle.layoutParams as ViewGroup.MarginLayoutParams).apply {
        marginEnd = dp(if (hasAction) 112 else 64)
    }
    toolbar.btnNotifications.setOnClickListener { openSharing(SharingPage.NOTIFICATIONS) }
    val session = appContainer().session ?: return
    if (!session.canShare()) return
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            appContainer().sharingRepository.observe(session)
                .map { state -> state.notifications.count { it.unread } }
                .distinctUntilChanged()
                .catch { emit(0) }
                .collect { count ->
                    toolbar.unreadDot.isVisible = count > 0
                    toolbar.btnNotifications.contentDescription = if (count > 0)
                        getString(R.string.share_notice_unread_count, count) else getString(R.string.notifications)
                }
        }
    }
}

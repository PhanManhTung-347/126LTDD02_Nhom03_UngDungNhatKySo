package com.example.nhom03_nhatkyso.feature.user.sharing

import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.databinding.ViewSharingEntryBinding
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

internal fun Fragment.bindSharingEntry(entry: ViewSharingEntryBinding, ref: SharedRef?) {
    entry.root.isVisible = ref != null
    if (ref == null) return
    val polish = com.example.nhom03_nhatkyso.core.ui.PolishUi(requireContext())
    polish.styleButton(entry.btnShare, false,
        com.example.nhom03_nhatkyso.core.ui.PolishUi.teal,
        com.example.nhom03_nhatkyso.core.ui.PolishUi.background)
    entry.btnShare.iconGravity = com.google.android.material.button.MaterialButton.ICON_GRAVITY_START
    entry.btnShare.setOnClickListener { openSharing(SharingPage.CONFIGURE, ref) }
    val session = appContainer().session ?: return
    if (!session.canShare()) return
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            appContainer().sharingRepository.observe(session)
                .catch {
                    entry.btnShare.setText(R.string.share_private)
                }
                .collect { state ->
                    val active = state.sent.any { it.access.ref == ref }
                    entry.btnShare.setText(if (active) R.string.share_manage_short else R.string.share_only_me)
                    entry.btnShare.setIconResource(if (active) R.drawable.ic_polish_group else R.drawable.ic_polish_lock)
                }
        }
    }
}

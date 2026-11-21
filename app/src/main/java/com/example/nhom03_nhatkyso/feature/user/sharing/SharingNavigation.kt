package com.example.nhom03_nhatkyso.feature.user.sharing

import android.os.Bundle
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.domain.model.SharedKind
import com.example.nhom03_nhatkyso.domain.model.SharedRef
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.domain.model.UserSession

internal enum class SharingPage(val title: Int) {
    NOTIFICATIONS(R.string.notifications),
    GROUPS(R.string.share_groups),
    MEMBERS(R.string.share_members),
    CREATE(R.string.share_create),
    INVITE(R.string.share_invite),
    INVITATIONS(R.string.share_invites),
    CONFIGURE(R.string.share_private),
    SENT(R.string.share_sent),
    RECEIVED(R.string.share_received),
    DETAIL(R.string.share_detail),
    COMMENTS(R.string.share_comments),
    WRITE(R.string.share_contribute),
    STOP(R.string.share_stop)
}

internal data class SharingRoute(
    val page: SharingPage,
    val ref: SharedRef? = null,
    val groupId: String? = null
) {
    fun bundle() = Bundle().apply {
        putString("page", page.name)
        putString("kind", ref?.kind?.name)
        putString("entry", ref?.id)
        putString("group", groupId)
    }

    companion object {
        fun from(args: Bundle?): SharingRoute {
            val page = SharingPage.entries.firstOrNull { it.name == args?.getString("page") }
                ?: SharingPage.GROUPS
            val kind = SharedKind.entries.firstOrNull { it.name == args?.getString("kind") }
            val id = args?.getString("entry")
            return SharingRoute(page, if (kind != null && !id.isNullOrBlank()) SharedRef(kind, id) else null,
                args?.getString("group"))
        }
    }
}

internal fun UserSession?.canShare() = this != null && role == UserRole.USER && !isLocal && email.isNotBlank()

internal fun Fragment.openSharing(page: SharingPage, ref: SharedRef? = null, groupId: String? = null) {
    if (page != SharingPage.NOTIFICATIONS && !appContainer().session.canShare()) {
        showMessage(getString(R.string.share_login_title), getString(R.string.share_login_body))
        return
    }
    val nav = rootNav()
    if (nav.currentBackStackEntry?.lifecycle?.currentState != Lifecycle.State.RESUMED) return
    nav.navigate(R.id.sharingFragment, SharingRoute(page, ref, groupId).bundle())
}

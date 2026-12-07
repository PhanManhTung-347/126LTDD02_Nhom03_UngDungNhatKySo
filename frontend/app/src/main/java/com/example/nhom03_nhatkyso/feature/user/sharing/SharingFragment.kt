package com.example.nhom03_nhatkyso.feature.user.sharing

import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.configureToolbar
import com.example.nhom03_nhatkyso.core.ui.rootNav
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.core.validation.ValidationUi
import com.example.nhom03_nhatkyso.databinding.FragmentSharingBinding
import com.example.nhom03_nhatkyso.domain.model.*
import com.example.nhom03_nhatkyso.feature.user.UserShellFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** One Fragment and layout serve the sharing pages. Each navigation entry has its own form state. */
class SharingFragment : BaseBindingFragment<FragmentSharingBinding>(
    R.layout.fragment_sharing, FragmentSharingBinding::bind
) {
    private val route by lazy { SharingRoute.from(arguments) }
    private var draft = ""
    private var type = ShareGroupType.FAMILY
    private var permission = SharePermission.VIEW
    private var groupIds = mutableSetOf<String>()
    private var initialized = false
    private var hadGrant = false
    private var busy = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        savedInstanceState?.let { state ->
            draft = state.getString("draft").orEmpty()
            type = ShareGroupType.entries.firstOrNull { it.name == state.getString("type") } ?: type
            permission = SharePermission.entries.firstOrNull { it.name == state.getString("permission") } ?: permission
            groupIds = state.getStringArrayList("groups").orEmpty().toMutableSet()
            initialized = state.getBoolean("initialized")
            hadGrant = state.getBoolean("hadGrant")
        }
        configureToolbar(binding.toolbar, getString(route.page.title))
        val session = appContainer().session
        binding.sharingEngagement.isVisible = route.page == SharingPage.DETAIL
        if (route.page == SharingPage.DETAIL) {
            route.ref?.let { installSharingEngagement(binding.sharingEngagement, it, ownerOnly = false) }
        }
        if (session != null && session.isLocal && route.page == SharingPage.NOTIFICATIONS) {
            SharingViews(binding, layoutInflater, viewLifecycleOwner).apply {
                hero(getString(R.string.notifications), getString(R.string.share_notice_guest))
            }
            return
        }
        if (session == null || !session.canShare()) {
            showMessage(getString(R.string.share_login_title), getString(R.string.share_login_body)) {
                rootNav().popBackStack()
            }
            return
        }
        SharingViews(binding, layoutInflater, viewLifecycleOwner).paragraph(getString(R.string.share_loading))
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val repository = appContainer().sharingRepository
                    val ref = route.ref
                    val updates = if (ref != null && route.page in
                        setOf(SharingPage.DETAIL, SharingPage.COMMENTS, SharingPage.WRITE)) {
                        repository.observeDetail(session, ref)
                    } else repository.observe(session)
                    val pageUpdates = if (route.page == SharingPage.DETAIL) updates.distinctUntilChanged { old, new ->
                        detailHeader(old) == detailHeader(new)
                    } else updates
                    pageUpdates.collect { render(session, it) }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    binding.shareContent.removeAllViews()
                    binding.footer.isVisible = false
                    SharingViews(binding, layoutInflater, viewLifecycleOwner).paragraph(getString(R.string.share_load_error))
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("draft", draft)
        outState.putString("type", type.name)
        outState.putString("permission", permission.name)
        outState.putStringArrayList("groups", ArrayList(groupIds))
        outState.putBoolean("initialized", initialized)
        outState.putBoolean("hadGrant", hadGrant)
        super.onSaveInstanceState(outState)
    }

    private data class DetailHeader(
        val access: ShareAccess, val body: SharedBody, val groups: List<String>, val archived: Boolean
    )

    private fun detailHeader(state: SharingState): DetailHeader? {
        val shared = (state.sent + state.received).firstOrNull { it.access.ref == route.ref }
        val post = shared ?: state.archived.firstOrNull { it.access.ref == route.ref } ?: return null
        return DetailHeader(post.access, post.body, post.groupNames, shared == null)
    }

    private fun render(session: UserSession, state: SharingState) {
        val scroll = binding.shareScroll.scrollY
        binding.shareContent.removeAllViews()
        binding.footer.isVisible = false
        binding.btnSharePrimary.isEnabled = !busy
        binding.btnSharePrimary.icon = null
        val views = SharingViews(binding, layoutInflater, viewLifecycleOwner)
        val group = state.groups.firstOrNull { it.id == route.groupId }
        val sent = state.sent.firstOrNull { it.access.ref == route.ref }
        val received = state.received.firstOrNull { it.access.ref == route.ref }
        val archive = state.archived.firstOrNull { it.access.ref == route.ref }
        val post = sent ?: received
        val owner = sent != null

        when (route.page) {
            SharingPage.NOTIFICATIONS -> views.notifications(state)
            SharingPage.GROUPS -> views.groups(session, state)
            SharingPage.MEMBERS -> if (group == null) views.unavailable() else views.members(session, state, group)
            SharingPage.CREATE -> views.create(session, state)
            SharingPage.INVITE -> if (group?.owner?.id == session.id) views.invite(group) else views.unavailable()
            SharingPage.INVITATIONS -> views.invitations(state)
            SharingPage.CONFIGURE -> {
                val ref = route.ref
                val title = ref?.let { ownedTitle(session.id, it) }
                if (ref == null || title == null) views.unavailable() else views.configure(session, state, ref, title, sent)
            }
            SharingPage.SENT -> views.posts(state.sent, received = false)
            SharingPage.RECEIVED -> views.posts(state.received, received = true)
            SharingPage.DETAIL -> when {
                post != null -> views.detail(post, owner)
                archive != null -> views.detail(archive, true, archived = true)
                else -> views.unavailable()
            }
            SharingPage.COMMENTS -> when {
                post != null && (owner || post.access.permission != SharePermission.VIEW) ->
                    views.messages(session, post, contribution = false)
                archive != null -> views.messages(session, archive, contribution = false, readOnly = true)
                else -> views.unavailable()
            }
            SharingPage.WRITE -> if (post != null && post.access.permission == SharePermission.WRITE_TOGETHER &&
                post.access.ref.kind == SharedKind.DIARY) views.messages(session, post, contribution = true)
                else views.unavailable()
            SharingPage.STOP -> if (sent == null) views.unavailable() else views.stop(sent)
        }
        val scrollView = binding.shareScroll
        scrollView.post { scrollView.scrollTo(0, scroll) }
    }

    private fun SharingViews.notifications(state: SharingState) {
        val notices = state.notifications
        val unread = notices.filter { it.unread }
        hero(getString(R.string.share_notice_hero), getString(R.string.share_notice_intro))
        if (unread.isNotEmpty()) {
            button(getString(R.string.share_notice_read_all)) {
                submit(SharingAction.ReadNotifications(unread.map { it.id }.toSet()))
            }
        }
        if (notices.isEmpty()) {
            card(getString(R.string.share_notice_empty), getString(R.string.share_notice_empty_body), R.color.nks_soft)
        }
        notices.forEach { notice ->
            val (title, icon, color) = when (notice.kind) {
                ShareNotificationKind.SHARED -> Triple(R.string.share_notice_shared, R.drawable.ic_nks_book, R.color.nks_soft)
                ShareNotificationKind.HEART -> Triple(R.string.share_notice_heart, R.drawable.ic_nks_share_heart, R.color.share_partner_surface)
                ShareNotificationKind.COMMENT -> Triple(R.string.share_notice_comment, R.drawable.ic_nks_share_comment, R.color.share_friends_surface)
                ShareNotificationKind.CONTRIBUTION -> Triple(R.string.share_notice_write, R.drawable.ic_nks_edit, R.color.share_friends_surface)
                ShareNotificationKind.INVITATION -> Triple(R.string.share_notice_invite, R.drawable.ic_nks_share_people, R.color.nks_soft)
            }
            val time = DateUtils.format(notice.createdAt, "HH:mm · dd/MM")
            val subtitle = listOf(notice.subject, time, getString(if (notice.unread) R.string.share_unread else R.string.share_read))
                .filter { it.isNotBlank() }.joinToString(" · ")
            card(getString(title, notice.actorName), subtitle,
                surface = if (notice.unread) color else R.color.nks_white, icon = icon) {
                if (busy) return@card
                val next: () -> Unit = {
                    val ref = notice.ref
                    if (ref == null) openSharing(SharingPage.INVITATIONS)
                    else if (state.sent.any { it.access.ref == ref }) {
                        val destination = if (ref.kind == SharedKind.DIARY) R.id.diaryDetailFragment else R.id.momentDetailFragment
                        rootNav().navigate(destination, Bundle().apply {
                            putString(if (ref.kind == SharedKind.DIARY) "entryId" else "momentId", ref.id)
                        })
                    } else openSharing(SharingPage.DETAIL, ref)
                }
                if (notice.unread) submit(SharingAction.ReadNotifications(setOf(notice.id)), after = next)
                else next()
            }
        }
    }

    private fun SharingViews.groups(session: UserSession, state: SharingState) {
        hero(getString(R.string.share_groups_hero), getString(R.string.share_groups_intro))
        state.groups.filter { it.owner.id == session.id }.forEach { group ->
            val pending = state.pending.count { it.groupId == group.id }
            val description = if (pending > 0) getString(R.string.share_group_count, group.members.size, pending)
            else getString(R.string.share_member_count, group.members.size)
            card(group.name, description, type = group.type) {
                openSharing(SharingPage.MEMBERS, groupId = group.id)
            }
        }
        state.groups.filter { it.owner.id != session.id }.forEach { group ->
            card(group.name, getString(R.string.share_owner, group.owner.name), type = group.type) {
                openSharing(SharingPage.MEMBERS, groupId = group.id)
            }
        }
        card(getString(R.string.share_invites), getString(R.string.share_invitation_count, state.invitations.size)) {
            openSharing(SharingPage.INVITATIONS)
        }
        card(getString(R.string.share_control_title), getString(R.string.share_control_body), R.color.nks_soft)
        primary(getString(R.string.share_create_new)) { openSharing(SharingPage.CREATE) }
    }

    private fun SharingViews.members(session: UserSession, state: SharingState, group: ShareGroup) {
        val canManage = group.owner.id == session.id
        hero(group.name, getString(R.string.share_owner, group.owner.name))
        card(group.owner.name, getString(R.string.share_detail_owner), R.color.nks_soft)
        if (group.members.isEmpty()) paragraph(getString(R.string.share_empty_members))
        group.members.forEach { member ->
            if (canManage) card(member.name, getString(R.string.share_remove)) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(getString(R.string.share_remove_title, member.name))
                    .setMessage(R.string.share_remove_body)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.share_remove) { _, _ ->
                        submit(SharingAction.RemoveMember(group.id, member.id), R.string.share_removed)
                    }.show()
            } else card(member.name, "")
        }
        if (canManage) {
            state.pending.filter { it.groupId == group.id }.forEach {
                card(it.email, getString(R.string.share_pending), R.color.nks_soft)
            }
            paragraph(getString(R.string.share_member_intro))
            primary(getString(R.string.share_invite)) { openSharing(SharingPage.INVITE, groupId = group.id) }
        }
    }

    private fun SharingViews.create(session: UserSession, state: SharingState) {
        hero(getString(R.string.share_create_hero), getString(R.string.share_create_intro))
        val input = field(getString(R.string.share_group_name), getString(R.string.share_group_hint), draft,
            NksValidation.SHARE_GROUP_MAX, validate = NksValidation::shareGroup, update = { draft = it })
        label(getString(R.string.share_group_type))
        ShareGroupType.entries.forEach { choice ->
            card(getString(choice.label), "", type = choice, selected = choice == type) {
                if (!busy) { type = choice; render(session, state) }
            }
        }
        primary(getString(R.string.share_create)) {
            if (ValidationUi.show(input to NksValidation.shareGroup(draft))) {
                submit(SharingAction.CreateGroup(draft, type), back = true)
            }
        }
    }

    private fun SharingViews.invite(group: ShareGroup) {
        hero(getString(R.string.share_invite_hero), getString(R.string.share_invite_intro))
        val input = field(getString(R.string.share_email), getString(R.string.share_email_hint), draft,
            254, email = true, validate = NksValidation::email, update = { draft = it })
        card(getString(R.string.share_invite_note_title), getString(R.string.share_invite_note), R.color.nks_soft)
        primary(getString(R.string.share_send_invite)) {
            if (ValidationUi.show(input to NksValidation.email(draft))) {
                submit(SharingAction.Invite(group.id, draft), R.string.share_invite_sent, back = true)
            }
        }
    }

    private fun SharingViews.invitations(state: SharingState) {
        hero(getString(R.string.share_invites_hero))
        if (state.invitations.isEmpty()) paragraph(getString(R.string.share_invites_empty))
        state.invitations.forEach { invite ->
            card(getString(R.string.share_invited_by, invite.from, invite.groupName),
                getString(R.string.share_invites_intro), R.color.nks_soft)
            button(getString(R.string.share_accept)) {
                submit(SharingAction.Reply(invite.invitation.id, true), R.string.share_accepted)
            }
            button(getString(R.string.share_decline)) {
                submit(SharingAction.Reply(invite.invitation.id, false), R.string.share_declined)
            }
        }
    }

    private fun SharingViews.configure(
        session: UserSession, state: SharingState, ref: SharedRef, title: String, sent: SharedPost?
    ) {
        if (!initialized || (hadGrant && sent == null)) {
            groupIds = sent?.access?.groupIds.orEmpty().toMutableSet()
            permission = sent?.access?.permission ?: SharePermission.VIEW
            initialized = true
            hadGrant = sent != null
        }
        hero(getString(R.string.share_config_hero), title)
        paragraph(getString(R.string.share_config_intro))
        label(getString(R.string.share_receivers))
        val ownGroups = state.groups.filter { it.owner.id == session.id }
        ownGroups.forEach { group ->
            val subtitle = group.members.joinToString { it.name }.ifEmpty { getString(R.string.share_group_empty_pick) }
            card(group.name, subtitle, type = group.type, selected = group.id in groupIds) {
                if (busy) return@card
                if (!groupIds.remove(group.id)) {
                    if (group.members.isEmpty()) {
                        notice(R.string.share_group_empty_pick)
                        return@card
                    }
                    groupIds.add(group.id)
                }
                render(session, state)
            }
        }
        button(getString(R.string.share_manage_groups)) { openSharing(SharingPage.GROUPS) }
        val diary = ref.kind == SharedKind.DIARY
        label(getString(if (diary) R.string.share_permission_diary else R.string.share_permission_moment))
        SharePermission.entries.filter { diary || it != SharePermission.WRITE_TOGETHER }.forEach { choice ->
            val surface = if (choice == SharePermission.WRITE_TOGETHER) R.color.share_friends_surface else R.color.nks_soft
            card(getString(choice.label), getString(choice.description), surface, selected = choice == permission) {
                if (!busy) { permission = choice; render(session, state) }
            }
        }
        card(getString(R.string.share_privacy_title), getString(R.string.share_privacy_body), R.color.nks_soft)
        button(getString(if (sent == null) R.string.share_only_me else R.string.share_stop)) {
            if (sent == null) rootNav().popBackStack() else openSharing(SharingPage.STOP, ref)
        }
        primary(getString(R.string.share_apply)) {
            if (groupIds.isEmpty()) notice(R.string.share_pick_group)
            else submit(SharingAction.Apply(ref, groupIds.toSet(), permission), R.string.share_applied, back = true)
        }
    }

    private fun SharingViews.posts(posts: List<SharedPost>, received: Boolean) {
        hero(getString(if (received) R.string.share_received_hero else R.string.share_sent_hero))
        button(getString(if (received) R.string.share_sent else R.string.share_received)) {
            val nav = rootNav()
            if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
                val next = if (received) SharingPage.SENT else SharingPage.RECEIVED
                nav.navigate(R.id.sharingFragment, SharingRoute(next).bundle(),
                    NavOptions.Builder().setPopUpTo(R.id.sharingFragment, true).build())
            }
        }
        posts.forEachIndexed { index, post ->
            val groups = post.groupNames.joinToString()
            val subtitle = if (received) getString(R.string.share_byline, post.access.owner.name, groups)
            else getString(R.string.share_byline, groups, getString(post.access.permission.label))
            val icon = if (post.access.ref.kind == SharedKind.DIARY) R.drawable.ic_nks_book else R.drawable.ic_nks_camera
            val palette = listOf(R.color.nks_soft, R.color.share_friends_surface, R.color.share_partner_surface)
            card(post.body.title, subtitle, palette[index % palette.size], icon = icon) {
                openSharing(SharingPage.DETAIL, post.access.ref)
            }
        }
        if (received) {
            if (posts.isEmpty()) paragraph(getString(R.string.share_received_empty))
            card(getString(R.string.share_received_note_title), getString(R.string.share_received_note), R.color.nks_soft)
        } else {
            card(getString(R.string.share_sent_note_title), getString(R.string.share_sent_note), R.color.nks_soft)
            button(getString(R.string.share_open_diaries)) { openDiaries() }
            button(getString(R.string.share_groups)) { openSharing(SharingPage.GROUPS) }
        }
    }

    private fun SharingViews.detail(post: SharedPost, owner: Boolean, archived: Boolean = false) {
        val ref = post.access.ref
        val permission = post.access.permission
        val author = post.access.owner.name
        val groupNames = post.groupNames.joinToString()
        hero(post.body.title, if (owner) getString(R.string.share_detail_owner)
            else getString(R.string.share_byline, author, groupNames))
        post.body.photoUris.forEach(::photo)
        val kind = if (ref.kind == SharedKind.DIARY) R.string.share_diary_kind else R.string.share_moment_kind
        val meta = listOfNotNull(DateUtils.format(post.body.createdAt, "d 'tháng' M, yyyy"), post.body.mood).joinToString(" · ")
        caption(meta)
        card(getString(if (archived) R.string.share_history else kind),
            getString(if (archived) R.string.share_history_note else permission.label),
            if (archived) R.color.share_friends_surface else R.color.nks_soft, icon = R.drawable.ic_nks_share_people)
        if (post.body.body.isNotBlank()) body(post.body.body)
        if (owner && !archived) primary(getString(R.string.share_manage)) { openSharing(SharingPage.CONFIGURE, ref) }
    }

    private fun SharingViews.messages(
        session: UserSession, post: SharedPost, contribution: Boolean, readOnly: Boolean = false
    ) {
        val subtitle = if (contribution) getString(R.string.share_contribute_hero)
        else getString(R.string.share_thread_count, post.comments.size)
        hero(post.body.title, subtitle)
        if (contribution) {
            card(getString(R.string.share_contribute_notice), getString(R.string.share_contribute_info), R.color.nks_soft)
        } else {
            if (post.comments.isEmpty()) {
                card(getString(R.string.share_comments_empty), getString(R.string.share_thread_prompt),
                    R.color.share_friends_surface, icon = R.drawable.ic_nks_share_comment)
            }
            post.comments.forEach(::comment)
        }
        if (readOnly) return
        val label = getString(if (contribution) R.string.share_contribute_label else R.string.share_comment_label)
        val hint = getString(if (contribution) R.string.share_contribute_hint else R.string.share_comment_hint)
        val max = if (contribution) NksValidation.NOTE_MAX else NksValidation.SHARE_COMMENT_MAX
        val input = field(label, hint, draft, max, multiline = true,
            validate = { NksValidation.shareMessage(it, contribution) }, update = { draft = it })
        if (contribution) caption(getString(R.string.share_contribute_author, session.displayName))
        binding.btnSharePrimary.setIconResource(if (contribution) R.drawable.ic_nks_edit else R.drawable.ic_nks_share_send)
        primary(getString(if (contribution) R.string.share_contribute_save else R.string.share_comment_send)) {
            if (ValidationUi.show(input to NksValidation.shareMessage(draft, contribution))) {
                submit(SharingAction.SendMessage(post.access.ref, draft, contribution),
                    if (contribution) R.string.share_contribution_saved else R.string.share_comment_sent,
                    back = contribution)
            }
        }
    }

    private fun SharingViews.stop(post: SharedPost) {
        hero(getString(R.string.share_stop_hero), post.body.title)
        card(getString(R.string.share_stop_notice), getString(R.string.share_stop_info), R.color.nks_soft)
        paragraph(getString(R.string.share_stop_note))
        button(getString(R.string.share_keep)) { rootNav().popBackStack() }
        primary(getString(R.string.share_stop)) {
            submit(SharingAction.Revoke(post.access.ref), R.string.share_stopped, back = true)
        }
    }

    private fun SharingViews.unavailable() {
        hero(getString(R.string.share_access_hero))
        card(getString(R.string.share_access_changed), getString(R.string.share_access_info), R.color.nks_soft)
        primary(getString(R.string.share_access_return)) { rootNav().popBackStack() }
    }

    private fun ownedTitle(userId: String, ref: SharedRef): String? = when (ref.kind) {
        SharedKind.DIARY -> appContainer().diaryRepository.entries.value.firstOrNull {
            it.id == ref.id && it.userId == userId && !it.isDeleted && !it.isDraft
        }?.title
        SharedKind.MOMENT -> appContainer().momentRepository.entries.value.firstOrNull {
            it.id == ref.id && it.userId == userId && !it.isDeleted
        }?.title
    }

    private fun openDiaries() {
        val nav = rootNav()
        val shell = nav.getBackStackEntry(R.id.userShellFragment)
        shell.savedStateHandle[UserShellFragment.OPEN_DIARY_TAB] = true
        nav.popBackStack(R.id.userShellFragment, false)
    }

    private fun submit(
        action: SharingAction,
        success: Int? = null,
        back: Boolean = false,
        after: () -> Unit = {}
    ) {
        if (busy) return
        val session = appContainer().session ?: return
        busy = true
        binding.btnSharePrimary.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                appContainer().sharingRepository.execute(session, action)
                if (action is SharingAction.SendMessage) {
                    draft = ""
                    binding.shareContent.findViewById<android.widget.EditText>(R.id.shareInput)?.setText("")
                }
                if (success != null) notice(success)
                if (action is SharingAction.SendMessage || back) {
                    context?.getSystemService<InputMethodManager>()?.hideSoftInputFromWindow(binding.root.windowToken, 0)
                }
                if (back) rootNav().popBackStack()
                after()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(getString(R.string.share_error), error.message ?: getString(R.string.share_load_error))
            } finally {
                busy = false
                view?.let { binding.btnSharePrimary.isEnabled = true }
            }
        }
    }

    private fun notice(text: Int) {
        Snackbar.make(requireActivity().findViewById(R.id.nav_host_root), text, Snackbar.LENGTH_SHORT).show()
    }
}

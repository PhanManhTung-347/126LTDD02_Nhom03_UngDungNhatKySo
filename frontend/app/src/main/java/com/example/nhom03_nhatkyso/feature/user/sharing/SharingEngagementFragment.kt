package com.example.nhom03_nhatkyso.feature.user.sharing

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.BaseBindingFragment
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.dp
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.databinding.FragmentSharingEngagementBinding
import com.example.nhom03_nhatkyso.databinding.ViewSharingCommentBinding
import com.example.nhom03_nhatkyso.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** One independently observed discussion for diary, moment and received content. */
class SharingEngagementFragment : BaseBindingFragment<FragmentSharingEngagementBinding>(
    R.layout.fragment_sharing_engagement, FragmentSharingEngagementBinding::bind
) {
    private var sendingHeart = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ref = SharingRoute.from(arguments).ref ?: return
        val session = appContainer().session ?: return
        if (!session.canShare()) return
        val ownerOnly = arguments?.getBoolean("ownerOnly") == true
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                appContainer().sharingRepository.observeDetail(session, ref)
                    .map { state ->
                        val active = state.sent.firstOrNull { it.access.ref == ref }
                            ?: state.received.firstOrNull { !ownerOnly && it.access.ref == ref }
                        val archived = state.archived.firstOrNull { it.access.ref == ref }
                        active to archived.takeIf { active == null }
                    }
                    .distinctUntilChanged()
                    .catch { emit(null to null) }
                    .collect { (active, archived) -> render(session, active ?: archived, archived != null) }
            }
        }
    }

    private fun render(session: UserSession, post: SharedPost?, archived: Boolean) {
        val ui = binding
        ui.root.isVisible = post != null
        if (post == null) return
        val ref = post.access.ref
        val owner = post.access.owner.id == session.id
        val interact = !archived && (owner || post.access.permission != SharePermission.VIEW)
        val write = !archived && ref.kind == SharedKind.DIARY && post.access.permission == SharePermission.WRITE_TOGETHER

        ui.contributionSection.isVisible = write || post.contributions.isNotEmpty()
        ui.btnContribute.isVisible = write
        ui.btnContribute.setOnClickListener { openSharing(SharingPage.WRITE, ref) }
        renderMessages(ui.contributions, post.contributions)

        ui.discussion.isVisible = interact || archived
        ui.discussionTitle.setText(if (archived) R.string.share_history else R.string.share_discussion)
        ui.btnHeart.isVisible = interact
        ui.btnHeart.isEnabled = !sendingHeart
        ui.btnHeart.text = getString(if (post.liked) R.string.share_remove_heart else R.string.share_hearts, post.hearts)
        ui.btnHeart.isSelected = post.liked
        val polish = com.example.nhom03_nhatkyso.core.ui.PolishUi(requireContext())
        polish.styleButton(ui.btnHeart, false,
            if (post.liked) com.example.nhom03_nhatkyso.core.ui.PolishUi.rose else com.example.nhom03_nhatkyso.core.ui.PolishUi.muted,
            if (post.liked) com.example.nhom03_nhatkyso.core.ui.PolishUi.roseSoft else com.example.nhom03_nhatkyso.core.ui.PolishUi.background)
        ui.btnHeart.text = "${if (post.liked) "Đã thích" else "Thả tim"} · ${post.hearts}"
        ui.btnHeart.setOnClickListener { sendHeart(session, ref) }
        ui.btnComments.text = getString(R.string.share_comments_count, post.comments.size)
        polish.styleButton(ui.btnComments, false,
            com.example.nhom03_nhatkyso.core.ui.PolishUi.navy,
            com.example.nhom03_nhatkyso.core.ui.PolishUi.background)
        polish.styleButton(ui.btnContribute, false,
            com.example.nhom03_nhatkyso.core.ui.PolishUi.teal, android.graphics.Color.WHITE)
        ui.btnComments.setOnClickListener { openSharing(SharingPage.COMMENTS, ref) }
        ui.emptyComments.isVisible = post.comments.isEmpty()
        ui.emptyComments.setText(if (archived) R.string.share_comments_empty else R.string.share_comment_first)
        renderMessages(ui.comments, post.comments.takeLast(3))
    }

    private fun renderMessages(container: LinearLayout, messages: List<SharedMessage>) {
        container.removeAllViews()
        messages.forEach { message ->
            val item = sharingMessageView(layoutInflater, container, message)
            container.addView(item, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
    }

    private fun sendHeart(session: UserSession, ref: SharedRef) {
        if (sendingHeart) return
        sendingHeart = true
        binding.btnHeart.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                appContainer().sharingRepository.execute(session, SharingAction.ToggleHeart(ref))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showMessage(getString(R.string.share_error), error.message.orEmpty())
            } finally {
                sendingHeart = false
                if (view != null) binding.btnHeart.isEnabled = true
            }
        }
    }
}

internal fun Fragment.installSharingEngagement(host: FragmentContainerView, ref: SharedRef, ownerOnly: Boolean) {
    if (childFragmentManager.findFragmentById(host.id) != null || childFragmentManager.isStateSaved) return
    val content = SharingEngagementFragment().apply {
        arguments = SharingRoute(SharingPage.DETAIL, ref).bundle().apply { putBoolean("ownerOnly", ownerOnly) }
    }
    childFragmentManager.commit {
        setReorderingAllowed(true)
        add(host.id, content)
    }
}

internal fun sharingMessageView(inflater: LayoutInflater, parent: LinearLayout, data: SharedMessage): View {
    val row = ViewSharingCommentBinding.inflate(inflater, parent, false)
    row.avatarInitial.text = data.author.name.trim().split(Regex("\\s+")).takeLast(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "?" }
    row.author.text = data.author.name
    row.postedAt.text = DateUtils.format(data.createdAt, "HH:mm · dd/MM")
    row.message.text = data.text
    if (data.contribution) row.root.setBackgroundResource(R.drawable.bg_polish_surface)
    return row.root
}

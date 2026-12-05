package com.example.nhom03_nhatkyso.feature.user.sharing

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.PolishUi
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.core.ui.showMessage
import com.example.nhom03_nhatkyso.domain.model.*
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class SharingDraftPicker(
    private val fragment: Fragment,
    private val kind: SharedKind,
    private val originalRef: SharedRef?,
    private val saved: Bundle?,
    parent: LinearLayout,
    index: Int
) {
    private val ui = PolishUi(fragment.requireContext())
    private val groups = saved?.getStringArrayList("shareDraft.groups")?.toMutableSet() ?: mutableSetOf()
    private var permission = SharePermission.entries.firstOrNull {
        it.name == saved?.getString("shareDraft.permission")
    } ?: SharePermission.INTERACT
    private var changed = saved?.getBoolean("shareDraft.changed") ?: false
    private var loaded = false
    private var currentState: SharingState? = null
    private var dialog: BottomSheetDialog? = null
    private val title = ui.text("Chỉ mình tôi", 14f, true)
    private val subtitle = ui.text("Đang chuẩn bị nhóm chia sẻ…", 12f, false, PolishUi.muted)
    private val host = ui.row().apply {
        setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14))
        background = ui.shape(Color.WHITE, 18, PolishUi.line)
        minimumHeight = ui.dp(76)
        ui.ripple(this)
    }

    init {
        host.addView(ui.icon(R.drawable.ic_polish_lock))
        val labels = ui.column().apply { ui.add(this, title); ui.add(this, subtitle, 4) }
        host.addView(labels, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
        host.addView(ui.icon(R.drawable.ic_nks_next, PolishUi.muted, Color.WHITE, 32))
        parent.addView(host, index, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = ui.dp(12); bottomMargin = ui.dp(12)
        })
        host.setOnClickListener { if (loaded) show() else load() }
        fragment.viewLifecycleOwner.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) { dialog?.dismiss(); dialog = null }
        })
        load()
    }

    private fun label(value: SharePermission) = when (value) {
        SharePermission.VIEW -> "Chỉ xem"
        SharePermission.INTERACT -> "Xem và tương tác"
        SharePermission.WRITE_TOGETHER -> "Viết cùng nhật ký"
    }

    private fun load() {
        val session = fragment.appContainer().session
        if (!session.canShare()) {
            subtitle.text = "Đăng nhập tài khoản để chia sẻ"; host.isEnabled = false; return
        }
        host.isEnabled = false
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            try {
                val state = fragment.appContainer().sharingRepository.observe(checkNotNull(session)).first()
                if (!changed && saved?.getBoolean("shareDraft.loaded") != true) {
                    state.sent.firstOrNull { it.access.ref == originalRef }?.access?.let {
                        groups.addAll(it.groupIds); permission = it.permission
                    }
                }
                currentState = state; loaded = true; renderSummary(state)
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { subtitle.text = "Chưa tải được nhóm · Chạm để thử lại" }
            finally { host.isEnabled = true }
        }
    }

    private fun renderSummary(state: SharingState) {
        title.text = if (groups.isEmpty()) "Chỉ mình tôi" else state.groups.filter { it.id in groups }.joinToString { it.name }
        subtitle.text = if (groups.isEmpty()) "Riêng tư · Chạm để chọn người được xem" else "${label(permission)} · Chạm để thay đổi"
        host.contentDescription = "${title.text}. ${subtitle.text}"
    }

    private fun show() {
        if (dialog?.isShowing == true) return
        val session = fragment.appContainer().session ?: return
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            try {
                val state = fragment.appContainer().sharingRepository.observe(session).first()
                currentState = state
                val available = state.groups.filter { it.owner.id == session.id }
                val pending = groups.toMutableSet()
                var privateMode = pending.isEmpty()
                var pendingPermission = permission
                val sheet = BottomSheetDialog(fragment.requireContext())
                dialog = sheet
                val shell = ui.column().apply {
                    background = ui.shape(Color.WHITE, 28)
                    clipToOutline = true
                }
                val handle = View(ui.context).apply { background = ui.shape(PolishUi.line, 2) }
                shell.addView(handle, LinearLayout.LayoutParams(ui.dp(36), ui.dp(4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL; topMargin = ui.dp(12); bottomMargin = ui.dp(20)
                })
                val header = ui.row().apply { setPadding(ui.dp(20), 0, ui.dp(20), 0) }
                header.addView(ui.icon(R.drawable.ic_polish_lock, PolishUi.teal, PolishUi.soft, 48))
                header.addView(ui.column().apply {
                    ui.add(this, ui.text("Chia sẻ riêng tư", 22f, true))
                    ui.add(this, ui.text("Bạn quyết định ai được xem", 12f, false, PolishUi.muted), 4)
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
                shell.addView(header)
                val scroll = ScrollView(ui.context).apply { isFillViewport = false; isVerticalScrollBarEnabled = false }
                val body = ui.column().apply { setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(12)) }
                scroll.addView(body)
                shell.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
                val choices = ui.column()
                val permissions = ui.column()
                fun renderPermissions() {
                    permissions.removeAllViews()
                    val options = listOf(
                        Triple(SharePermission.VIEW, R.drawable.ic_polish_eye, "Đọc nội dung và xem ảnh"),
                        Triple(SharePermission.INTERACT, R.drawable.ic_nks_share_comment, "Thả tim và bình luận dưới bài"),
                        Triple(SharePermission.WRITE_TOGETHER, R.drawable.ic_polish_write, "Bổ sung câu chuyện, giữ nguyên bản gốc")
                    ).filter { kind == SharedKind.DIARY || it.first != SharePermission.WRITE_TOGETHER }
                    options.forEach { (value, icon, description) ->
                        ui.add(permissions, ui.choice(label(value), description, icon,
                            selected = !privateMode && pendingPermission == value, enabled = !privateMode) {
                            pendingPermission = value; renderPermissions()
                        }, 10)
                    }
                }
                fun renderGroups() {
                    choices.removeAllViews()
                    ui.add(choices, ui.choice("Chỉ mình tôi", "Giữ kỷ niệm trong không gian riêng", R.drawable.ic_polish_lock, privateMode) {
                        privateMode = true; pending.clear(); renderGroups(); renderPermissions()
                    })
                    ui.add(choices, ui.text("CHIA SẺ VỚI NHÓM", 11f, true, PolishUi.muted), 22)
                    if (available.isEmpty()) ui.add(choices, ui.text("Chưa có nhóm. Tạo nhóm và mời thành viên trong mục Cá nhân → Nhóm chia sẻ.", 13f, false, PolishUi.muted), 12)
                    available.forEach { group ->
                        val count = group.members.size
                        ui.add(choices, ui.choice(group.name,
                            if (count == 0) "Đang chờ thành viên chấp nhận" else "$count thành viên đã tham gia",
                            R.drawable.ic_polish_group, !privateMode && group.id in pending,
                            enabled = count > 0, multiple = true) {
                            privateMode = false
                            if (!pending.add(group.id)) pending.remove(group.id)
                            if (pending.isEmpty()) privateMode = true
                            renderGroups(); renderPermissions()
                        }, 10)
                    }
                }
                body.addView(choices)
                ui.add(body, ui.text("QUYỀN CỦA NGƯỜI NHẬN", 11f, true, PolishUi.muted), 24)
                body.addView(permissions)
                ui.add(body, ui.text("Chỉ thành viên đã chấp nhận lời mời mới nhận được nội dung.", 12f, false, PolishUi.muted), 16)
                renderGroups(); renderPermissions()
                val footer = ui.column().apply {
                    setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(16))
                    background = ColorDrawable(Color.WHITE)
                }
                ui.add(footer, ui.button("Áp dụng lựa chọn") {
                    groups.clear(); if (!privateMode) groups.addAll(pending)
                    permission = pendingPermission; changed = true
                    renderSummary(state); sheet.dismiss()
                })
                shell.addView(footer)
                ViewCompat.setOnApplyWindowInsetsListener(shell) { v, insets ->
                    val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                    v.setPadding(0, 0, 0, bottom); insets
                }
                sheet.setContentView(shell)
                sheet.setOnDismissListener { dialog = null }
                sheet.setOnShowListener {
                    val frame = sheet.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                    frame?.let {
                        it.background = ColorDrawable(Color.TRANSPARENT)
                        it.layoutParams = it.layoutParams.apply {
                            height = (fragment.resources.displayMetrics.heightPixels * .88f).toInt()
                        }
                        BottomSheetBehavior.from(it).apply { skipCollapsed = true; this.state = BottomSheetBehavior.STATE_EXPANDED }
                    }
                    ViewCompat.requestApplyInsets(shell)
                }
                sheet.show()
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { fragment.showMessage("Chưa mở được chia sẻ", error.message.orEmpty()) }
        }
    }

    suspend fun apply(ref: SharedRef) {
        if (!changed) return
        check(loaded) { "Chưa tải xong nhóm chia sẻ." }
        val c = fragment.appContainer(); val session = checkNotNull(c.session)
        if (groups.isEmpty()) {
            if (c.sharingRepository.observe(session).first().sent.any { it.access.ref == ref })
                c.sharingRepository.execute(session, SharingAction.Revoke(ref))
        } else c.sharingRepository.execute(session, SharingAction.Apply(ref, groups.toSet(), permission))
        changed = false
    }
    fun save(out: Bundle) {
        out.putStringArrayList("shareDraft.groups", ArrayList(groups))
        out.putString("shareDraft.permission", permission.name)
        out.putBoolean("shareDraft.changed", changed); out.putBoolean("shareDraft.loaded", loaded)
    }
}

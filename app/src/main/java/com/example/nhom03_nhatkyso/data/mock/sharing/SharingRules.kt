package com.example.nhom03_nhatkyso.data.mock.sharing

import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.*
import java.util.UUID

internal fun SharingStore.snapshot(
    person: SharePerson,
    diaries: List<DiaryEntry>,
    moments: List<MomentEntry>
): SharingState {
    val visibleGroups = groups.filter { it.owner.id == person.id || it.members.any { member -> member.id == person.id } }
    val ownIds = visibleGroups.filter { it.owner.id == person.id }.map { it.id }.toSet()
    val posts = grants.mapNotNull { access ->
        val isOwner = access.owner.id == person.id
        val recipientGroups = visibleGroups.filter {
            it.id in access.groupIds && (isOwner || person.id in access.recipientsByGroup[it.id].orEmpty())
        }
        if (!isOwner && recipientGroups.isEmpty()) return@mapNotNull null
        val body = bodyFor(access.ref, access.owner.id, diaries, moments) ?: return@mapNotNull null
        val mayInteract = isOwner || access.permission != SharePermission.VIEW
        val allMessages = messages.filter { it.ref == access.ref }
        val reactions = hearts.filter { it.ref == access.ref }
        SharedPost(
            access.copy(groupIds = recipientGroups.map { it.id }.toSet(), recipientsByGroup = emptyMap()),
            body,
            recipientGroups.map { it.name },
            if (mayInteract) allMessages.filterNot { it.contribution } else emptyList(),
            allMessages.filter { it.contribution },
            if (mayInteract) reactions.size else 0,
            mayInteract && reactions.any { it.userId == person.id }
        )
    }.sortedByDescending { it.body.createdAt }
    val archived = messages.groupBy { it.ref }.mapNotNull { (ref, saved) ->
        if (grants.any { it.ref == ref }) return@mapNotNull null
        val body = bodyFor(ref, person.id, diaries, moments) ?: return@mapNotNull null
        SharedPost(ShareAccess(ref, person, emptySet(), SharePermission.VIEW), body, emptyList(),
            saved.filterNot { it.contribution }, saved.filter { it.contribution }, 0, false)
    }
    val invites = invitations.filter { it.email == person.email }.mapNotNull { invite ->
        groups.firstOrNull { it.id == invite.groupId }?.let {
            ShareInviteCard(invite, it.name, it.owner.name)
        }
    }
    return SharingState(
        visibleGroups,
        invites,
        invitations.filter { it.groupId in ownIds },
        posts.filter { it.access.owner.id == person.id },
        posts.filterNot { it.access.owner.id == person.id },
        archived,
        visibleNotifications(person, posts, invites)
    )
}

private fun SharingStore.bodyFor(
    ref: SharedRef, ownerId: String, diaries: List<DiaryEntry>, moments: List<MomentEntry>
): SharedBody? {
    if (ownerId.startsWith("demo:")) return demoBodies[ref]
    return when (ref.kind) {
        SharedKind.DIARY -> diaries.firstOrNull {
            it.id == ref.id && it.userId == ownerId && !it.isDeleted && !it.isDraft
        }?.let { SharedBody(it.title, it.content, it.createdAt, it.mood, it.photoUris) }
        SharedKind.MOMENT -> moments.firstOrNull {
            it.id == ref.id && it.userId == ownerId && !it.isDeleted
        }?.let { SharedBody(it.title, it.note, it.createdAt, it.mood, listOf(it.photoUri)) }
    }
}

internal fun SharingStore.applyAction(
    person: SharePerson,
    action: SharingAction,
    diaries: List<DiaryEntry>,
    moments: List<MomentEntry>
): SharingStore {
    fun ownGroup(id: String): ShareGroup = groups.firstOrNull { it.id == id && it.owner.id == person.id }
        ?: error("Bạn không có quyền quản lý nhóm này.")

    fun canInteract(ref: SharedRef, write: Boolean = false) {
        val state = snapshot(person, diaries, moments)
        val post = (state.sent + state.received).firstOrNull { it.access.ref == ref }
            ?: error("Quyền truy cập đã thay đổi.")
        val permission = post.access.permission
        require(if (write) ref.kind == SharedKind.DIARY && permission == SharePermission.WRITE_TOGETHER
            else post.access.owner.id == person.id || permission != SharePermission.VIEW) {
            "Bạn không có quyền thực hiện thao tác này."
        }
    }

    val updated = when (action) {
        is SharingAction.ReadNotifications -> copy(notifications = notifications.map {
            if (it.notice.id in action.ids && it.belongsTo(person)) it.copy(notice = it.notice.copy(unread = false))
            else it
        })
        is SharingAction.CreateGroup -> {
            NksValidation.requireValid(NksValidation.shareGroup(action.name))
            val name = NksValidation.clean(action.name)
            require(groups.none { it.owner.id == person.id && it.name.equals(name, ignoreCase = true) }) {
                "Tên nhóm đã được sử dụng."
            }
            copy(groups = groups + ShareGroup(UUID.randomUUID().toString(), name, action.type, person, emptyList()))
        }
        is SharingAction.Invite -> {
            val group = ownGroup(action.groupId)
            NksValidation.requireValid(NksValidation.email(action.email))
            val email = NksValidation.emailKey(action.email)
            require(email != person.email) { "Bạn đã là chủ nhóm." }
            require(group.members.none { it.email == email }) { "Người này đã là thành viên." }
            require(invitations.none { it.groupId == group.id && it.email == email }) {
                "Email này đã có lời mời đang chờ."
            }
            copy(invitations = invitations + ShareInvitation(UUID.randomUUID().toString(), group.id, email))
        }
        is SharingAction.Reply -> {
            val invite = invitations.firstOrNull { it.id == action.invitationId && it.email == person.email }
                ?: error("Lời mời đã được xử lý hoặc đã hết hiệu lực.")
            copy(
                invitations = invitations - invite,
                groups = if (action.accept) groups.map {
                    if (it.id == invite.groupId && it.members.none { member -> member.id == person.id })
                        it.copy(members = it.members + person)
                    else it
                } else groups
            )
        }
        is SharingAction.RemoveMember -> {
            val group = ownGroup(action.groupId)
            require(group.members.any { it.id == action.memberId }) { "Thành viên không còn trong nhóm." }
            copy(
                groups = groups.map {
                    if (it.id == group.id) it.copy(members = it.members.filterNot { member -> member.id == action.memberId })
                    else it
                },
                grants = grants.map { grant ->
                    val recipients = grant.recipientsByGroup[group.id] ?: return@map grant
                    grant.copy(recipientsByGroup = grant.recipientsByGroup +
                        (group.id to (recipients - action.memberId)))
                }
            )
        }
        is SharingAction.Apply -> {
            require(bodyFor(action.ref, person.id, diaries, moments) != null) { "Nội dung không còn khả dụng." }
            require(action.groups.isNotEmpty()) { "Chọn ít nhất một nhóm hoặc giữ riêng tư." }
            val recipients = action.groups.associateWith { id -> ownGroup(id).members.map { it.id }.toSet() }
            require(recipients.values.none { it.isEmpty() }) { "Mỗi nhóm được chọn cần ít nhất một thành viên đã chấp nhận." }
            require(action.ref.kind == SharedKind.DIARY || action.permission != SharePermission.WRITE_TOGETHER) {
                "Quyền viết cùng chỉ dùng cho nhật ký."
            }
            copy(grants = grants.filterNot { it.ref == action.ref && it.owner.id == person.id } +
                ShareAccess(action.ref, person, action.groups.toSet(), action.permission, recipients))
        }
        is SharingAction.Revoke -> {
            require(grants.any { it.ref == action.ref && it.owner.id == person.id }) { "Nội dung đang ở chế độ riêng tư." }
            copy(grants = grants.filterNot { it.ref == action.ref && it.owner.id == person.id })
        }
        is SharingAction.ToggleHeart -> {
            canInteract(action.ref)
            val heart = ShareHeart(action.ref, person.id)
            copy(hearts = if (heart in hearts) hearts - heart else hearts + heart)
        }
        is SharingAction.SendMessage -> {
            canInteract(action.ref, action.contribution)
            NksValidation.requireValid(NksValidation.shareMessage(action.text, action.contribution))
            copy(messages = messages + SharedMessage(action.ref, person, NksValidation.clean(action.text),
                System.currentTimeMillis(), action.contribution))
        }
    }
    return updated.withNotifications(this, person, action)
}

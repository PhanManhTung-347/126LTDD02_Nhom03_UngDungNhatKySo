package com.example.nhom03_nhatkyso.data.mock.sharing

import com.example.nhom03_nhatkyso.domain.model.*
import java.util.UUID

internal data class StoredShareNotification(
    val target: String,
    val notice: ShareNotification,
    val subjectId: String = ""
) {
    fun belongsTo(person: SharePerson) = target == "user:${person.id}" || target == "email:${person.email}"
}

internal fun SharingStore.visibleNotifications(
    person: SharePerson, posts: List<SharedPost>, invites: List<ShareInviteCard>
): List<ShareNotification> = notifications.asSequence().filter { it.belongsTo(person) }
    .mapNotNull { record ->
        val notice = record.notice
        val subject = if (notice.kind == ShareNotificationKind.INVITATION) {
            invites.firstOrNull { it.invitation.id == record.subjectId }?.groupName
        } else posts.firstOrNull { it.access.ref == notice.ref }?.body?.title
        subject?.let { notice.copy(subject = it) }
    }.sortedByDescending { it.createdAt }.toList()

internal fun SharingStore.seedNotifications(person: SharePerson): SharingStore {
    val now = System.currentTimeMillis()
    val posts = grants.filter { access ->
        access.ref in demoBodies && access.recipientsByGroup.values.any { person.id in it }
    }.mapIndexed { index, access ->
        notice("user:${person.id}", ShareNotificationKind.SHARED, access.owner.name, access.ref,
            time = now - (index + 1) * 1_800_000L)
    }
    val demoInvites = invitations.filter { it.email == person.email && it.groupId.startsWith("demo-invite:") }
        .mapNotNull { invitation ->
            groups.firstOrNull { it.id == invitation.groupId }?.let { group ->
                notice("email:${person.email}", ShareNotificationKind.INVITATION, group.owner.name,
                    subjectId = invitation.id, time = now - 600_000L)
            }
        }
    return copy(notificationSeeds = notificationSeeds + person.id).appendNotices(posts + demoInvites)
}

internal fun SharingStore.withNotifications(
    previous: SharingStore, actor: SharePerson, action: SharingAction
): SharingStore {
    val events = when (action) {
        is SharingAction.Invite -> {
            val invitation = invitations.last()
            listOf(notice("email:${invitation.email}", ShareNotificationKind.INVITATION, actor.name,
                subjectId = invitation.id))
        }
        is SharingAction.Apply -> {
            val prior = previous.grants.firstOrNull { it.ref == action.ref && it.owner.id == actor.id }
                ?.recipientsByGroup?.values.orEmpty().flatten().toSet()
            val added = grants.last().recipientsByGroup.values.flatten().toSet() - prior - actor.id
            added.filterNot { it.startsWith("demo:") }.map {
                notice("user:$it", ShareNotificationKind.SHARED, actor.name, action.ref)
            }
        }
        is SharingAction.ToggleHeart -> {
            val heart = ShareHeart(action.ref, actor.id)
            if (heart !in hearts) return this
            ownerNotice(actor, action.ref, ShareNotificationKind.HEART)
        }
        is SharingAction.SendMessage -> ownerNotice(actor, action.ref,
            if (action.contribution) ShareNotificationKind.CONTRIBUTION else ShareNotificationKind.COMMENT)
        else -> emptyList()
    }
    return appendNotices(events)
}

private fun SharingStore.ownerNotice(
    actor: SharePerson, ref: SharedRef, kind: ShareNotificationKind
): List<StoredShareNotification> {
    val owner = grants.firstOrNull { it.ref == ref }?.owner ?: return emptyList()
    if (owner.id == actor.id || owner.id.startsWith("demo:")) return emptyList()
    val target = "user:${owner.id}"
    if (kind == ShareNotificationKind.HEART &&
        notifications.any { it.target == target && it.notice.ref == ref &&
            it.notice.kind == kind && it.subjectId == actor.id }) return emptyList()
    return listOf(notice(target, kind, actor.name, ref, subjectId = actor.id))
}

private fun SharingStore.appendNotices(events: List<StoredShareNotification>): SharingStore {
    if (events.isEmpty()) return this
    val updated = (notifications + events).groupBy { it.target }.values.flatMap { it.takeLast(80) }
    return copy(notifications = updated)
}

private fun notice(
    target: String,
    kind: ShareNotificationKind,
    actor: String,
    ref: SharedRef? = null,
    subjectId: String = "",
    time: Long = System.currentTimeMillis()
) = StoredShareNotification(target, ShareNotification(UUID.randomUUID().toString(), kind, actor, time, ref), subjectId)

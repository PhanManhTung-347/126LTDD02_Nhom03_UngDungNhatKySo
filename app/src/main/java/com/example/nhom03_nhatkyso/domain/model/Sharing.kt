package com.example.nhom03_nhatkyso.domain.model

enum class SharedKind { DIARY, MOMENT }
enum class SharePermission { VIEW, INTERACT, WRITE_TOGETHER }
enum class ShareGroupType { FAMILY, FRIENDS, PARTNER }

data class SharedRef(val kind: SharedKind, val id: String)
data class SharePerson(val id: String, val name: String, val email: String)
data class ShareGroup(
    val id: String,
    val name: String,
    val type: ShareGroupType,
    val owner: SharePerson,
    val members: List<SharePerson>
)

data class ShareInvitation(val id: String, val groupId: String, val email: String)
data class ShareInviteCard(val invitation: ShareInvitation, val groupName: String, val from: String)

data class ShareAccess(
    val ref: SharedRef,
    val owner: SharePerson,
    val groupIds: Set<String>,
    val permission: SharePermission,
    val recipientsByGroup: Map<String, Set<String>> = emptyMap()
)

// This projection deliberately excludes location, activity, and other entries.
data class SharedBody(
    val title: String,
    val body: String,
    val createdAt: Long,
    val mood: String?,
    val photoUris: List<String>
)

data class SharedMessage(
    val ref: SharedRef,
    val author: SharePerson,
    val text: String,
    val createdAt: Long,
    val contribution: Boolean
)

data class SharedPost(
    val access: ShareAccess,
    val body: SharedBody,
    val groupNames: List<String>,
    val comments: List<SharedMessage>,
    val contributions: List<SharedMessage>,
    val hearts: Int,
    val liked: Boolean
)

enum class ShareNotificationKind { SHARED, HEART, COMMENT, CONTRIBUTION, INVITATION }

data class ShareNotification(
    val id: String,
    val kind: ShareNotificationKind,
    val actorName: String,
    val createdAt: Long,
    val ref: SharedRef? = null,
    val subject: String = "",
    val unread: Boolean = true
)

data class SharingState(
    val groups: List<ShareGroup>,
    val invitations: List<ShareInviteCard>,
    val pending: List<ShareInvitation>,
    val sent: List<SharedPost>,
    val received: List<SharedPost>,
    val archived: List<SharedPost>,
    val notifications: List<ShareNotification> = emptyList()
)

sealed interface SharingAction {
    data class ReadNotifications(val ids: Set<String>) : SharingAction
    data class CreateGroup(val name: String, val type: ShareGroupType) : SharingAction
    data class Invite(val groupId: String, val email: String) : SharingAction
    data class Reply(val invitationId: String, val accept: Boolean) : SharingAction
    data class RemoveMember(val groupId: String, val memberId: String) : SharingAction
    data class Apply(val ref: SharedRef, val groups: Set<String>, val permission: SharePermission) : SharingAction
    data class Revoke(val ref: SharedRef) : SharingAction
    data class ToggleHeart(val ref: SharedRef) : SharingAction
    data class SendMessage(val ref: SharedRef, val text: String, val contribution: Boolean) : SharingAction
}

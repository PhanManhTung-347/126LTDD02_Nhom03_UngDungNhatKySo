package com.example.nhom03_nhatkyso.data.mock.sharing

import com.example.nhom03_nhatkyso.domain.model.*
import org.json.JSONArray
import org.json.JSONObject

internal data class ShareHeart(val ref: SharedRef, val userId: String)

internal data class SharingStore(
    val groups: List<ShareGroup> = emptyList(),
    val invitations: List<ShareInvitation> = emptyList(),
    val grants: List<ShareAccess> = emptyList(),
    val messages: List<SharedMessage> = emptyList(),
    val hearts: Set<ShareHeart> = emptySet(),
    val seeded: Set<String> = emptySet(),
    val notifications: List<StoredShareNotification> = emptyList(),
    val notificationSeeds: Set<String> = emptySet(),
    val demoBodies: Map<SharedRef, SharedBody> = emptyMap()
) {
    fun encode() = JSONObject()
        .put("groups", groups.toJson { group ->
            JSONObject().put("id", group.id).put("name", group.name).put("type", group.type.name)
                .put("owner", group.owner.json()).put("members", group.members.toJson { it.json() })
        })
        .put("invites", invitations.toJson {
            JSONObject().put("id", it.id).put("group", it.groupId).put("email", it.email)
        })
        .put("grants", grants.toJson {
            it.ref.json().put("owner", it.owner.json()).put("groups", JSONArray(it.groupIds))
                .put("permission", it.permission.name)
                .put("recipients", JSONObject().apply {
                    it.recipientsByGroup.forEach { (group, members) -> put(group, JSONArray(members)) }
                })
        })
        .put("messages", messages.toJson {
            it.ref.json().put("author", it.author.json()).put("text", it.text)
                .put("time", it.createdAt).put("contribution", it.contribution)
        })
        .put("hearts", hearts.toJson { it.ref.json().put("user", it.userId) })
        .put("seeded", JSONArray(seeded))
        .put("notificationSeeds", JSONArray(notificationSeeds))
        .put("notifications", notifications.toJson {
            val notice = it.notice
            (notice.ref?.json() ?: JSONObject()).put("id", notice.id).put("type", notice.kind.name)
                .put("actor", notice.actorName).put("time", notice.createdAt).put("unread", notice.unread)
                .put("target", it.target).put("subjectId", it.subjectId)
        })
        .put("demo", demoBodies.entries.toJson { (ref, body) ->
            ref.json().put("title", body.title).put("body", body.body).put("time", body.createdAt)
                .put("mood", body.mood.orEmpty()).put("photos", JSONArray(body.photoUris))
        })
        .toString()

    companion object {
        fun decode(raw: String): SharingStore {
            val json = JSONObject(raw)
            return SharingStore(
                groups = json.objects("groups") {
                    ShareGroup(getString("id"), getString("name"), ShareGroupType.valueOf(getString("type")),
                        getJSONObject("owner").person(), objects("members") { person() })
                },
                invitations = json.objects("invites") {
                    ShareInvitation(getString("id"), getString("group"), getString("email"))
                },
                grants = json.objects("grants") {
                    ShareAccess(ref(), getJSONObject("owner").person(), strings("groups").toSet(),
                        SharePermission.valueOf(getString("permission")), getJSONObject("recipients").let { recipients ->
                            recipients.keys().asSequence().associateWith { recipients.strings(it).toSet() }
                        })
                },
                messages = json.objects("messages") {
                    SharedMessage(ref(), getJSONObject("author").person(), getString("text"), getLong("time"),
                        getBoolean("contribution"))
                },
                hearts = json.objects("hearts") { ShareHeart(ref(), getString("user")) }.toSet(),
                seeded = json.strings("seeded").toSet(),
                notificationSeeds = if (json.has("notificationSeeds")) json.strings("notificationSeeds").toSet() else emptySet(),
                notifications = if (json.has("notifications")) json.objects("notifications") {
                    StoredShareNotification(
                        getString("target"),
                        ShareNotification(getString("id"), ShareNotificationKind.valueOf(getString("type")),
                            getString("actor"), getLong("time"), if (has("entry")) ref() else null,
                            unread = getBoolean("unread")),
                        optString("subjectId")
                    )
                } else emptyList(),
                demoBodies = json.objects("demo") {
                    ref() to SharedBody(getString("title"), getString("body"), getLong("time"),
                        getString("mood").ifBlank { null }, strings("photos"))
                }.toMap()
            )
        }
    }
}

private fun SharedRef.json() = JSONObject().put("kind", kind.name).put("entry", id)
private fun JSONObject.ref() = SharedRef(SharedKind.valueOf(getString("kind")), getString("entry"))
private fun SharePerson.json() = JSONObject().put("id", id).put("name", name).put("email", email)
private fun JSONObject.person() = SharePerson(getString("id"), getString("name"), getString("email"))
private fun <T> Iterable<T>.toJson(mapper: (T) -> JSONObject) =
    JSONArray().also { result -> forEach { result.put(mapper(it)) } }
private fun <T> JSONObject.objects(key: String, decode: JSONObject.() -> T): List<T> =
    getJSONArray(key).let { array -> List(array.length()) { array.getJSONObject(it).decode() } }
private fun JSONObject.strings(key: String): List<String> =
    getJSONArray(key).let { array -> List(array.length(), array::getString) }

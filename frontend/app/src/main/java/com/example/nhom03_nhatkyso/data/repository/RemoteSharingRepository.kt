package com.example.nhom03_nhatkyso.data.repository

import android.content.Context
import android.net.Uri
import com.example.nhom03_nhatkyso.data.remote.ApiFailure
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.remote.json
import com.example.nhom03_nhatkyso.data.repository.sync.DiarySyncRepository
import com.example.nhom03_nhatkyso.domain.model.*
import com.example.nhom03_nhatkyso.domain.repository.SharingRepository
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal class RemoteSharingRepository(
    context: Context,
    private val sessions: BackendSessionManager,
    private val sync: DiarySyncRepository,
    private val local: SharingRepository,
    private val currentUser: () -> UserSession?
) : SharingRepository {
    private val cache = context.applicationContext.cacheDir
    private val actionGate = Mutex()
    // Keep a generated message ID for retries of a request with ambiguous network outcome.
    private val pendingMessageIds = linkedMapOf<Pair<String, SharingAction.SendMessage>, String>()

    override fun observe(session: UserSession): Flow<SharingState> =
        if (isRemote(session)) updates(session, null) else local.observe(session)

    override fun observeDetail(session: UserSession, ref: SharedRef): Flow<SharingState> =
        if (isRemote(session)) updates(session, ref) else local.observeDetail(session, ref)

    private fun updates(session: UserSession, ref: SharedRef?): Flow<SharingState> = flow {
        val images = if (ref == null) null else File(cache, "share-${UUID.randomUUID()}")
        try {
            while (currentUser()?.id == session.id) {
                // Clear expired/revoked content, including image references, on authorization failure.
                val next = try {
                    load(session.id, ref, images)
                } catch (failure: ApiFailure) {
                    if (failure.status !in setOf(401, 403, 404, 429) && failure.status < 500) throw failure
                    emptyState()
                } catch (_: IOException) {
                    emptyState()
                }
                check(currentUser()?.id == session.id) { "Phiên đăng nhập đã đổi." }
                emit(next)
                delay(8_000)
            }
            emit(emptyState())
        } finally {
            // Paths are valid for the visible screen only. Never import them into the user's Room.
            images?.deleteRecursively()
        }
    }.distinctUntilChanged()

    private suspend fun load(owner: String, ref: SharedRef?, images: File?): SharingState {
        val state = call(owner, "GET", "/api/sharing/state?limit=60").json()
        suspend fun posts(key: String): List<SharedPost> = buildList {
            for (card in state.objects(key)) {
                val currentRef = card.getJSONObject("access").getJSONObject("ref").ref()
                if (currentRef == ref) {
                    try {
                        val detail = call(owner, "GET", "/api/sharing/posts/${id(currentRef.id)}").json()
                        add(post(detail, owner, images))
                    } catch (failure: ApiFailure) {
                        if (failure.status != 404) throw failure
                    }
                } else {
                    add(post(card, owner, null))
                }
            }
        }
        return SharingState(
            groups = state.objects("groups").map { group ->
                ShareGroup(group.getString("id"), group.getString("name"), ShareGroupType.valueOf(group.getString("type")),
                    group.getJSONObject("owner").person(), group.objects("members").map { it.person() })
            },
            invitations = state.objects("invitations").map {
                ShareInviteCard(it.getJSONObject("invitation").invitation(), it.getString("groupName"), it.getString("from"))
            },
            pending = state.objects("pending").map { it.invitation() },
            sent = posts("sent"), received = posts("received"), archived = posts("archived"),
            notifications = state.objects("notifications").map {
                ShareNotification(it.getString("id"), ShareNotificationKind.valueOf(it.getString("kind")),
                    it.getString("actorName"), it.getLong("createdAt"), it.optJSONObject("ref")?.ref(),
                    it.optString("subject"), it.getBoolean("unread"))
            }
        )
    }

    private suspend fun post(row: JSONObject, viewer: String, photos: File?): SharedPost {
        val access = row.getJSONObject("access")
        val body = row.getJSONObject("body")
        val recipients = access.optJSONObject("recipientsByGroup")?.let { members ->
            members.keys().asSequence().associateWith { group -> members.strings(group).toSet() }
        }.orEmpty()
        return SharedPost(
            ShareAccess(access.getJSONObject("ref").ref(), access.getJSONObject("owner").person(),
                access.strings("groupIds").toSet(), SharePermission.valueOf(access.getString("permission")), recipients),
            SharedBody(body.getString("title"), body.getString("body"), body.getLong("createdAt"),
                body.optString("mood").takeIf { it.isNotBlank() }, if (photos == null) emptyList()
                else body.strings("mediaIds").mapNotNull { loadPhoto(viewer, photos, it) }),
            row.strings("groupNames"), row.objects("comments").map { it.message() }.asReversed(),
            row.objects("contributions").map { it.message() }.asReversed(), row.getInt("hearts"), row.getBoolean("liked")
        )
    }

    private suspend fun loadPhoto(owner: String, dir: File, mediaId: String): String? {
        val file = File(dir, id(mediaId))
        return withContext(Dispatchers.IO) {
            if (!file.isFile) {
                val bytes = try {
                    sessions.downloadMedia(owner, mediaId)
                } catch (failure: ApiFailure) {
                    if (failure.status in setOf(403, 404)) return@withContext null
                    throw failure
                }
                check(dir.isDirectory || dir.mkdirs()) { "Không tạo được cache ảnh chia sẻ." }
                file.writeBytes(bytes)
            }
            Uri.fromFile(file).toString()
        }
    }

    override suspend fun execute(session: UserSession, action: SharingAction) {
        if (!isRemote(session)) {
            local.execute(session, action)
            return
        }
        actionGate.withLock {
            val owner = session.id
            check(currentUser()?.id == owner) { "Phiên đăng nhập đã đổi." }
            when (action) {
                is SharingAction.CreateGroup -> call(owner, "POST", "/api/sharing/groups",
                    json("name" to action.name, "type" to action.type.name))
                is SharingAction.Invite -> call(owner, "POST", "/api/sharing/groups/${id(action.groupId)}/invitations",
                    json("email" to action.email))
                is SharingAction.Reply -> call(owner, "PATCH", "/api/sharing/invitations/${id(action.invitationId)}",
                    json("accept" to action.accept))
                is SharingAction.RemoveMember -> call(owner, "DELETE",
                    "/api/sharing/groups/${id(action.groupId)}/members/${id(action.memberId)}")
                is SharingAction.Apply -> {
                    sync.synchronize(owner) {}
                    val item = id(action.ref.id)
                    val published = call(owner, "GET", "/api/items/$item").json()
                    check(!published.getBoolean("isDeleted") && published.getString("kind") == action.ref.kind.name &&
                        published.optJSONObject("data")?.optBoolean("isDraft") != true &&
                        !sync.isQueued(owner, action.ref.kind.name, item)) {
                        "Đồng bộ bản ghi xong rồi hãy cấp quyền chia sẻ."
                    }
                    call(owner, "PUT", "/api/sharing/posts/$item/grants",
                        json("groupIds" to JSONArray(action.groups.toList()), "permission" to action.permission.name))
                }
                is SharingAction.Revoke -> call(owner, "DELETE", "/api/sharing/posts/${id(action.ref.id)}/grants")
                is SharingAction.ToggleHeart -> {
                    val path = "/api/sharing/posts/${id(action.ref.id)}"
                    val liked = call(owner, "GET", path).json().getBoolean("liked")
                    call(owner, "PUT", "$path/heart", json("active" to !liked))
                }
                is SharingAction.SendMessage -> {
                    val key = owner to action
                    val messageId = pendingMessageIds.getOrPut(key) { UUID.randomUUID().toString() }
                    if (pendingMessageIds.size > 100) pendingMessageIds.remove(pendingMessageIds.keys.first())
                    call(owner, "POST", "/api/sharing/posts/${id(action.ref.id)}/messages",
                        json("messageId" to messageId, "text" to action.text, "contribution" to action.contribution))
                    pendingMessageIds.remove(key)
                }
                is SharingAction.ReadNotifications -> action.ids.map(String::toLong).chunked(100).forEach { ids ->
                    call(owner, "PATCH", "/api/notifications/read", json("ids" to JSONArray(ids)))
                }
            }
        }
    }

    private fun isRemote(session: UserSession) = !session.isLocal && session.role == UserRole.USER
    private fun id(value: String) = UUID.fromString(value).toString()
    private suspend fun call(owner: String, method: String, path: String, body: JSONObject? = null) =
        sessions.signed(owner, method, path, body)
    private fun JSONObject.objects(name: String): List<JSONObject> =
        optJSONArray(name)?.let { array -> List(array.length()) { array.getJSONObject(it) } }.orEmpty()
    private fun JSONObject.strings(name: String): List<String> =
        optJSONArray(name)?.let { array -> List(array.length()) { array.getString(it) } }.orEmpty()
    private fun JSONObject.person() = SharePerson(getString("id"), getString("name"), optString("email"))
    private fun JSONObject.ref() = SharedRef(SharedKind.valueOf(getString("kind")), getString("id"))
    private fun JSONObject.invitation() = ShareInvitation(getString("id"), getString("groupId"), getString("email"))
    private fun JSONObject.message() = SharedMessage(getJSONObject("ref").ref(), getJSONObject("author").person(),
        getString("text"), getLong("createdAt"), getBoolean("contribution"))
    private fun emptyState() = SharingState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
}

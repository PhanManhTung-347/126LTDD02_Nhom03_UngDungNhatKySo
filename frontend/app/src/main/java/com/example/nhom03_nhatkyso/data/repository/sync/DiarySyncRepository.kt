package com.example.nhom03_nhatkyso.data.repository.sync

import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.SyncCursorEntity
import com.example.nhom03_nhatkyso.data.local.room.entity.SyncOutboxEntity
import com.example.nhom03_nhatkyso.data.local.room.entity.SyncVersionEntity
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.remote.json
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal class DiarySyncRepository(
    private val push: DiaryPushSync,
    private val pull: DiaryPullSync,
    private val store: RoomPersonalStore,
    private val sessions: BackendSessionManager
) {
    private val mutex = Mutex()

    suspend fun synchronize(ownerId: String, onPushCompleted: (DiaryPushResult) -> Unit): DiaryPullResult =
        mutex.withLock {
            onPushCompleted(push.push(ownerId))
            pull.pull(ownerId)
        }

    suspend fun enrollExisting(owner: String): Int = mutex.withLock {
        store.write {
            store.db.withTransaction {
                val dao = store.db.sync()
                val before = dao.queuedCount(owner)
                val outbox = PersonalOutbox(store)
                val rows = PersonalSyncRows(store)
                suspend fun unsynced(kind: String, id: String) =
                    dao.getVersion(owner, kind, id) == null && dao.latestOperation(owner, kind, id) == null

                store.categories.value.filter { it.userId == owner }.forEach {
                    if (unsynced("CATEGORY", it.id)) rows.queue(it)
                }
                store.diaries.value.filter { it.userId == owner && !it.isDeleted }.forEach { entry ->
                    if (unsynced("DIARY", entry.id)) outbox.enqueue(owner, "DIARY", entry.id, false,
                        json("title" to entry.title, "content" to entry.content, "mood" to entry.mood,
                            "createdAt" to entry.createdAt, "isDraft" to entry.isDraft),
                        entry.photoUris, SimpleDateFormat("yyyy-MM-dd", Locale.US).format(entry.createdAt))
                }
                val activities = store.activities.value.filter { it.userId == owner && !it.isDeleted && it.endedAt != null }
                activities.forEach { if (unsynced("ACTIVITY", it.id)) rows.queue(it) }
                val finishedIds = activities.map { it.id }.toSet()
                store.points.value.filter { it.userId == owner && it.activityId in finishedIds }.forEach {
                    if (unsynced("GPS", rows.pointId(it))) rows.queue(it)
                }
                store.moments.value.filter { it.userId == owner && !it.isDeleted }.forEach {
                    if (unsynced("MOMENT", it.id)) rows.queue(it)
                }
                store.profiles.value.firstOrNull { it.userId == owner }?.let {
                    if (unsynced("PROFILE", owner)) rows.queue(it)
                }
                dao.queuedCount(owner) - before
            }
        }
    }

    suspend fun blocked(owner: String) = store.write { store.db.sync().blocked(owner) }

    suspend fun isQueued(owner: String, kind: String, id: String) =
        store.write { store.db.sync().latestOperation(owner, kind, id) != null }

    suspend fun queuedCount(owner: String) = store.write { store.db.sync().queuedCount(owner) }

    suspend fun <T> withSyncLock(task: suspend () -> T): T = mutex.withLock { task() }

    suspend fun pullOnly(owner: String) = mutex.withLock { pull.pull(owner) }

    // Fetch current server version even if a different version was included in the original 409.
    suspend fun resolve(owner: String, row: SyncOutboxEntity, choice: String) = mutex.withLock {
        require(row.ownerId == owner)
        val blocked = store.write { store.db.sync().firstItemOperation(owner, row.remoteId) }
        check(blocked?.operationId == row.operationId && blocked.state == "BLOCKED") {
            "Hàng đợi đã thay đổi. Hãy mở lại danh sách."
        }
        val code = blocked.problem.orEmpty().substringBefore(':')
        val cloud = when (code) {
            "duplicate_day" -> {
                check(choice == "server" && row.kind == "DIARY") {
                    "Hãy sao chép nội dung cần giữ. Sau đó chọn bản trên máy chủ và chỉnh lại bản ghi đó."
                }
                null
            }
            "stale_version" -> sessions.signed(owner, "GET", "/api/items/${UUID.fromString(row.remoteId)}").json()
            else -> {
                check(choice == "local") { "Chỉ bỏ bản cục bộ khi có xung đột phiên bản hoặc trùng ngày." }
                null
            }
        }
        val serverVersion = cloud?.getLong("version")
        if (cloud != null) {
            check(cloud.getString("id") == row.remoteId && cloud.getString("kind") == row.kind)
        }
        store.write {
            val sync = store.db.sync()
            store.db.withTransaction {
                check(sync.firstItemOperation(owner, row.remoteId) == blocked)
                if (choice == "server") {
                    if (code == "duplicate_day") {
                        check(store.moments.value.none { it.userId == owner && it.diaryId == row.remoteId && !it.isDeleted } &&
                            store.activities.value.none { it.userId == owner && it.diaryId == row.remoteId && !it.isDeleted }) {
                            "Nhật ký còn khoảnh khắc hoặc hoạt động liên kết. Hãy chuyển liên kết trước."
                        }
                        store.db.diaries().deleteLocal(row.remoteId, owner)
                    } else {
                        // A non-null version lets pull replace a same-ID local row with no prior acknowledgement.
                        sync.putVersion(SyncVersionEntity(owner, row.kind, row.remoteId, 0))
                    }
                    sync.removeItemOperations(owner, row.kind, row.remoteId)
                    sync.putCursor(SyncCursorEntity("PERSONAL:$owner", 0))
                } else {
                    val latest = requireNotNull(sync.latestOperation(owner, row.kind, row.remoteId))
                    val payload = JSONObject(latest.payload)
                    val base = serverVersion ?: JSONObject(blocked.payload).getLong("baseVersion")
                    val nextId = UUID.randomUUID().toString()
                    payload.remove("wire")
                    payload.put("operationId", nextId)
                    payload.put("baseVersion", base)
                    payload.put("afterOperationId", JSONObject.NULL)
                    sync.removeItemOperations(owner, row.kind, row.remoteId)
                    sync.enqueue(latest.copy(seq = 0, operationId = nextId, payload = payload.toString(),
                        state = "PENDING", problem = null))
                }
            }
            store.publishCurrent()
        }
    }
}

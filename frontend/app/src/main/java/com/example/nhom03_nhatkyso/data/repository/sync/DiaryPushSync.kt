package com.example.nhom03_nhatkyso.data.repository.sync

import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import com.example.nhom03_nhatkyso.data.remote.DiaryMediaSync
import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.data.remote.ApiFailure
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.remote.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

internal data class DiaryPushResult(
    val sent: Int,
    val waiting: Int,
    val firstProblem: String?
)

internal class DiaryPushSync(
    private val store: RoomPersonalStore,
    private val sessions: BackendSessionManager,
    private val media: DiaryMediaSync
) {
    private val pushGate = Mutex()

    suspend fun push(ownerId: String): DiaryPushResult = pushGate.withLock {
        val itemIds = store.write { store.db.sync().itemIdsInQueue(ownerId) }

        var sent = 0
        var waiting = 0
        var firstProblem: String? = null

        for (itemId in itemIds) {
            while (true) {
                val operation = store.write {
                    store.db.sync().firstItemOperation(ownerId, itemId)
                } ?: break

                if (operation.state == "BLOCKED") {
                    waiting++
                    if (firstProblem == null) {
                        firstProblem = operation.problem
                            ?: "Có nhật ký đang chờ xử lý xung đột."
                    }
                    break
                }

                val wire = try {
                    prepareRequest(operation)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (error is ApiFailure &&
                        (error.status in listOf(401, 403, 429) || error.status >= 500)
                    ) {
                        throw error
                    }

                    waiting++
                    if (firstProblem == null) {
                        firstProblem = error.message ?: "Chưa tải được ảnh nhật ký."
                    }
                    break
                } ?: continue

                val reply = try {
                    send(operation, wire)
                } catch (error: ApiFailure) {
                    if (error.status !in listOf(400, 404, 409, 413, 422)) {
                        throw error
                    }

                    val code = error.problem().optString("title")
                    val problem = if (
                        error.status == 409 &&
                        code == "stale_version"
                    ) {
                        "Bản ghi đã thay đổi trên máy chủ. Bản chỉnh sửa trên máy được giữ lại."
                    } else {
                        error.message ?: "Máy chủ chưa chấp nhận thay đổi."
                    }

                    store.write {
                        store.db.sync().updateState(
                            ownerId, operation.operationId, "BLOCKED", "$code: $problem"
                        )
                    }

                    waiting++
                    if (firstProblem == null) firstProblem = problem
                    break
                }

                check(reply.getString("id") == operation.remoteId) {
                    "Server trả về mã nhật ký khác với yêu cầu."
                }

                val version = reply.getLong("version")
                check(version > 0) { "Server trả về phiên bản không hợp lệ." }

                acknowledge(operation, version)
                sent++
            }
        }

        DiaryPushResult(sent, waiting, firstProblem)
    }

    private suspend fun send(operation: SyncOutboxEntity, wire: JSONObject): JSONObject {
        val owner = operation.ownerId
        try {
            return sessions.signed(owner, "POST", "/api/sync/changes", wire).json()
        } catch (failure: ApiFailure) {
            if (failure.problem().optString("title") != "missing_media") throw failure
        }
        val sources = JSONObject(operation.payload).getJSONArray("photoUris")
        val expected = wire.getJSONArray("mediaIds")
        val refreshed = linkedSetOf<String>()
        for (index in 0 until sources.length()) {
            refreshed.add(media.upload(owner, sources.getString(index), refresh = true))
        }
        if (refreshed.toList() != List(expected.length()) { expected.getString(it) }) {
            throw ApiFailure(409, json("title" to "media_changed",
                "detail" to "Ảnh nguồn đã đổi. Giữ bản cục bộ và chọn lại ảnh.").toString())
        }
        return sessions.signed(owner, "POST", "/api/sync/changes", wire).json()
    }

    private suspend fun prepareRequest(operation: SyncOutboxEntity): JSONObject? {
        check(operation.state == "PENDING" || operation.state == "SENDING") {
            "Trạng thái đồng bộ không hợp lệ."
        }

        val draft = JSONObject(operation.payload)
        draft.optJSONObject("wire")?.let { return it }

        val deleted = draft.getBoolean("delete")
        val mediaIds = linkedSetOf<String>()

        if (!deleted) {
            val photoUris = draft.getJSONArray("photoUris")
            for (index in 0 until photoUris.length()) {
                mediaIds.add(media.upload(operation.ownerId, photoUris.getString(index)))
            }
        }

        val request = JSONObject().apply {
            put("operationId", operation.operationId)
            put("id", operation.remoteId)
            put("kind", operation.kind)
            put("baseVersion", draft.getLong("baseVersion"))
            put("delete", deleted)
            put("localDay", if (deleted) JSONObject.NULL else draft.opt("localDay") ?: JSONObject.NULL)
            put("data", if (deleted) JSONObject.NULL else draft.getJSONObject("data"))
            put("mediaIds", JSONArray(mediaIds.toList()))
        }

        draft.put("wire", request)

        return store.write {
            store.db.withTransaction {
                val sync = store.db.sync()
                val current = sync.firstItemOperation(
                    operation.ownerId, operation.remoteId
                )

                // Nếu bài đã được sửa lúc đang tải ảnh, đọc lại yêu cầu mới.
                if (current != operation) return@withTransaction null

                check(
                    sync.saveSendingPayload(
                        operation.ownerId, operation.operationId, draft.toString()
                    ) == 1
                ) {
                    "Không lưu được yêu cầu gửi nhật ký."
                }

                request
            }
        }
    }

    private suspend fun acknowledge(operation: SyncOutboxEntity, version: Long) {
        store.write {
            store.db.withTransaction {
                val sync = store.db.sync()
                val successor = sync.firstItemOperation(
                    operation.ownerId, operation.remoteId, operation.seq
                )

                if (successor != null) {
                    val draft = JSONObject(successor.payload)
                    check(
                        successor.state == "PENDING" &&
                                draft.optString("afterOperationId") == operation.operationId
                    ) {
                        "Thứ tự yêu cầu của nhật ký đã thay đổi."
                    }

                    draft.put("baseVersion", version)
                    draft.put("afterOperationId", JSONObject.NULL)

                    check(
                        sync.replacePendingPayload(
                            successor.ownerId, successor.operationId, draft.toString()
                        ) == 1
                    ) {
                        "Không cập nhật được phiên bản cho yêu cầu tiếp theo."
                    }
                }

                sync.putVersion(
                    SyncVersionEntity(
                        operation.ownerId, operation.kind, operation.remoteId, version
                    )
                )
                sync.removeOperation(operation.ownerId, operation.operationId)
            }
        }
    }
}

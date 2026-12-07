package com.example.nhom03_nhatkyso.data.repository.sync

import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.SyncOutboxEntity
import com.example.nhom03_nhatkyso.data.remote.json
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class PersonalOutbox(private val store: RoomPersonalStore) {
    /** The caller holds the Room write transaction. */
    suspend fun enqueue(
        ownerId: String, kind: String, id: String, deleted: Boolean,
        data: JSONObject?, photos: List<String> = emptyList(), day: String? = null
    ) {
        val sync = store.db.sync()
        val latest = sync.latestOperation(ownerId, kind, id)

        // PENDING chỉ dành cho thao tác chưa được gửi lên server.
        val pending = latest?.takeIf { it.state == PENDING }
        val latestPayload = latest?.let { JSONObject(it.payload) }

        val baseVersion = when {
            pending != null -> latestPayload
                ?.takeUnless { it.isNull("baseVersion") }
                ?.getLong("baseVersion")
            latest != null -> null
            else -> sync.getVersion(ownerId, kind, id) ?: 0L
        }

        val afterOperationId = if (pending != null) {
            latestPayload
                ?.takeUnless { it.isNull("afterOperationId") }
                ?.getString("afterOperationId")
        } else {
            latest?.operationId
        }

        // Nếu bản mới chưa từng gửi đã bị xóa, hủy yêu cầu tạo.
        // Nhật ký xóa mềm vẫn được giữ trong Room cho màn Thùng rác.
        if (deleted && baseVersion == 0L && afterOperationId == null) {
            if (pending != null) {
                sync.removeOperation(ownerId, pending.operationId)
            }
            return
        }

        val operationId = pending?.operationId ?: UUID.randomUUID().toString()
        val payload = json(
            "operationId" to operationId, "id" to id, "kind" to kind,
            "baseVersion" to baseVersion, "delete" to deleted,
            "localDay" to (latestPayload?.takeUnless { it.isNull("localDay") }?.getString("localDay") ?: day),
            "data" to data.takeUnless { deleted }, "afterOperationId" to afterOperationId,
            "photoUris" to JSONArray(if (deleted) emptyList<String>() else photos)
        ).toString()
        if (pending != null) {
            check(sync.replacePendingPayload(ownerId, operationId, payload) == 1) {
                "Không cập nhật được yêu cầu đồng bộ đang chờ."
            }
        } else {
            sync.enqueue(
                SyncOutboxEntity(
                    operationId = operationId,
                    ownerId = ownerId,
                    remoteId = id,
                    kind = kind,
                    payload = payload
                )
            )
        }
    }

    private companion object { const val PENDING = "PENDING" }
}

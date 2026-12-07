package com.example.nhom03_nhatkyso.data.repository

import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.remote.json
import com.example.nhom03_nhatkyso.data.repository.sync.DiarySyncRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class CloudBackup(
    val id: String, val status: String, val createdAt: String, val bytes: Long
) {
    val ready get() = status == "READY"
}

internal data class CloudBackupList(val version: Long, val entries: List<CloudBackup>)
internal data class CloudDevice(val id: String, val name: String, val seen: String, val revoked: Boolean)
internal data class CloudUsage(val dataBytes: Long, val quotaBytes: Long)
internal data class CleanupResult(val count: Int, val bytes: Long, val more: Boolean)
internal data class CloudRestoreResult(val restored: Int, val waiting: Int)

internal class CloudToolsRepository(
    private val sessions: BackendSessionManager,
    private val sync: DiarySyncRepository,
    private val activityRepository: ActivityRepository
) {
    suspend fun backups(owner: String): CloudBackupList {
        val data = call(owner, "GET", "/api/backups").json()
        return CloudBackupList(data.getLong("syncVersion"), objects(data.getJSONArray("items")).map {
            CloudBackup(it.getString("id"), it.getString("status"), it.getString("createdAt"), it.getLong("byteCount"))
        })
    }

    suspend fun create(owner: String) {
        prepare(owner)
        sync.withSyncLock {
            requireIdle(owner)
            call(owner, "POST", "/api/backups")
        }
    }

    suspend fun prepareRestore(owner: String): CloudBackupList {
        prepare(owner)
        return backups(owner)
    }

    suspend fun restore(owner: String, id: String, expectedVersion: Long): CloudRestoreResult {
        val restored = sync.withSyncLock {
            requireIdle(owner)
            call(owner, "POST", "/api/backups/${uuid(id)}/restore",
                json("expectedSyncVersion" to expectedVersion)).json().getInt("restored")
        }
        // Restore has already succeeded on the server. Present a pull failure separately.
        val waiting = try {
            sync.pullOnly(owner).waiting
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            -1
        }
        return CloudRestoreResult(restored, waiting)
    }

    suspend fun devices(owner: String): List<CloudDevice> = objects(JSONArray(call(owner, "GET", "/api/devices").body)).map {
        CloudDevice(it.getString("id"), it.getString("deviceName"), it.getString("seenAt"), !it.isNull("revokedAt"))
    }

    suspend fun revoke(owner: String, id: String) {
        call(owner, "DELETE", "/api/devices/${uuid(id)}")
    }

    suspend fun changePassword(owner: String, current: String, next: String) {
        checkNoActivity(owner)
        call(owner, "POST", "/api/auth/change-password", json("currentPassword" to current, "newPassword" to next))
    }

    suspend fun usage(owner: String): CloudUsage {
        val data = call(owner, "GET", "/api/media/usage").json()
        return CloudUsage(data.getLong("usedBytes"), data.getLong("quotaBytes"))
    }

    suspend fun cleanup(owner: String, dryRun: Boolean): CleanupResult {
        val data = call(owner, "POST", "/api/media/cleanup", json("dryRun" to dryRun)).json()
        return if (dryRun) CleanupResult(data.getInt("eligibleFiles"), data.getLong("eligibleBytes"), data.getBoolean("hasMore"))
        else CleanupResult(data.getInt("deletedFiles"), data.getLong("freedBytes"), data.getBoolean("hasMore"))
    }

    private suspend fun prepare(owner: String) {
        checkNoActivity(owner)
        val pulled = sync.synchronize(owner) {}
        check(pulled.waiting == 0) { "Có dữ liệu đang chờ áp dụng. Hãy xử lý đồng bộ trước." }
        requireIdle(owner)
    }

    private suspend fun requireIdle(owner: String) {
        checkNoActivity(owner)
        check(sync.queuedCount(owner) == 0) { "Còn thay đổi trên máy. Hãy đồng bộ và xử lý mục bị chặn trước." }
    }

    private fun checkNoActivity(owner: String) {
        check(activityRepository.entries.value.none { it.userId == owner && !it.isDeleted && it.endedAt == null }) {
            "Hãy lưu hoặc hủy hoạt động đang ghi trước."
        }
    }

    private suspend fun call(owner: String, method: String, path: String, body: JSONObject? = null) =
        sessions.signed(owner, method, path, body)
    private fun uuid(value: String) = UUID.fromString(value)
    private fun objects(array: JSONArray) = List(array.length()) { array.getJSONObject(it) }
}

package com.example.nhom03_nhatkyso.data.repository

import android.net.Uri
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.remote.json
import org.json.JSONArray
import org.json.JSONObject

internal class AdminApiRepository(private val sessions: BackendSessionManager) {
    suspend fun overview(owner: String) = getObject(owner, "/api/admin/overview")

    suspend fun accounts(owner: String, query: String, offset: Int, limit: Int, locked: Boolean?): JSONArray {
        val path = Uri.parse("/api/admin/accounts").buildUpon()
            .appendQueryParameter("query", query)
            .appendQueryParameter("offset", offset.toString())
            .appendQueryParameter("limit", limit.toString())
        locked?.let { path.appendQueryParameter("locked", it.toString()) }
        return getArray(owner, path.build().toString())
    }

    suspend fun setLocked(owner: String, id: String, locked: Boolean, reason: String) {
        sessions.signed(owner, "PUT", "/api/admin/accounts/$id/lock", json("locked" to locked, "reason" to reason))
    }

    suspend fun account(owner: String, id: String) = getObject(owner, "/api/admin/accounts/$id")

    suspend fun revokeDevice(owner: String, accountId: String, sessionId: String) {
        sessions.signed(owner, "DELETE", "/api/admin/accounts/$accountId/devices/$sessionId")
    }

    suspend fun audit(owner: String, limit: Int, before: Long?, keyword: String): JSONArray {
        val path = Uri.parse("/api/admin/audit").buildUpon().appendQueryParameter("limit", limit.toString())
        before?.let { path.appendQueryParameter("before", it.toString()) }
        if (keyword.isNotBlank()) path.appendQueryParameter("q", keyword)
        return getArray(owner, path.build().toString())
    }

    suspend fun auditEvent(owner: String, id: String) = getObject(owner, "/api/admin/audit/$id")

    suspend fun backups(owner: String, offset: Int, limit: Int, accountId: String?, status: String): JSONArray {
        val path = Uri.parse("/api/admin/backups").buildUpon()
            .appendQueryParameter("offset", offset.toString()).appendQueryParameter("limit", limit.toString())
        accountId?.let { path.appendQueryParameter("accountId", it) }
        if (status.isNotBlank()) path.appendQueryParameter("status", status)
        return getArray(owner, path.build().toString())
    }

    suspend fun backup(owner: String, id: String) = getObject(owner, "/api/admin/backups/$id")

    suspend fun retryBackup(owner: String, id: String): String =
        sessions.signed(owner, "POST", "/api/admin/backups/$id/retry").json().getString("id")

    suspend fun deleteBackup(owner: String, id: String) {
        sessions.signed(owner, "DELETE", "/api/admin/backups/$id")
    }

    suspend fun statistics(owner: String, days: Int) =
        getArray(owner, "/api/admin/statistics?days=$days")

    suspend fun policy(owner: String) = getObject(owner, "/api/admin/backup-policy")

    suspend fun updatePolicy(owner: String, policy: JSONObject) =
        sessions.signed(owner, "PUT", "/api/admin/backup-policy", policy).json()

    suspend fun changePassword(owner: String, current: String, next: String) {
        sessions.signed(owner, "POST", "/api/auth/change-password",
            json("currentPassword" to current, "newPassword" to next))
    }

    private suspend fun getObject(owner: String, path: String) = sessions.signed(owner, "GET", path).json()

    private suspend fun getArray(owner: String, path: String) = JSONArray(sessions.signed(owner, "GET", path).body)
}

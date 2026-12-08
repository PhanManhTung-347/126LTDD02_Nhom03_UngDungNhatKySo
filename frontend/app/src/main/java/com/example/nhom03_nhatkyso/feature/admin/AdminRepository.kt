package com.example.nhom03_nhatkyso.feature.admin

interface AdminRepository {
    suspend fun load(): AdminSnapshot
    suspend fun setLocked(userId: String, locked: Boolean, reason: String): AdminSnapshot
    suspend fun unlinkDevice(deviceId: String, requestCode: String): AdminSnapshot
    suspend fun retryBackup(backupId: String): AdminSnapshot
    suspend fun deleteBackup(backupId: String): AdminSnapshot
    suspend fun saveConfig(config: AdminConfig): AdminSnapshot
    suspend fun record(action: String, detail: String): AdminSnapshot
    suspend fun resetDemo(): AdminSnapshot
}

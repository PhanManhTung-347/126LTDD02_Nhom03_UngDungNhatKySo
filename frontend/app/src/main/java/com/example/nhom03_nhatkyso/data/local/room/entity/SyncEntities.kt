package com.example.nhom03_nhatkyso.data.local.room.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sync_cursor")
internal data class SyncCursorEntity(
    @PrimaryKey val ownerId: String,
    val cursor: Long
)

@Entity(
    tableName = "sync_version",
    primaryKeys = ["ownerId", "kind", "remoteId"]
)
internal data class SyncVersionEntity(
    val ownerId: String,
    val kind: String,
    val remoteId: String,
    val version: Long
)

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["operationId"], unique = true),
        Index(value = ["ownerId", "seq"])
    ]
)
internal data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val operationId: String,
    val ownerId: String,
    val remoteId: String,
    val kind: String,
    val payload: String,
    val state: String = "PENDING",
    val problem: String? = null
)

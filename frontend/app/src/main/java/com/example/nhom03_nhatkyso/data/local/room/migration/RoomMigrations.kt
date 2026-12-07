package com.example.nhom03_nhatkyso.data.local.room.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_cursor (
                ownerId TEXT NOT NULL,
                cursor INTEGER NOT NULL,
                PRIMARY KEY(ownerId)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_version (
                ownerId TEXT NOT NULL,
                kind TEXT NOT NULL,
                remoteId TEXT NOT NULL,
                version INTEGER NOT NULL,
                PRIMARY KEY(ownerId, kind, remoteId)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_outbox (
                seq INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                operationId TEXT NOT NULL,
                ownerId TEXT NOT NULL,
                remoteId TEXT NOT NULL,
                kind TEXT NOT NULL,
                payload TEXT NOT NULL,
                state TEXT NOT NULL,
                problem TEXT
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE UNIQUE INDEX IF NOT EXISTS index_sync_outbox_operationId
            ON sync_outbox(operationId)
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS index_sync_outbox_ownerId_seq
            ON sync_outbox(ownerId, seq)
            """.trimIndent()
        )
    }
}

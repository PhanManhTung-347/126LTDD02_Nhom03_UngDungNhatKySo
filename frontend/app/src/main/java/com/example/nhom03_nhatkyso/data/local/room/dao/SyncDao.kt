package com.example.nhom03_nhatkyso.data.local.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.example.nhom03_nhatkyso.data.local.room.entity.*

@Dao
internal interface SyncDao {

    @Query("SELECT cursor FROM sync_cursor WHERE ownerId = :ownerId")
    suspend fun getCursor(ownerId: String): Long?

    @Upsert
    suspend fun putCursor(row: SyncCursorEntity)

    @Query(
        """
        SELECT version FROM sync_version
        WHERE ownerId = :ownerId AND kind = :kind AND remoteId = :remoteId
        """
    )
    suspend fun getVersion(ownerId: String, kind: String, remoteId: String): Long?

    @Upsert
    suspend fun putVersion(row: SyncVersionEntity)

    @Query("SELECT * FROM sync_outbox WHERE ownerId = :owner AND state = 'BLOCKED' ORDER BY seq LIMIT 50")
    suspend fun blocked(owner: String): List<SyncOutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE ownerId = :owner AND kind = :kind AND remoteId = :id")
    suspend fun removeItemOperations(owner: String, kind: String, id: String)

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE ownerId = :owner")
    suspend fun queuedCount(owner: String): Int

    @Insert
    suspend fun enqueue(row: SyncOutboxEntity): Long

    @Query(
        """
        SELECT * FROM sync_outbox
        WHERE ownerId = :ownerId
        ORDER BY seq ASC
        LIMIT :limit
        """
    )
    suspend fun readQueue(ownerId: String, limit: Int): List<SyncOutboxEntity>

    @Query(
        """
        SELECT * FROM sync_outbox
        WHERE ownerId = :ownerId AND kind = :kind AND remoteId = :remoteId
        ORDER BY seq DESC
        LIMIT 1
        """
    )
    suspend fun latestOperation(
        ownerId: String,
        kind: String,
        remoteId: String
    ): SyncOutboxEntity?

    @Query(
        """
        SELECT remoteId FROM sync_outbox
        WHERE ownerId = :ownerId
        GROUP BY remoteId, kind
        ORDER BY CASE kind WHEN 'CATEGORY' THEN 0 WHEN 'DIARY' THEN 1
            WHEN 'ACTIVITY' THEN 2 WHEN 'MOMENT' THEN 3 WHEN 'GPS' THEN 4 ELSE 5 END,
            MIN(seq)
        """
    )
    suspend fun itemIdsInQueue(ownerId: String): List<String>

    @Query(
        """
        SELECT * FROM sync_outbox
        WHERE ownerId = :ownerId
          AND remoteId = :itemId
          AND seq > :afterSeq
        ORDER BY seq ASC
        LIMIT 1
        """
    )
    suspend fun firstItemOperation(
        ownerId: String,
        itemId: String,
        afterSeq: Long = 0
    ): SyncOutboxEntity?

    @Query(
        """
        UPDATE sync_outbox
        SET state = :state, problem = :problem
        WHERE ownerId = :ownerId AND operationId = :operationId
        """
    )
    suspend fun updateState(
        ownerId: String,
        operationId: String,
        state: String,
        problem: String?
    )

    @Query(
        """
        UPDATE sync_outbox
        SET payload = :payload
        WHERE ownerId = :ownerId
          AND operationId = :operationId
          AND state = 'PENDING'
        """
    )
    suspend fun replacePendingPayload(
        ownerId: String,
        operationId: String,
        payload: String
    ): Int

    @Query(
        """
        UPDATE sync_outbox
        SET payload = :payload, state = 'SENDING', problem = NULL
        WHERE ownerId = :ownerId
          AND operationId = :operationId
          AND state IN ('PENDING', 'SENDING')
        """
    )
    suspend fun saveSendingPayload(
        ownerId: String,
        operationId: String,
        payload: String
    ): Int

    @Query(
        """
        DELETE FROM sync_outbox
        WHERE ownerId = :ownerId AND operationId = :operationId
        """
    )
    suspend fun removeOperation(ownerId: String, operationId: String)
}

package com.example.nhom03_nhatkyso.data.local.room.dao

import androidx.room.*
import com.example.nhom03_nhatkyso.data.local.room.entity.*

@Dao
internal interface DiaryDao {
    @Query("SELECT * FROM diaries ORDER BY updatedAt DESC") suspend fun all(): List<DiaryEntity>
    @Upsert suspend fun upsert(entity: DiaryEntity)
    @Insert suspend fun insertAll(rows: List<DiaryEntity>)
    @Query("DELETE FROM diaries WHERE id = :id AND userId = :owner") suspend fun deleteLocal(id: String, owner: String)
    @Query("DELETE FROM diaries") suspend fun clear()
}

@Dao
internal interface MomentDao {
    @Query("SELECT * FROM moments ORDER BY createdAt DESC") suspend fun all(): List<MomentEntity>
    @Upsert suspend fun upsert(entity: MomentEntity)
    @Insert suspend fun insertAll(rows: List<MomentEntity>)
    @Query("DELETE FROM moments") suspend fun clear()
}

@Dao
internal interface ActivityDao {
    @Query("SELECT * FROM activities ORDER BY startedAt DESC") suspend fun all(): List<ActivityEntity>
    @Upsert suspend fun upsert(entity: ActivityEntity)
    @Upsert suspend fun upsertAll(rows: List<ActivityEntity>)
    @Insert suspend fun insertAll(rows: List<ActivityEntity>)
    @Query("DELETE FROM activities") suspend fun clear()
}

@Dao
internal interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY rowid") suspend fun all(): List<CategoryEntity>
    @Upsert suspend fun upsertAll(rows: List<CategoryEntity>)
    @Insert suspend fun insertAll(rows: List<CategoryEntity>)
    @Query("DELETE FROM categories WHERE id = :id AND userId = :owner") suspend fun delete(id: String, owner: String)
    @Query("DELETE FROM categories") suspend fun clear()
}

@Dao
internal interface ActivityLocationDao {
    @Query("SELECT * FROM activity_locations ORDER BY recordedAt") suspend fun all(): List<ActivityLocationEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(entity: ActivityLocationEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(rows: List<ActivityLocationEntity>)
    @Query("DELETE FROM activity_locations WHERE activityId = :id AND recordedAt = :at AND userId = :owner")
    suspend fun deletePoint(id: String, at: Long, owner: String)
    @Query("DELETE FROM activity_locations WHERE activityId = :id") suspend fun delete(id: String)
    @Query("DELETE FROM activity_locations") suspend fun clear()
}

@Dao
internal interface ProfileDao {
    @Query("SELECT * FROM profiles") suspend fun all(): List<ProfileEntity>
    @Upsert suspend fun upsert(entity: ProfileEntity)
    @Insert suspend fun insertAll(rows: List<ProfileEntity>)
    @Query("DELETE FROM profiles WHERE userId = :owner") suspend fun delete(owner: String)
    @Query("DELETE FROM profiles") suspend fun clear()
}

@Dao
internal interface MetadataDao {
    @Query("SELECT value FROM local_metadata WHERE name = :name") suspend fun get(name: String): String?
    @Upsert suspend fun put(record: LocalMetadata)
}

package com.example.nhom03_nhatkyso.data.local.room

import android.content.Context
import androidx.room.*
import com.example.nhom03_nhatkyso.domain.model.*
import org.json.JSONArray

@Entity(tableName = "diaries", primaryKeys = ["id"], indices = [Index("userId", "createdAt")])
internal data class DiaryEntity(@Embedded val value: DiaryEntry)

@Entity(tableName = "moments", primaryKeys = ["id"], indices = [Index("userId", "createdAt"), Index("diaryId"), Index("activityId")])
internal data class MomentEntity(@Embedded val value: MomentEntry)

@Entity(tableName = "activities", primaryKeys = ["id"], indices = [Index("userId", "startedAt"), Index("categoryId"), Index("diaryId")])
internal data class ActivityEntity(@Embedded val value: ActivityEntry)

@Entity(tableName = "categories", primaryKeys = ["id"], indices = [Index("userId")])
internal data class CategoryEntity(@Embedded val value: ActivityCategory)

@Entity(tableName = "activity_locations", primaryKeys = ["activityId", "recordedAt"], indices = [Index("userId")])
internal data class ActivityLocationEntity(@Embedded val value: ActivityLocationPoint)

@Entity(tableName = "profiles", primaryKeys = ["userId"])
internal data class ProfileEntity(@Embedded val value: UserProfile)

@Entity(tableName = "local_metadata")
internal data class LocalMetadata(@PrimaryKey val name: String, val value: String)

internal class RoomConverters {
    @TypeConverter fun encodePhotos(values: List<String>): String = JSONArray(values).toString()

    @TypeConverter fun decodePhotos(text: String): List<String> {
        val array = JSONArray(text)
        return List(array.length(), array::getString)
    }
}

@Dao
internal interface DiaryDao {
    @Query("SELECT * FROM diaries ORDER BY updatedAt DESC") suspend fun all(): List<DiaryEntity>
    @Upsert suspend fun upsert(entity: DiaryEntity)
    @Insert suspend fun insertAll(rows: List<DiaryEntity>)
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
    @Query("DELETE FROM activity_locations WHERE activityId = :id") suspend fun delete(id: String)
    @Query("DELETE FROM activity_locations") suspend fun clear()
}

@Dao
internal interface ProfileDao {
    @Query("SELECT * FROM profiles") suspend fun all(): List<ProfileEntity>
    @Upsert suspend fun upsert(entity: ProfileEntity)
    @Insert suspend fun insertAll(rows: List<ProfileEntity>)
    @Query("DELETE FROM profiles") suspend fun clear()
}

@Dao
internal interface MetadataDao {
    @Query("SELECT value FROM local_metadata WHERE name = :name") suspend fun get(name: String): String?
    @Upsert suspend fun put(record: LocalMetadata)
}

@Database(entities = [
    DiaryEntity::class, MomentEntity::class, ActivityEntity::class, CategoryEntity::class,
    ActivityLocationEntity::class, ProfileEntity::class, LocalMetadata::class
], version = 1, exportSchema = true)
@TypeConverters(RoomConverters::class)
internal abstract class NhatKySoDatabase : RoomDatabase() {
    abstract fun diaries(): DiaryDao
    abstract fun moments(): MomentDao
    abstract fun activities(): ActivityDao
    abstract fun categories(): CategoryDao
    abstract fun points(): ActivityLocationDao
    abstract fun profiles(): ProfileDao
    abstract fun metadata(): MetadataDao

    companion object {
        const val NAME = "nhatkyso.db"
        fun open(context: Context) = Room.databaseBuilder(context.applicationContext, NhatKySoDatabase::class.java, NAME).build()
    }
}

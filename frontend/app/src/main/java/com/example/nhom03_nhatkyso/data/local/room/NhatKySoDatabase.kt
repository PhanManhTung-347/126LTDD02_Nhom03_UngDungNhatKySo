package com.example.nhom03_nhatkyso.data.local.room

import android.content.Context
import androidx.room.*
import com.example.nhom03_nhatkyso.data.local.room.dao.*
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import com.example.nhom03_nhatkyso.data.local.room.migration.MIGRATION_1_2

@Database(
    entities = [
        DiaryEntity::class,
        MomentEntity::class,
        ActivityEntity::class,
        CategoryEntity::class,
        ActivityLocationEntity::class,
        ProfileEntity::class,
        LocalMetadata::class,
        SyncCursorEntity::class,
        SyncVersionEntity::class,
        SyncOutboxEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
internal abstract class NhatKySoDatabase : RoomDatabase() {
    abstract fun diaries(): DiaryDao
    abstract fun moments(): MomentDao
    abstract fun activities(): ActivityDao
    abstract fun categories(): CategoryDao
    abstract fun points(): ActivityLocationDao
    abstract fun profiles(): ProfileDao
    abstract fun metadata(): MetadataDao
    abstract fun sync(): SyncDao

    companion object {
        const val NAME = "nhatkyso.db"

        fun open(context: Context) = Room.databaseBuilder(
            context.applicationContext,
            NhatKySoDatabase::class.java,
            NAME
        ).addMigrations(MIGRATION_1_2).build()
    }
}

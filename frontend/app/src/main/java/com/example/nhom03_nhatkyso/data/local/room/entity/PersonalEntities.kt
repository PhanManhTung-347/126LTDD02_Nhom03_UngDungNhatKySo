package com.example.nhom03_nhatkyso.data.local.room.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.nhom03_nhatkyso.domain.model.*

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

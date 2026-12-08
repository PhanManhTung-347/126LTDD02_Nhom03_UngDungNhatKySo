package com.example.nhom03_nhatkyso.data.repository.sync

import android.net.Uri
import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import com.example.nhom03_nhatkyso.data.remote.json
import com.example.nhom03_nhatkyso.domain.model.*
import java.io.File
import java.util.UUID
import org.json.JSONObject

internal class PersonalSyncRows(private val store: RoomPersonalStore) {
    private val outbox = PersonalOutbox(store)

    suspend fun queue(value: MomentEntry) = outbox.enqueue(value.userId, "MOMENT", value.id,
        value.isDeleted, json("diaryId" to value.diaryId, "activityId" to value.activityId,
            "title" to value.title, "note" to value.note, "createdAt" to value.createdAt,
            "mood" to value.mood, "isFavorite" to value.isFavorite, "place" to value.place,
            "latitude" to value.latitude, "longitude" to value.longitude,
            "accuracyMeters" to value.accuracyMeters), listOf(value.photoUri))

    suspend fun queue(value: ActivityEntry) {
        if (value.endedAt == null && !value.isDeleted) return
        outbox.enqueue(value.userId, "ACTIVITY", value.id, value.isDeleted,
            json("title" to value.title, "category" to value.category, "note" to value.note,
                "startedAt" to value.startedAt, "endedAt" to value.endedAt,
                "durationMillis" to value.durationMillis, "diaryId" to value.diaryId,
                "categoryId" to value.categoryId, "gpsEnabled" to value.gpsEnabled))
    }

    suspend fun queue(value: ActivityCategory, deleted: Boolean = false) =
        outbox.enqueue(value.userId, "CATEGORY", value.id, deleted,
            json("name" to value.name, "description" to value.description, "iconKey" to value.iconKey,
                "colorKey" to value.colorKey, "systemKey" to value.systemKey))

    suspend fun queue(value: ActivityLocationPoint, deleted: Boolean = false) =
        outbox.enqueue(value.userId, "GPS", pointId(value), deleted,
            json("activityId" to value.activityId, "recordedAt" to value.recordedAt,
                "latitude" to value.latitude, "longitude" to value.longitude,
                "accuracyMeters" to value.accuracyMeters))

    suspend fun queue(value: UserProfile) = outbox.enqueue(value.userId, "PROFILE", value.userId,
        false, json("fullName" to value.fullName, "displayName" to value.displayName, "bio" to value.bio),
        listOfNotNull(value.avatarPath?.let { Uri.fromFile(File(it)).toString() }))

    fun ownedOrAbsent(owner: String, kind: String, id: String): Boolean {
        val found = when (kind) {
            "MOMENT" -> store.moments.value.firstOrNull { it.id == id }?.userId
            "ACTIVITY" -> store.activities.value.firstOrNull { it.id == id }?.userId
            "CATEGORY" -> store.categories.value.firstOrNull { it.id == id }?.userId
            "GPS" -> store.points.value.firstOrNull { pointId(it) == id }?.userId
            "PROFILE" -> id
            else -> return false
        }
        return found == null || found == owner
    }

    fun hasLocalRow(owner: String, kind: String, id: String): Boolean = when (kind) {
        "MOMENT" -> store.moments.value.any { it.id == id && it.userId == owner }
        "ACTIVITY" -> store.activities.value.any { it.id == id && it.userId == owner }
        "CATEGORY" -> store.categories.value.any {
            it.id == id && it.userId == owner && it !in CategoryRules.defaults(owner)
        }
        "GPS" -> store.points.value.any { it.userId == owner && pointId(it) == id }
        "PROFILE" -> store.profiles.value.any { it.userId == owner }
        else -> false
    }

    // Only apply inside the sync transaction; do not call repositories that enqueue changes.
    suspend fun apply(owner: String, id: String, kind: String, item: JSONObject,
                      photos: List<String>, updatedAt: Long) {
        val db = store.db
        if (item.getBoolean("isDeleted")) {
            when (kind) {
                "MOMENT" -> store.moments.value.firstOrNull { it.id == id && it.userId == owner }
                    ?.let { db.moments().upsert(MomentEntity(it.copy(isDeleted = true))) }
                "ACTIVITY" -> store.activities.value.firstOrNull { it.id == id && it.userId == owner }
                    ?.let { db.activities().upsert(ActivityEntity(it.copy(isDeleted = true))) }
                "CATEGORY" -> db.categories().delete(id, owner)
                "GPS" -> store.points.value.firstOrNull { pointId(it) == id && it.userId == owner }
                    ?.let { db.points().deletePoint(it.activityId, it.recordedAt, owner) }
                "PROFILE" -> db.profiles().delete(owner)
            }
            return
        }
        val data = item.getJSONObject("data")
        when (kind) {
            "MOMENT" -> db.moments().upsert(MomentEntity(MomentEntry(
                id, owner, data.getString("diaryId"), data.getString("title"),
                data.getString("note"), photos.single(), data.getLong("createdAt"),
                mood = data.getString("mood"), isFavorite = data.getBoolean("isFavorite"),
                place = data.getString("place"), activityId = data.textOrNull("activityId"),
                latitude = data.numberOrNull("latitude"), longitude = data.numberOrNull("longitude"),
                accuracyMeters = data.numberOrNull("accuracyMeters")?.toFloat()
            )))
            "ACTIVITY" -> db.activities().upsert(ActivityEntity(ActivityEntry(
                id, owner, data.getString("title"), data.getString("category"),
                data.getString("note"), data.getLong("startedAt"), data.getLong("endedAt"),
                data.getLong("durationMillis"), diaryId = data.textOrNull("diaryId"),
                gpsEnabled = data.getBoolean("gpsEnabled"), categoryId = data.textOrNull("categoryId")
            )))
            "CATEGORY" -> db.categories().upsertAll(listOf(CategoryEntity(ActivityCategory(
                id, owner, data.getString("name"), data.getString("description"), data.getString("iconKey"),
                data.getString("colorKey"), data.textOrNull("systemKey")
            ))))
            "GPS" -> {
                val point = ActivityLocationPoint(data.getString("activityId"), owner, data.getDouble("latitude"),
                    data.getDouble("longitude"), data.getDouble("accuracyMeters").toFloat(),
                    data.getLong("recordedAt"))
                require(pointId(point) == id) { "Mã điểm GPS không khớp." }
                db.points().insert(ActivityLocationEntity(point))
            }
            "PROFILE" -> db.profiles().upsert(ProfileEntity(UserProfile(
                owner, data.getString("fullName"), data.getString("displayName"), data.getString("bio"),
                photos.singleOrNull()?.let { Uri.parse(it).path }, updatedAt
            )))
        }
    }

    fun pointId(value: ActivityLocationPoint): String =
        UUID.nameUUIDFromBytes("${value.userId}:gps:${value.activityId}:${value.recordedAt}".toByteArray(Charsets.UTF_8)).toString()

    private fun JSONObject.textOrNull(name: String) = if (isNull(name)) null else getString(name)
    private fun JSONObject.numberOrNull(name: String) = if (isNull(name)) null else getDouble(name)
}

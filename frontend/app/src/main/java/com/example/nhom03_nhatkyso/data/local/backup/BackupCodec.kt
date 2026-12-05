package com.example.nhom03_nhatkyso.data.local.backup

import android.util.AtomicFile
import com.example.nhom03_nhatkyso.domain.model.*
import java.io.File
import java.io.FileNotFoundException
import org.json.JSONArray
import org.json.JSONObject

internal data class LocalSnapshot(
    val diaries: List<DiaryEntry>,
    val moments: List<MomentEntry>,
    val activity: ActivityStore,
    val points: List<ActivityLocationPoint>,
    val profiles: List<UserProfile>
)

internal object BackupCodec {
    val dataNames = listOf("diaries.json", "activities.json", "moments.json",
        "activity_locations.json", "user_profiles.json")

    private fun text(directory: File, name: String): String? {
        val file = File(directory, name)
        return try {
            AtomicFile(file).openRead().bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (missing: FileNotFoundException) {
            if (file.exists() || File(file.path + ".bak").exists()) throw missing
            null
        }
    }

    fun read(directory: File) = LocalSnapshot(
        decodeDiaries(text(directory, "diaries.json") ?: "[]"),
        decodeMoments(text(directory, "moments.json") ?: "[]"),
        text(directory, "activities.json")?.let(ActivityStoreCodec::decode) ?: ActivityStore(),
        decodePoints(text(directory, "activity_locations.json") ?: "[]"),
        decodeProfiles(text(directory, "user_profiles.json") ?: "[]")
    )

    fun encode(data: LocalSnapshot) = linkedMapOf(
        "diaries.json" to encodeDiaries(data.diaries),
        "activities.json" to ActivityStoreCodec.encode(data.activity),
        "moments.json" to encodeMoments(data.moments),
        "activity_locations.json" to encodePoints(data.points),
        "user_profiles.json" to encodeProfiles(data.profiles)
    )

    private fun decodeDiaries(raw: String): List<DiaryEntry> {
        val array = JSONArray(raw)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val images = item.optJSONArray("photoUris") ?: JSONArray()

            DiaryEntry(
                id = item.getString("id"),
                userId = item.getString("userId"),
                title = item.getString("title"),
                content = item.optString("content"),
                mood = if (item.isNull("mood")) null else item.getString("mood"),
                createdAt = item.getLong("createdAt"),
                updatedAt = item.getLong("updatedAt"),
                photoUris = List(images.length()) { images.getString(it) },
                isDraft = item.optBoolean("isDraft", false),
                isDeleted = item.optBoolean("isDeleted", false)
            )
        }
    }

    private fun encodeDiaries(entries: List<DiaryEntry>): String {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.id)
                put("userId", entry.userId)
                put("title", entry.title)
                put("content", entry.content)
                put("mood", entry.mood ?: JSONObject.NULL)
                put("createdAt", entry.createdAt)
                put("updatedAt", entry.updatedAt)
                put("photoUris", JSONArray(entry.photoUris))
                put("isDraft", entry.isDraft)
                put("isDeleted", entry.isDeleted)
            })
        }
        return array.toString()
    }

    private fun decodeMoments(raw: String): List<MomentEntry> {
        val array = JSONArray(raw)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            MomentEntry(
                id = item.getString("id"),
                userId = item.getString("userId"),
                diaryId = item.getString("diaryId"),
                title = item.getString("title"),
                note = item.optString("note"),
                photoUri = item.getString("photoUri"),
                createdAt = item.getLong("createdAt"),
                isDeleted = item.optBoolean("isDeleted"),
                mood = item.optString("mood", "Bình yên"),
                isFavorite = item.optBoolean("isFavorite"),
                place = item.optString("place"),
                activityId = if (item.has("activityId") && !item.isNull("activityId")) item.getString("activityId") else null,
                latitude = if (item.has("latitude") && !item.isNull("latitude")) item.getDouble("latitude") else null,
                longitude = if (item.has("longitude") && !item.isNull("longitude")) item.getDouble("longitude") else null,
                accuracyMeters = if (item.has("accuracyMeters") && !item.isNull("accuracyMeters")) item.getDouble("accuracyMeters").toFloat() else null
            )
        }
    }

    private fun encodeMoments(entries: List<MomentEntry>): String {
        val array = JSONArray()
        entries.forEach { m ->
            array.put(JSONObject().apply {
                put("id", m.id)
                put("userId", m.userId)
                put("diaryId", m.diaryId)
                put("title", m.title)
                put("note", m.note)
                put("photoUri", m.photoUri)
                put("createdAt", m.createdAt)
                put("isDeleted", m.isDeleted)
                put("mood", m.mood)
                put("isFavorite", m.isFavorite)
                put("place", m.place)
                put("activityId", m.activityId ?: JSONObject.NULL)
                put("latitude", m.latitude ?: JSONObject.NULL)
                put("longitude", m.longitude ?: JSONObject.NULL)
                put("accuracyMeters", m.accuracyMeters ?: JSONObject.NULL)
            })
        }
        return array.toString()
    }

    private fun decodePoints(raw: String): List<ActivityLocationPoint> {
        val array = JSONArray(raw)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            ActivityLocationPoint(
                activityId = item.getString("activityId"),
                userId = item.getString("userId"),
                latitude = item.getDouble("latitude"),
                longitude = item.getDouble("longitude"),
                accuracyMeters = item.getDouble("accuracyMeters").toFloat(),
                recordedAt = item.getLong("recordedAt")
            )
        }
    }

    private fun encodePoints(entries: List<ActivityLocationPoint>): String {
        val array = JSONArray()
        entries.forEach { point ->
            array.put(JSONObject().apply {
                put("activityId", point.activityId)
                put("userId", point.userId)
                put("latitude", point.latitude)
                put("longitude", point.longitude)
                put("accuracyMeters", point.accuracyMeters.toDouble())
                put("recordedAt", point.recordedAt)
            })
        }
        return array.toString()
    }

    private fun decodeProfiles(raw: String): List<UserProfile> {
        val array = JSONArray(raw)
        return List(array.length()) { index ->
            val json = array.getJSONObject(index)
            UserProfile(
                userId = json.getString("userId"),
                fullName = json.getString("fullName"),
                displayName = json.optString("displayName", json.getString("fullName")),
                bio = json.optString("bio"),
                avatarPath = if (json.isNull("avatarPath")) null
                else json.optString("avatarPath").takeIf { it.isNotBlank() },
                updatedAt = json.optLong("updatedAt", 0L)
            )
        }
    }

    private fun encodeProfiles(entries: List<UserProfile>): String {
        val array = JSONArray()
        entries.forEach { profile ->
            array.put(JSONObject().apply {
                put("userId", profile.userId)
                put("fullName", profile.fullName)
                put("displayName", profile.displayName)
                put("bio", profile.bio)
                put("avatarPath", profile.avatarPath ?: JSONObject.NULL)
                put("updatedAt", profile.updatedAt)
            })
        }
        return array.toString()
    }
}

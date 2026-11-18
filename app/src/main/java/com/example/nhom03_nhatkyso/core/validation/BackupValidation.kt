package com.example.nhom03_nhatkyso.core.validation

import com.example.nhom03_nhatkyso.data.local.backup.ActivityStoreCodec
import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object BackupValidation {
    private fun rows(root: File, name: String): List<JSONObject> {
        val file = File(root, name)
        if (!file.exists()) return emptyList()
        require(file.isFile && file.length() <= 16L * 1024 * 1024) { "$name phải là JSON không quá 16 MB." }
        val array = JSONArray(file.readText(Charsets.UTF_8))
        require(array.length() <= 50000) { "$name có quá nhiều bản ghi." }
        return List(array.length()) { array.getJSONObject(it) }
    }
    private fun string(j: JSONObject, key: String): String {
        val value = j.get(key)
        require(value is String) { "Trường $key phải là chuỗi." }
        return value
    }
    private fun unique(rows: List<JSONObject>, key: String) {
        val ids = rows.map { string(it, key) }
        require(ids.all(String::isNotBlank) && ids.distinct().size == ids.size) { "Thiếu hoặc trùng $key trong bản sao lưu." }
    }
    private fun nullableNumber(j: JSONObject, key: String): Double? {
        if (j.isNull(key)) return null
        val value = j.get(key)
        require(value is Number && value.toDouble().isFinite()) { "$key phải là số hữu hạn." }
        return value.toDouble()
    }
    fun validate(root: File) {
        val diaries = rows(root, "diaries.json")
        unique(diaries, "id")
        val diaryOwners = diaries.associate { string(it, "id") to string(it, "userId") }
        val days = mutableSetOf<Pair<String, Long>>()
        diaries.forEach { j ->
            require(string(j, "userId").isNotBlank()) { "Nhật ký thiếu tài khoản." }
            val created = j.getLong("createdAt")
            require(created > 0 && j.getLong("updatedAt") > 0) { "Thời gian nhật ký không hợp lệ." }
            val title = string(j, "title")
            val content = string(j, "content")
            val images = j.getJSONArray("photoUris")
            val uris = List(images.length()) { images.getString(it) }
            if (!j.optBoolean("isDeleted")) {
                NksValidation.requireValid(NksValidation.text(title, "Tiêu đề", NksValidation.TITLE_MAX, true), NksValidation.content(content),
                    NksValidation.photos(uris), NksValidation.day(created),
                    NksValidation.mood(if (j.isNull("mood")) null else string(j, "mood")))
                require(days.add(string(j, "userId") to NksValidation.startOfDay(created))) { "Bản sao lưu có hai nhật ký đang dùng cho cùng một ngày và tài khoản." }
            }
        }
        val activityFile = File(root, "activities.json")
        val activities = if (activityFile.exists()) {
            require(activityFile.isFile && activityFile.length() <= 16L * 1024 * 1024) { "activities.json vượt giới hạn 16 MB." }
            val store = ActivityStoreCodec.decode(activityFile.readText(Charsets.UTF_8))
            require(store.activities.size <= 50000) { "Quá nhiều hoạt động." }
            store.categories.forEach { c ->
                NksValidation.requireValid(NksValidation.text(c.name, "Tên danh mục", 40, true),
                    NksValidation.text(c.description, "Mô tả", 120))
                require(c.iconKey in CategoryRules.iconKeys && c.colorKey in CategoryRules.colorKeys) { "Danh mục có biểu tượng hoặc màu lạ." }
            }
            store.categories.groupBy { it.userId }.values.forEach { require(it.size <= 50) { "Tối đa 50 danh mục/tài khoản." } }
            store.activities
        } else emptyList()
        val activityOwners = activities.associate { it.id to it.userId }
        activities.forEach { a ->
            require(a.startedAt > 0 && a.durationMillis >= 0 && a.elapsedBeforePauseMillis >= 0) { "Thời gian hoạt động không hợp lệ." }
            require(a.endedAt == null || a.endedAt >= a.startedAt) { "Hoạt động kết thúc trước khi bắt đầu." }
            if (!a.isDeleted) {
                require(a.endedAt != null) { "Bản sao lưu còn hoạt động đang ghi. Hãy kết thúc hoạt động trên máy nguồn rồi xuất lại." }
                NksValidation.requireValid(NksValidation.text(a.title, "Tiêu đề", NksValidation.TITLE_MAX, true), NksValidation.note(a.note), NksValidation.day(a.startedAt))
            }
            a.diaryId?.let { require(diaryOwners[it] == a.userId) { "Hoạt động liên kết sai nhật ký hoặc tài khoản." } }
        }
        val moments = rows(root, "moments.json")
        unique(moments, "id")
        moments.forEach { j ->
            val owner = string(j, "userId")
            require(owner.isNotBlank() && diaryOwners[string(j, "diaryId")] == owner) { "Khoảnh khắc liên kết sai nhật ký." }
            if (!j.isNull("activityId")) require(activityOwners[string(j, "activityId")] == owner) { "Khoảnh khắc liên kết sai hoạt động." }
            require(j.getLong("createdAt") > 0) { "Ngày khoảnh khắc không hợp lệ." }
            if (!j.optBoolean("isDeleted")) NksValidation.requireValid(
                NksValidation.text(string(j, "title"), "Tiêu đề", NksValidation.TITLE_MAX, true), NksValidation.note(string(j, "note")),
                NksValidation.photoUri(string(j, "photoUri")), NksValidation.place(j.optString("place")),
                NksValidation.mood(j.optString("mood", "Bình yên")),
                NksValidation.location(nullableNumber(j, "latitude"), nullableNumber(j, "longitude"),
                    nullableNumber(j, "accuracyMeters")?.toFloat()))
        }
        rows(root, "activity_locations.json").forEach { j ->
            require(activityOwners[string(j, "activityId")] == string(j, "userId")) { "Điểm GPS liên kết sai hoạt động." }
            require(j.getLong("recordedAt") > 0) { "Thời điểm GPS không hợp lệ." }
            NksValidation.requireValid(NksValidation.location(j.getDouble("latitude"),
                j.getDouble("longitude"), j.getDouble("accuracyMeters").toFloat()))
        }
        val profiles = rows(root, "user_profiles.json")
        unique(profiles, "userId")
        profiles.forEach { j ->
            NksValidation.requireValid(
                NksValidation.text(string(j, "fullName"), "Họ tên", 80, true),
                NksValidation.text(string(j, "displayName"), "Tên hiển thị", 80),
                NksValidation.text(j.optString("bio"), "Giới thiệu", 200)
            )
        }
    }
}
package com.example.nhom03_nhatkyso.data.local.backup

import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class ActivityStore(
    val activities: List<ActivityEntry> = emptyList(),
    val categories: List<ActivityCategory> = emptyList()
)

internal object ActivityStoreCodec {
    fun decode(text: String): ActivityStore {
        if (text.trimStart().startsWith("[")) return migrate(JSONArray(text))
        val root = JSONObject(text)
        require(root.getInt("schemaVersion") == 2) { "Phiên bản dữ liệu hoạt động chưa được hỗ trợ." }
        val array = root.getJSONArray("categories")
        val categories = List(array.length()) { i ->
            val c = array.getJSONObject(i)
            ActivityCategory(c.getString("id"), c.getString("userId"), c.getString("name"),
                c.optString("description"), c.getString("iconKey"), c.getString("colorKey"), c.nullableString("systemKey"))
        }
        require(categories.map { it.id }.distinct().size == categories.size) { "Trùng ID danh mục." }
        require(categories.all { it.id.isNotBlank() && it.userId.isNotBlank() && it.name.isNotBlank() })
        categories.groupBy { it.userId }.values.forEach { owned ->
            require(owned.count { it.isOther } == 1 && owned.first { it.isOther }.name == "Khác") { "Thiếu danh mục Khác hợp lệ." }
            require(owned.map { CategoryRules.key(it.name) }.distinct().size == owned.size) { "Trùng tên danh mục." }
        }
        val byId = categories.associateBy { it.id }
        val entries = readEntries(root.getJSONArray("activities")).map { entry ->
            val category = byId[entry.categoryId]
            require(category != null && category.userId == entry.userId) { "Liên kết danh mục không hợp lệ." }
            entry.copy(category = category.name)
        }
        return ActivityStore(entries, categories)
    }

    private fun migrate(array: JSONArray): ActivityStore {
        val entries = readEntries(array)
        val categories = mutableListOf<ActivityCategory>()
        val migrated = mutableListOf<ActivityEntry>()
        entries.groupBy { it.userId }.forEach { (userId, owned) ->
            val catalog = CategoryRules.defaults(userId).toMutableList()
            owned.forEach { entry ->
                val name = CategoryRules.clean(entry.category).ifBlank { "Khác" }
                val category = catalog.firstOrNull { CategoryRules.key(it.name) == CategoryRules.key(name) }
                    ?: ActivityCategory(UUID.randomUUID().toString(), userId, name,
                        "Danh mục từ hoạt động đã lưu").also { catalog.add(it) }
                migrated.add(entry.copy(category = category.name, categoryId = category.id))
            }
            categories.addAll(catalog)
        }
        return ActivityStore(migrated.sortedByDescending { it.startedAt }, categories)
    }

    private fun readEntries(array: JSONArray): List<ActivityEntry> {
        val result = List(array.length()) { index ->
            val item = array.getJSONObject(index)
            ActivityEntry(
                id = item.getString("id"), userId = item.getString("userId"), title = item.getString("title"),
                category = item.optString("category"), note = item.optString("note"), startedAt = item.getLong("startedAt"),
                endedAt = if (item.isNull("endedAt")) null else item.getLong("endedAt"),
                durationMillis = item.optLong("durationMillis", 0L),
                elapsedBeforePauseMillis = item.optLong("elapsedBeforePauseMillis", 0L),
                resumedAtElapsedRealtime = item.optLong("resumedAtElapsedRealtime", 0L),
                isPaused = item.optBoolean("isPaused", false), isDeleted = item.optBoolean("isDeleted", false),
                diaryId = item.nullableString("diaryId"), gpsEnabled = item.optBoolean("gpsEnabled", false),
                categoryId = item.nullableString("categoryId")
            )
        }
        require(result.map { it.id }.distinct().size == result.size) { "Trùng ID hoạt động." }
        require(result.all { it.id.isNotBlank() && it.userId.isNotBlank() }) { "Thiếu ID hoạt động hoặc tài khoản." }
        return result
    }

    fun encode(store: ActivityStore): String {
        val activities = JSONArray()
        store.activities.forEach { e -> activities.put(JSONObject().apply {
            put("id", e.id); put("userId", e.userId); put("title", e.title); put("category", e.category)
            put("categoryId", e.categoryId ?: JSONObject.NULL); put("note", e.note); put("startedAt", e.startedAt)
            put("endedAt", e.endedAt ?: JSONObject.NULL); put("durationMillis", e.durationMillis)
            put("elapsedBeforePauseMillis", e.elapsedBeforePauseMillis); put("resumedAtElapsedRealtime", e.resumedAtElapsedRealtime)
            put("isPaused", e.isPaused); put("isDeleted", e.isDeleted); put("diaryId", e.diaryId ?: JSONObject.NULL)
            put("gpsEnabled", e.gpsEnabled)
        }) }
        val categories = JSONArray()
        store.categories.forEach { c -> categories.put(JSONObject().apply {
            put("id", c.id); put("userId", c.userId); put("name", c.name); put("description", c.description)
            put("iconKey", c.iconKey); put("colorKey", c.colorKey); put("systemKey", c.systemKey ?: JSONObject.NULL)
        }) }
        return JSONObject().put("schemaVersion", 2).put("activities", activities).put("categories", categories).toString()
    }

    private fun JSONObject.nullableString(key: String): String? =
        if (isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
}
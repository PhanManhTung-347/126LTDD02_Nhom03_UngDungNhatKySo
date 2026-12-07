package com.example.nhom03_nhatkyso.data.local

import android.content.Context
import androidx.room.Room
import com.example.nhom03_nhatkyso.data.local.room.NhatKySoDatabase
import com.example.nhom03_nhatkyso.data.repository.RoomActivityRepository
import com.example.nhom03_nhatkyso.data.repository.RoomDiaryRepository
import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import org.junit.Before
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import junit.framework.TestCase.fail
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
/** Tất cả tệp kiểm tra nằm trong thư mục cache riêng, không đọc/ghi dữ liệu thật của ứng dụng. */
@RunWith(AndroidJUnit4::class)
class ActivityCategoryRepositoryTest {
    private lateinit var directory: File
    private lateinit var context: Context
    private lateinit var dbName: String
    private lateinit var database: NhatKySoDatabase
    private lateinit var store: RoomPersonalStore

    @Before fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        dbName = "nks-room-test-${UUID.randomUUID()}.db"
        directory = File(context.cacheDir, dbName)
        check(directory.mkdirs())
        openStore()
    }
    @After fun cleanup() {
        database.close()
        context.deleteDatabase(dbName)
        directory.deleteRecursively()
    }

    private fun openStore() {
        database = Room.databaseBuilder(context, NhatKySoDatabase::class.java, dbName).build()
        store = RoomPersonalStore(database, directory)
    }

    private suspend fun reload(): RoomActivityRepository {
        database.close()
        openStore()
        store.prepare()
        return RoomActivityRepository(store)
    }

    private fun entry(userId: String, category: String, categoryId: String?, running: Boolean = false) =
        ActivityEntry(
            id = UUID.randomUUID().toString(),
            userId = userId,
            title = "Đọc sách",
            category = category,
            note = "Giữ nguyên ghi chú",
            startedAt = 1_700_000_000_000L,
            endedAt = if (running) null else 1_700_000_120_000L,
            durationMillis = 120_000L,
            elapsedBeforePauseMillis = 120_000L,
            isPaused = true,
            gpsEnabled = true,
            categoryId = categoryId
        )
    private suspend fun rejects(action: suspend () -> Unit) {
        try { action(); fail("Phải từ chối thao tác này") }
        catch (_: IllegalArgumentException) { }
        catch (_: IllegalStateException) { }
    }

    @Test fun migratesLegacyArrayAndKeepsOriginalBackup() = runBlocking {
        val old = JSONArray().put(JSONObject().apply {
            put("id", "legacy-1"); put("userId", "a"); put("title", "Vẽ tranh")
            put("category", "Sáng tạo"); put("note", "Ảnh nằm trong khoảnh khắc")
            put("startedAt", 1_700_000_000_000L); put("endedAt", 1_700_000_060_000L)
            put("durationMillis", 60_000L); put("gpsEnabled", true); put("diaryId", "diary-legacy")
        }).toString()
        File(directory, "activities.json").writeText(old)
        val repository = RoomActivityRepository(store)
        assertNull(repository.readError)
        repository.ensureCategories("a")
        val migrated = repository.entries.value.single()
        assertEquals("legacy-1", migrated.id)
        assertEquals("diary-legacy", migrated.diaryId)
        assertTrue(migrated.gpsEnabled)
        assertEquals(60_000L, migrated.durationMillis)
        assertNotNull(migrated.categoryId)
        assertEquals(
            "Sáng tạo",
            repository.categories.value.first { it.id == migrated.categoryId }.name
        )
        val legacyFile = File(directory, "activities.json")
        assertEquals(old, legacyFile.readText())
        legacyFile.writeText("[]")
        assertEquals(migrated, reload().entries.value.single())
    }

    @Test fun renameAndDeletePreserveActivityLinksAndPersist() = runBlocking {
        val repository = RoomActivityRepository(store)
        repository.ensureCategories("a")
        repository.saveCategory("a", null, "Yoga", "Thư giãn", "heart", "teal")
        val category = repository.categories.value.first { it.name == "Yoga" }
        val diary = DiaryEntry("diary-unchanged", "a", "Nhật ký", "", null,
            1_700_000_000_000L, 1_700_000_000_000L)
        RoomDiaryRepository(store) { _, _, write -> write() }.saveDiary(diary)
        val original = entry("a", category.name, category.id).copy(diaryId = diary.id)
        repository.saveActivity(original)
        repository.saveCategory("a", category.id, "Yoga buổi sáng", "Thư giãn", "heart", "violet")
        assertEquals(original.copy(category = "Yoga buổi sáng"), repository.entries.value.single())
        repository.deleteCategory("a", category.id)
        val other = repository.categories.value.first { it.isOther }
        val expected = original.copy(category = "Khác", categoryId = other.id)
        assertEquals(expected, repository.entries.value.single())
        val reloaded = reload()
        assertEquals(expected, reloaded.entries.value.single())
        assertFalse(reloaded.categories.value.any { it.id == category.id })
        reloaded.ensureCategories("a")
        assertFalse(reloaded.categories.value.any { it.id == category.id })
    }

    @Test fun preventsCrossAccountChangesAndDuplicateNames() = runBlocking {
        val repository = RoomActivityRepository(store)
        repository.ensureCategories("a"); repository.ensureCategories("b")
        repository.saveCategory("a", null, "Yoga", "", "heart", "teal")
        repository.saveCategory("b", null, "Yoga", "", "heart", "teal")
        val a = repository.categories.value.first { it.userId == "a" && it.name == "Yoga" }
        rejects { repository.saveCategory("a", null, "  YOGA  ", "", "heart", "teal") }
        rejects { repository.deleteCategory("b", a.id) }
        rejects { repository.saveActivity(entry("b", a.name, a.id)) }
        val beforeB = repository.categories.value.filter { it.userId == "b" }
        repository.deleteCategory("a", a.id)
        assertEquals(beforeB, repository.categories.value.filter { it.userId == "b" })
    }

    @Test fun protectsOtherAndCategoriesOfPausedActivities() = runBlocking {
        val repository = RoomActivityRepository(store)
        repository.ensureCategories("a")
        val sport = repository.categories.value.first { it.systemKey == "sport" }
        val other = repository.categories.value.first { it.isOther }
        repository.saveActivity(entry("a", sport.name, sport.id, running = true))
        rejects { repository.deleteCategory("a", sport.id) }
        rejects { repository.saveCategory("a", sport.id, "Tập luyện", "", "sport", "blue") }
        repository.saveCategory("a", sport.id, sport.name, "Mô tả mới", "sport", "blue")
        assertEquals("blue", repository.categories.value.first { it.id == sport.id }.colorKey)
        rejects { repository.deleteCategory("a", other.id) }
        rejects { repository.saveCategory("a", other.id, "Tên khác", "", "other", "slate") }
    }

    @Test fun corruptFileIsNotOverwrittenByEmptyState() = runBlocking {
        val malformed = "{data-that-is-not-valid-json"
        val target = File(directory, "activities.json")
        target.writeText(malformed)
        val repository = RoomActivityRepository(store)
        rejects { repository.ensureCategories("a") }
        assertNotNull(repository.readError)
        rejects { repository.saveActivity(entry("a", "Khác", null)) }
        assertEquals(malformed, target.readText())
    }

    @Test fun stalePauseCannotReopenCompletedActivity() = runBlocking {
        val repository = RoomActivityRepository(store)
        repository.ensureCategories("a")
        val c = repository.categories.value.first()
        val finished = entry("a", c.name, c.id)
        repository.saveActivity(finished)
        rejects { repository.saveActivity(finished.copy(endedAt = null)) }
        assertEquals(finished, repository.entries.value.single())
    }

    @Test fun concurrentDiaryCreationReusesTheSameRecordAndKeepsItAfterReopen() = runBlocking {
        val timestamp = 1_700_000_000_000L
        val diaries = RoomDiaryRepository(store) { _, _, write -> write() }
        val firstDay = List(4) { async { diaries.getOrCreateDailyDiaryAtomic("a", timestamp) } }.awaitAll()
        assertEquals(1, firstDay.map { it.id }.distinct().size)
        val other = diaries.getOrCreateDailyDiaryAtomic("b", timestamp)
        assertFalse(other.id == firstDay.first().id)
        reload()
        assertEquals(setOf(firstDay.first().id, other.id), store.diaries.value.map { it.id }.toSet())
    }
}

package com.example.nhom03_nhatkyso.data.local.room

import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.data.local.backup.ActivityStore
import com.example.nhom03_nhatkyso.data.local.backup.BackupCodec
import com.example.nhom03_nhatkyso.data.local.backup.LocalSnapshot
import com.example.nhom03_nhatkyso.domain.model.*
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Room owns persistence. Published snapshots keep .value readers consistent with completed writes. */
internal class RoomPersonalStore(internal val db: NhatKySoDatabase, private val legacyDirectory: File) {
    private val gate = Mutex()
    private var ready = false
    @Volatile var readError: String? = null
        private set
    val diaries = MutableStateFlow<List<DiaryEntry>>(emptyList())
    val moments = MutableStateFlow<List<MomentEntry>>(emptyList())
    val activities = MutableStateFlow<List<ActivityEntry>>(emptyList())
    val categories = MutableStateFlow<List<ActivityCategory>>(emptyList())
    val points = MutableStateFlow<List<ActivityLocationPoint>>(emptyList())
    val profiles = MutableStateFlow<List<UserProfile>>(emptyList())

    suspend fun prepare() = write { Unit }

    suspend fun <T> write(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        gate.withLock {
            withContext(NonCancellable) {
                if (!ready) load()
                block()
            }
        }
    }

    suspend fun snapshot(): LocalSnapshot = write { db.withTransaction { readTables() } }

    suspend fun restore(data: LocalSnapshot, protect: suspend (suspend () -> Unit) -> Unit) = withContext(Dispatchers.IO) {
        gate.withLock {
            withContext(NonCancellable) {
                require(activities.value.none { !it.isDeleted && it.endedAt == null }) {
                    "Hãy lưu hoặc hủy hoạt động đang ghi rồi thử khôi phục lại."
                }
                protect { replaceTables(data) }
                ready = true
                readError = null
                publish(data)
            }
        }
    }

    private suspend fun load() {
        try {
            val data = db.withTransaction {
                if (db.metadata().get(IMPORT_MARK) == null) {
                    replaceTables(BackupCodec.read(legacyDirectory))
                }
                readTables()
            }
            publish(data)
            ready = true
            readError = null
        } catch (failure: Exception) {
            readError = "Không đọc được dữ liệu cục bộ. Bạn có thể thử lại hoặc khôi phục từ bản sao lưu."
            throw IllegalStateException(readError, failure)
        }
    }

    private suspend fun replaceTables(data: LocalSnapshot) {
        db.points().clear()
        db.moments().clear()
        db.activities().clear()
        db.categories().clear()
        db.diaries().clear()
        db.profiles().clear()

        db.diaries().insertAll(data.diaries.map(::DiaryEntity))
        db.categories().insertAll(data.activity.categories.map(::CategoryEntity))
        db.activities().insertAll(data.activity.activities.map(::ActivityEntity))
        db.moments().insertAll(data.moments.map(::MomentEntity))
        db.points().insertAll(data.points.map(::ActivityLocationEntity))
        db.profiles().insertAll(data.profiles.map(::ProfileEntity))
        db.metadata().put(LocalMetadata(IMPORT_MARK, "1"))
    }

    internal suspend fun publishCurrent() = publish(db.withTransaction { readTables() })

    private suspend fun readTables() = LocalSnapshot(
        db.diaries().all().map { it.value },
        db.moments().all().map { it.value },
        ActivityStore(db.activities().all().map { it.value }, db.categories().all().map { it.value }),
        db.points().all().map { it.value },
        db.profiles().all().map { it.value }
    )

    private fun publish(data: LocalSnapshot) {
        diaries.value = data.diaries.sortedByDescending { it.updatedAt }
        moments.value = data.moments.sortedByDescending { it.createdAt }
        activities.value = data.activity.activities.sortedByDescending { it.startedAt }
        categories.value = data.activity.categories
        points.value = data.points.sortedBy { it.recordedAt }
        profiles.value = data.profiles
    }

    private companion object { const val IMPORT_MARK = "legacy_json_imported" }
}

package com.example.nhom03_nhatkyso.data.repository.sync

import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.local.room.entity.*
import com.example.nhom03_nhatkyso.data.remote.DiaryMediaSync
import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.core.utils.DateUtils
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.domain.model.DiaryEntry
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

internal data class DiaryPullResult(
    val applied: Int,
    val waiting: Int
)

internal class DiaryPullSync(
    private val store: RoomPersonalStore,
    private val sessions: BackendSessionManager,
    private val media: DiaryMediaSync
) {
    private val pullGate = Mutex()
    private val fractionalSeconds = Regex("""\.\d+(?=Z$|[+-]\d{2}:\d{2}$)""")

    private data class AppliedPage(
        val applied: Int,
        val waiting: Int
    )

    suspend fun pull(ownerId: String): DiaryPullResult = pullGate.withLock {
        // Nhật ký dùng mốc riêng theo tài khoản.
        val cursorKey = "PERSONAL:$ownerId"

        var cursor = store.write {
            store.db.sync().getCursor(cursorKey) ?: 0L
        }
        var applied = 0
        var waiting = 0
        var canSaveCursor = true

        while (true) {
            val response = sessions.signed(
                ownerId,
                "GET",
                "/api/sync/changes?cursor=$cursor&limit=100"
            ).json()

            val items = response.getJSONArray("items")
            val nextCursor = response.getLong("nextCursor")
            val hasMore = response.getBoolean("hasMore")

            check(nextCursor >= cursor && (!hasMore || nextCursor > cursor)) {
                "Server trả về mốc đồng bộ không hợp lệ."
            }

            val photos = downloadPagePhotos(ownerId, items)
            val page = applyPage(
                ownerId = ownerId,
                cursorKey = cursorKey,
                nextCursor = nextCursor,
                items = items,
                canSaveCursor = canSaveCursor,
                downloadedPhotos = photos
            )

            applied += page.applied
            waiting += page.waiting

            // Vẫn đọc các trang tiếp theo trong lần này. Mốc lưu trên máy
            // dừng trước trang đầu tiên còn bài chờ để lần sau thử lại.
            canSaveCursor = canSaveCursor && page.waiting == 0
            cursor = nextCursor

            if (!hasMore) break
        }

        DiaryPullResult(applied, waiting)
    }

    private suspend fun downloadPagePhotos(
        ownerId: String,
        items: JSONArray
    ): Map<String, List<String>> {
        val targets = store.write {
            val sync = store.db.sync()
            val rows = linkedMapOf<String, List<String>>()

            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                if (item.getBoolean("isDeleted")) {
                    continue
                }

                val kind = item.getString("kind")
                val id = item.getString("id")
                val version = item.getLong("version")
                val knownVersion = sync.getVersion(ownerId, kind, id)

                if (knownVersion != null && version <= knownVersion) continue
                if (sync.latestOperation(ownerId, kind, id) != null) continue

                val mediaIds = item.getJSONArray("mediaIds")
                if (mediaIds.length() > 0) {
                    rows[id] = List(mediaIds.length()) { mediaIds.getString(it) }
                }
            }

            rows
        }

        val photos = linkedMapOf<String, List<String>>()

        for ((diaryId, mediaIds) in targets) {
            try {
                photos[diaryId] = mediaIds.map { mediaId ->
                    media.download(ownerId, mediaId)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Bài này được giữ ở trạng thái chờ trong lần đồng bộ.
                // Ảnh đã tải thành công có thể dùng lại ở lần sau.
            }
        }

        return photos
    }

    private suspend fun applyPage(
        ownerId: String,
        cursorKey: String,
        nextCursor: Long,
        items: JSONArray,
        canSaveCursor: Boolean,
        downloadedPhotos: Map<String, List<String>>
    ): AppliedPage = store.write {
        val page = store.db.withTransaction {
            val database = store.db
            val sync = database.sync()
            val localEntries = store.diaries.value
                .associateByTo(linkedMapOf<String, DiaryEntry>()) { it.id }

            val rows = PersonalSyncRows(store)
            var applied = 0
            var waiting = 0

            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val kind = item.getString("kind")
                val id = item.getString("id")
                val version = item.getLong("version")
                val knownVersion = sync.getVersion(ownerId, kind, id)

                if (knownVersion != null && version <= knownVersion) continue

                if (kind != KIND) {
                    val photos = downloadedPhotos[id].orEmpty()
                    val deleted = item.getBoolean("isDeleted")
                    if (sync.latestOperation(ownerId, kind, id) != null ||
                        !rows.ownedOrAbsent(ownerId, kind, id) ||
                        (knownVersion == null && rows.hasLocalRow(ownerId, kind, id)) ||
                        (!deleted && photos.size != item.getJSONArray("mediaIds").length())) {
                        waiting++
                        continue
                    }
                    rows.apply(ownerId, id, kind, item, photos,
                        parseServerTime(item.getString("updatedAt")))
                    sync.putVersion(SyncVersionEntity(ownerId, kind, id, version))
                    applied++
                    continue
                }
                val current = localEntries[id]
                val pending = sync.latestOperation(ownerId, kind, id)

                if (pending != null ||
                    (current != null && current.userId != ownerId) ||
                    (current != null && knownVersion == null)
                ) {
                    waiting++
                    continue
                }

                if (item.getBoolean("isDeleted")) {
                    if (current != null) {
                        val deletedEntry = current.copy(
                            isDeleted = true,
                            updatedAt = parseServerTime(item.getString("updatedAt"))
                        )
                        database.diaries().upsert(DiaryEntity(deletedEntry))
                        localEntries[id] = deletedEntry
                        applied++
                    }
                } else {
                    val photoUris = downloadedPhotos[id].orEmpty()
                    val mediaCount = item.getJSONArray("mediaIds").length()

                    if (photoUris.size != mediaCount) {
                        waiting++
                        continue
                    }

                    val data = item.getJSONObject("data")
                    val createdAt = data.getLong("createdAt")

                    val sameDayDiaryExists = localEntries.values.any { entry ->
                        entry.id != id &&
                                entry.userId == ownerId &&
                                !entry.isDeleted &&
                                DateUtils.sameDay(entry.createdAt, createdAt)
                    }

                    if (sameDayDiaryExists) {
                        waiting++
                        continue
                    }

                    val entry = DiaryEntry(
                        id = id,
                        userId = ownerId,
                        title = data.getString("title"),
                        content = data.getString("content"),
                        mood = if (data.isNull("mood")) null else data.getString("mood"),
                        createdAt = createdAt,
                        updatedAt = parseServerTime(item.getString("updatedAt")),
                        photoUris = photoUris,
                        isDraft = data.getBoolean("isDraft"),
                        isDeleted = false
                    )

                    database.diaries().upsert(DiaryEntity(entry))
                    localEntries[id] = entry
                    applied++
                }

                sync.putVersion(SyncVersionEntity(ownerId, KIND, id, version))
            }

            if (canSaveCursor && waiting == 0) {
                sync.putCursor(SyncCursorEntity(cursorKey, nextCursor))
            }

            AppliedPage(
                applied = applied,
                waiting = waiting
            )
        }

        if (page.applied > 0) store.publishCurrent()

        page
    }

    private fun parseServerTime(value: String): Long {
        val withoutFraction = value.replace(fractionalSeconds, "")
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply {
            isLenient = false
        }

        return requireNotNull(parser.parse(withoutFraction)) {
            "Thời điểm cập nhật từ server không hợp lệ."
        }.time
    }

    private companion object {
        const val KIND = "DIARY"
    }
}

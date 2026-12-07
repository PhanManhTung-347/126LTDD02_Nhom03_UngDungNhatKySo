package com.example.nhom03_nhatkyso.data.mock.sharing

import android.content.Context
import android.util.AtomicFile
import androidx.room.withTransaction
import com.example.nhom03_nhatkyso.data.local.room.NhatKySoDatabase
import com.example.nhom03_nhatkyso.data.local.room.entity.LocalMetadata
import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.*
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import com.example.nhom03_nhatkyso.domain.repository.MomentRepository
import com.example.nhom03_nhatkyso.domain.repository.SharingRepository
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class LocalSharingRepository(
    context: Context,
    private val diaries: DiaryRepository,
    private val moments: MomentRepository,
    private val database: NhatKySoDatabase
) : SharingRepository {
    private val metadata = database.metadata()
    private val file = AtomicFile(File(context.filesDir, "sharing.json"))
    private val mutex = Mutex()
    private val data = MutableStateFlow<SharingStore?>(null)

    override fun observe(session: UserSession): Flow<SharingState> = flow {
        withContext(Dispatchers.IO) {
            mutex.withLock { getOrSeed(session.sharingPerson()) }
        }
        emitAll(combine(data, diaries.entries, moments.entries) { state, diaryEntries, momentEntries ->
            checkNotNull(state).snapshot(session.sharingPerson(), diaryEntries, momentEntries)
        }.distinctUntilChanged())
    }

    override suspend fun execute(session: UserSession, action: SharingAction) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val person = session.sharingPerson()
            val current = getOrSeed(person)
            val updated = current.applyAction(person, action, diaries.entries.value, moments.entries.value)
            if (updated != current) save(updated)
        }
    }

    // Serialize source removal with share commands. Persist revocation before hiding the
    // source, so an interrupted deletion can never restore a previous grant.
    internal suspend fun hideSource(ref: SharedRef, ownerId: String, hide: suspend () -> Unit) {
        mutex.withLock {
            val current = read()
            val retained = current.grants.filterNot { it.ref == ref && it.owner.id == ownerId }
            if (retained.size != current.grants.size) save(current.copy(grants = retained))
            hide()
        }
    }

    internal suspend fun restorePrivately(replace: suspend () -> Unit) = mutex.withLock {
        val current = read()
        val privateState = current.copy(grants = current.grants.filter { it.ref in current.demoBodies })
        database.withTransaction {
            if (privateState != current) metadata.put(LocalMetadata(DEMO_KEY, privateState.encode()))
            replace()
        }
        data.value = privateState
    }

    private suspend fun getOrSeed(person: SharePerson): SharingStore {
        val current = read()
        if (person.id in current.seeded && person.id in current.notificationSeeds) return current
        val content = if (person.id in current.seeded) current else current.seedSharing(person)
        val seeded = content.seedNotifications(person)
        save(seeded)
        return seeded
    }

    private suspend fun read(): SharingStore = data.value ?: run {
        val saved = metadata.get(DEMO_KEY)
        val current = if (saved != null) SharingStore.decode(saved) else {
            val old = try {
                file.openRead().bufferedReader().use { SharingStore.decode(it.readText()) }
            } catch (_: FileNotFoundException) {
                if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) {
                    error("Không đọc được dữ liệu chia sẻ cũ.")
                }
                SharingStore()
            }
            metadata.put(LocalMetadata(DEMO_KEY, old.encode()))
            old
        }
        data.value = current
        current
    }

    private suspend fun save(state: SharingStore) {
        metadata.put(LocalMetadata(DEMO_KEY, state.encode()))
        data.value = state
    }

    private companion object { const val DEMO_KEY = "sharing_demo" }

}

private fun UserSession.sharingPerson(): SharePerson {
    require(role == UserRole.USER && !isLocal && id.isNotBlank() && NksValidation.email(email) == null) {
        "Hãy đăng nhập bằng tài khoản để sử dụng chia sẻ."
    }
    return SharePerson(id, displayName, NksValidation.emailKey(email))
}

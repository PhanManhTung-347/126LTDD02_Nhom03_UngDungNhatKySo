package com.example.nhom03_nhatkyso

import android.app.Application
import android.os.Build
import com.example.nhom03_nhatkyso.data.local.ProfilePhotoStore
import com.example.nhom03_nhatkyso.data.local.backup.LocalSnapshot
import com.example.nhom03_nhatkyso.data.remote.DiaryMediaSync
import com.example.nhom03_nhatkyso.data.repository.sync.DiaryPullSync
import com.example.nhom03_nhatkyso.data.repository.sync.DiaryPushSync
import com.example.nhom03_nhatkyso.data.local.room.NhatKySoDatabase
import com.example.nhom03_nhatkyso.data.repository.RoomActivityLocationRepository
import com.example.nhom03_nhatkyso.data.repository.RoomActivityRepository
import com.example.nhom03_nhatkyso.data.repository.RoomDiaryRepository
import com.example.nhom03_nhatkyso.data.repository.RoomMomentRepository
import com.example.nhom03_nhatkyso.data.local.room.RoomPersonalStore
import com.example.nhom03_nhatkyso.data.repository.RoomUserProfileRepository
import com.example.nhom03_nhatkyso.data.mock.sharing.LocalSharingRepository
import com.example.nhom03_nhatkyso.data.remote.BackendHttp
import com.example.nhom03_nhatkyso.data.remote.BackendSessionManager
import com.example.nhom03_nhatkyso.data.local.auth.RefreshVault
import com.example.nhom03_nhatkyso.data.repository.RemoteAuthRepository
import com.example.nhom03_nhatkyso.data.repository.RemoteSharingRepository
import com.example.nhom03_nhatkyso.domain.model.UserRole
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.domain.repository.ActivityCategoryRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityLocationRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import com.example.nhom03_nhatkyso.domain.repository.AuthRepository
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import com.example.nhom03_nhatkyso.domain.repository.MomentRepository
import com.example.nhom03_nhatkyso.domain.repository.SharingRepository
import com.example.nhom03_nhatkyso.domain.repository.UserProfileRepository
import com.example.nhom03_nhatkyso.feature.admin.DemoAdminAuth
import com.example.nhom03_nhatkyso.domain.repository.RoleLoginRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiPreviewRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiUiConfig
import com.example.nhom03_nhatkyso.feature.user.ai.FirebaseAiRepository

class AppContainer(context: Application) {

    private val application = context as NhatKySoApplication

    val settingsRepository = application.settingsRepository

    val reminderScheduler = application.reminderScheduler

    val demoAdminAuth = DemoAdminAuth(context)

    val aiRepository: AiRepository by lazy {
        if (AiUiConfig.previewEnabled) {
            AiPreviewRepository()
        } else {
            FirebaseAiRepository(context.applicationContext)
        }
    }

    internal val backendHttp = BackendHttp(
        BuildConfig.NKS_BASE_URL
    )

    internal val backendSessions = BackendSessionManager(
        backendHttp,
        RefreshVault(context),
        Build.MODEL.ifBlank { "Android" }
    )

    internal val adminApiRepository = com.example.nhom03_nhatkyso.data.repository.AdminApiRepository(backendSessions)

    internal val remoteAuth = RemoteAuthRepository(
        backendHttp,
        backendSessions
    )

    val authRepository: AuthRepository = remoteAuth

    val roleLoginRepository: RoleLoginRepository =
        remoteAuth.roleLogin

    internal val personalStore = RoomPersonalStore(
        NhatKySoDatabase.open(context),
        context.filesDir
    )

    internal val diaryMediaSync by lazy {
        DiaryMediaSync(
            context = context,
            sessions = backendSessions
        )
    }

    private val diaryPushSync by lazy {
        DiaryPushSync(
            store = personalStore,
            sessions = backendSessions,
            media = diaryMediaSync
        )
    }

    private val diaryPullSync by lazy {
        DiaryPullSync(
            store = personalStore,
            sessions = backendSessions,
            media = diaryMediaSync
        )
    }

    internal val diarySyncRepository by lazy {
        com.example.nhom03_nhatkyso.data.repository.sync.DiarySyncRepository(diaryPushSync, diaryPullSync, personalStore, backendSessions)
    }

    private fun isRemoteUser(owner: String): Boolean = session?.let {
        it.id == owner && it.role == UserRole.USER && !it.isLocal
    } == true

    val diaryRepository: DiaryRepository = RoomDiaryRepository(
        store = personalStore,
        canSyncOwner = { ownerId ->
            val current = session

            current != null &&
                    current.id == ownerId &&
                    current.role == UserRole.USER &&
                    !current.isLocal
        },
        hideFromSharing = { ref, ownerId, hide ->
            localSharingRepository.hideSource(
                ref,
                ownerId,
                hide
            )
        }
    )

    val momentRepository: MomentRepository =
        RoomMomentRepository(personalStore, ::isRemoteUser) { ref, ownerId, hide ->
            localSharingRepository.hideSource(
                ref,
                ownerId,
                hide
            )
        }

    private val localSharingRepository by lazy {
        LocalSharingRepository(
            context,
            diaryRepository,
            momentRepository,
            personalStore.db
        )
    }

    val sharingRepository: SharingRepository by lazy {
        RemoteSharingRepository(context, backendSessions, diarySyncRepository, localSharingRepository) { session }
    }

    internal suspend fun restorePersonalData(
        snapshot: LocalSnapshot
    ) {
        personalStore.restore(
            snapshot,
            localSharingRepository::restorePrivately
        )
    }

    private val localActivityRepository =
        RoomActivityRepository(personalStore, ::isRemoteUser)

    val activityRepository: ActivityRepository =
        localActivityRepository

    val categoryRepository: ActivityCategoryRepository =
        localActivityRepository

    val activityLocationRepository: ActivityLocationRepository =
        RoomActivityLocationRepository(personalStore, ::isRemoteUser)

    val profileRepository: UserProfileRepository =
        RoomUserProfileRepository(personalStore, ::isRemoteUser)

    val profilePhotoStore = ProfilePhotoStore(context)

    internal val cloudTools by lazy {
        com.example.nhom03_nhatkyso.data.repository.CloudToolsRepository(
            backendSessions, diarySyncRepository, activityRepository
        )
    }

    @Volatile
    var session: UserSession? = null
        set(value) {
            field = value

            reminderScheduler.selectAccount(
                value?.takeIf {
                    it.role == UserRole.USER
                }?.id
            )
        }
        get() {
            val current = field ?: return null

            val profile = profileRepository.profiles.value
                .firstOrNull {
                    it.userId == current.id
                }
                ?: return current

            return current.copy(
                displayName = profile.displayName.ifBlank {
                    profile.fullName
                }
            )
        }
}

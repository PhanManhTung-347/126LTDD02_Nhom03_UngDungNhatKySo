package com.example.nhom03_nhatkyso

import android.app.Application

import com.example.nhom03_nhatkyso.core.reminder.DiaryNotifications
import com.example.nhom03_nhatkyso.core.reminder.DiaryReminderScheduler
import com.example.nhom03_nhatkyso.data.local.LocalUserSettingsRepository
import com.example.nhom03_nhatkyso.data.local.ProfilePhotoStore
import com.example.nhom03_nhatkyso.data.local.room.*
import com.example.nhom03_nhatkyso.data.mock.FakeAuthRepository
import com.example.nhom03_nhatkyso.data.mock.sharing.LocalSharingRepository
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.domain.repository.ActivityCategoryRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityLocationRepository
import com.example.nhom03_nhatkyso.domain.repository.ActivityRepository
import com.example.nhom03_nhatkyso.domain.repository.AuthRepository
import com.example.nhom03_nhatkyso.domain.repository.DiaryRepository
import com.example.nhom03_nhatkyso.domain.repository.MomentRepository
import com.example.nhom03_nhatkyso.domain.repository.SharingRepository
import com.example.nhom03_nhatkyso.domain.repository.UserProfileRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiPreviewRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiRepository
import com.example.nhom03_nhatkyso.feature.user.ai.AiUiConfig


class NhatKySoApplication : Application() {

    val settingsRepository by lazy {
        LocalUserSettingsRepository(this)
    }

    val reminderScheduler by lazy {
        DiaryReminderScheduler(this, settingsRepository)
    }

    val container: AppContainer by lazy {
        AppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()



        DiaryNotifications.createChannel(this)
    }
}

class AppContainer(context: Application) {

    val demoAdminAuth =
        com.example.nhom03_nhatkyso.feature.admin.DemoAdminAuth(context)

    val aiRepository: AiRepository by lazy {
        if (AiUiConfig.previewEnabled) {
            AiPreviewRepository()
        } else {
            AiPreviewRepository()
        }
    }

    private val application = context as NhatKySoApplication

    val settingsRepository = application.settingsRepository

    val reminderScheduler = application.reminderScheduler

    val authRepository: AuthRepository =
        FakeAuthRepository(context)

    val roleLoginRepository:
            com.example.nhom03_nhatkyso.feature.auth.RoleLoginRepository =
        com.example.nhom03_nhatkyso.feature.auth.DemoRoleLoginRepository(
            authRepository,
            demoAdminAuth
        ) { user ->
            com.example.nhom03_nhatkyso.data.mock.PresentationDemo.ensure(
                this,
                user,
                context
            )
        }

    internal val personalStore = RoomPersonalStore(
        NhatKySoDatabase.open(context),
        context.filesDir
    )

    val diaryRepository: DiaryRepository =
        RoomDiaryRepository(personalStore) { ref, ownerId, hide ->
            localSharingRepository.hideSource(ref, ownerId, hide)
        }

    val momentRepository: MomentRepository =
        RoomMomentRepository(personalStore) { ref, ownerId, hide ->
            localSharingRepository.hideSource(ref, ownerId, hide)
        }

    private val localSharingRepository by lazy {
        LocalSharingRepository(
            context,
            diaryRepository,
            momentRepository,
            personalStore.db
        )
    }

    val sharingRepository: SharingRepository
        get() = localSharingRepository

    internal suspend fun restorePersonalData(
        snapshot:
        com.example.nhom03_nhatkyso.data.local.backup.LocalSnapshot
    ) = personalStore.restore(
        snapshot,
        localSharingRepository::restorePrivately
    )

    private val localActivityRepository =
        RoomActivityRepository(personalStore)

    val activityRepository: ActivityRepository =
        localActivityRepository

    val categoryRepository: ActivityCategoryRepository =
        localActivityRepository

    val activityLocationRepository: ActivityLocationRepository =
        RoomActivityLocationRepository(personalStore)

    val profileRepository: UserProfileRepository =
        RoomUserProfileRepository(personalStore)

    val profilePhotoStore = ProfilePhotoStore(context)

    var session: UserSession? = null
        set(value) {
            field = value

            reminderScheduler.selectAccount(
                value?.takeIf {
                    it.role ==
                            com.example.nhom03_nhatkyso.domain.model.UserRole.USER
                }?.id
            )
        }
        get() {
            val current = field ?: return null

            val profile = profileRepository.profiles.value
                .firstOrNull {
                    it.userId == current.id
                }

            return if (profile != null) {
                current.copy(
                    displayName = profile.displayName.ifBlank {
                        profile.fullName
                    }
                )
            } else {
                current
            }
        }
}
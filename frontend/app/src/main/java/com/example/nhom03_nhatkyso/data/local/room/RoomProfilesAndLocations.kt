package com.example.nhom03_nhatkyso.data.local.room

import com.example.nhom03_nhatkyso.core.validation.NksValidation
import com.example.nhom03_nhatkyso.domain.model.ActivityLocationPoint
import com.example.nhom03_nhatkyso.domain.model.UserProfile
import com.example.nhom03_nhatkyso.domain.model.UserSession
import com.example.nhom03_nhatkyso.domain.repository.ActivityLocationRepository
import com.example.nhom03_nhatkyso.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.asStateFlow

internal class RoomUserProfileRepository(private val store: RoomPersonalStore) : UserProfileRepository {
    override val profiles = store.profiles.asStateFlow()

    override suspend fun getOrCreate(user: UserSession): UserProfile = store.write {
        profiles.value.firstOrNull { it.userId == user.id } ?: run {
            val name = NksValidation.clean(user.displayName).ifBlank { "Bạn" }
            UserProfile(user.id, name, name).also { put(it) }
        }
    }

    override suspend fun save(profile: UserProfile): UserProfile = store.write {
        require(profile.userId.isNotBlank()) { "Thiếu tài khoản lưu hồ sơ." }
        NksValidation.requireValid(*NksValidation.profile(profile.fullName, profile.displayName, profile.bio).values.toTypedArray())
        val name = NksValidation.clean(profile.fullName)
        profile.copy(fullName = name, displayName = NksValidation.clean(profile.displayName).ifBlank { name },
            bio = NksValidation.clean(profile.bio), updatedAt = System.currentTimeMillis()).also { put(it) }
    }

    private suspend fun put(profile: UserProfile) {
        store.db.profiles().upsert(ProfileEntity(profile))
        store.profiles.value = store.profiles.value.filterNot { it.userId == profile.userId } + profile
    }
}

internal class RoomActivityLocationRepository(private val store: RoomPersonalStore) : ActivityLocationRepository {
    override val points = store.points.asStateFlow()

    override suspend fun savePoint(point: ActivityLocationPoint) = store.write {
        require(point.userId.isNotBlank() && point.activityId.isNotBlank() && point.recordedAt > 0L) {
            "Điểm GPS thiếu thông tin."
        }
        NksValidation.requireValid(NksValidation.location(point.latitude, point.longitude, point.accuracyMeters))
        val activity = store.activities.value.firstOrNull { it.id == point.activityId && it.userId == point.userId }
        if (activity == null || activity.isDeleted || activity.isPaused || activity.endedAt != null || !activity.gpsEnabled) {
            return@write
        }
        val previous = points.value.lastOrNull { it.activityId == point.activityId }
        if (previous != null && point.recordedAt <= previous.recordedAt) return@write
        if (store.db.points().insert(ActivityLocationEntity(point)) != -1L) {
            store.points.value = points.value + point
        }
    }

    override suspend fun deletePoints(activityId: String) = store.write {
        store.db.points().delete(activityId)
        store.points.value = points.value.filterNot { it.activityId == activityId }
    }
}

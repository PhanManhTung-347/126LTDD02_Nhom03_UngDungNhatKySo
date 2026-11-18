package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.UserProfile
import com.example.nhom03_nhatkyso.domain.model.UserSession
import kotlinx.coroutines.flow.StateFlow

interface UserProfileRepository {
    val profiles: StateFlow<List<UserProfile>>
    suspend fun getOrCreate(user: UserSession): UserProfile
    suspend fun save(profile: UserProfile): UserProfile
}
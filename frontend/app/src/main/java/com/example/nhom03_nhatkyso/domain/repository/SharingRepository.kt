package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.*
import kotlinx.coroutines.flow.Flow

interface SharingRepository {
    fun observe(session: UserSession): Flow<SharingState>
    suspend fun execute(session: UserSession, action: SharingAction)
}

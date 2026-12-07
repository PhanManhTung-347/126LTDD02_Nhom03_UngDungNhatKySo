package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.*
import kotlinx.coroutines.flow.Flow

interface SharingRepository {
    fun observe(session: UserSession): Flow<SharingState>
    fun observeDetail(session: UserSession, ref: SharedRef): Flow<SharingState> = observe(session)
    suspend fun execute(session: UserSession, action: SharingAction)
}

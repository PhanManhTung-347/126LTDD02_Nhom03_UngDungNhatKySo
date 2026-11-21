package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.MomentEntry
import kotlinx.coroutines.flow.StateFlow

interface MomentRepository {
    val entries: StateFlow<List<MomentEntry>>
    suspend fun save(moment: MomentEntry)
}
package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.ActivityEntry
import kotlinx.coroutines.flow.StateFlow

interface ActivityRepository {
    val entries: StateFlow<List<ActivityEntry>>

    suspend fun saveActivity(entry: ActivityEntry)
}
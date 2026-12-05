package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.ActivityLocationPoint
import kotlinx.coroutines.flow.StateFlow

interface ActivityLocationRepository {
    val points: StateFlow<List<ActivityLocationPoint>>

    suspend fun savePoint(point: ActivityLocationPoint)

    suspend fun deletePoints(activityId: String)
}
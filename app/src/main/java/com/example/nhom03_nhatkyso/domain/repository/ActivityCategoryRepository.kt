package com.example.nhom03_nhatkyso.domain.repository

import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import kotlinx.coroutines.flow.StateFlow

interface ActivityCategoryRepository {
    val categories: StateFlow<List<ActivityCategory>>
    val readError: String?
    suspend fun ensureCategories(userId: String)
    suspend fun saveCategory(userId: String, id: String?, name: String, description: String,
                             iconKey: String, colorKey: String)
    suspend fun deleteCategory(userId: String, id: String)
}
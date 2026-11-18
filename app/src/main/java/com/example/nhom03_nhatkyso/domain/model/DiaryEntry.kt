package com.example.nhom03_nhatkyso.domain.model

data class DiaryEntry(
    val id: String,
    val userId: String,
    val title: String,
    val content: String,
    val mood: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val photoUris: List<String> = emptyList(),
    val isDraft: Boolean = false,
    val isDeleted: Boolean = false
)
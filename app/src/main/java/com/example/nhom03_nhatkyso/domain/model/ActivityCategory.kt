package com.example.nhom03_nhatkyso.domain.model

data class ActivityCategory(
    val id: String,
    val userId: String,
    val name: String,
    val description: String = "",
    val iconKey: String = "spark",
    val colorKey: String = "teal",
    val systemKey: String? = null
) {
    val isOther: Boolean get() = systemKey == "other"
}
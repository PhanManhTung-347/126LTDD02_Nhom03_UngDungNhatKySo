package com.example.nhom03_nhatkyso.feature.user.ai

import android.os.Bundle


enum class AiTask { DRAFT, POLISH, TITLES, QUESTIONS, WEEK, CAPTION }

data class AiInput(
    val owner: String,
    val mode: String,
    val title: String = "",
    val body: String = "",
    val photo: String = "",
    val range: String = "",
    val counts: String = "",
    val moods: String = "",
    val sourceSummary: String = "",
    val returnLabel: String = "Trở lại"
) {
    fun bundle() = Bundle().apply {
        putString("owner", owner); putString("mode", mode)
        putString("title", title); putString("body", body); putString("photo", photo)
        putString("range", range); putString("counts", counts); putString("moods", moods)
        putString("sourceSummary", sourceSummary); putString("returnLabel", returnLabel)
    }

    companion object {
        fun read(b: Bundle) = AiInput(
            b.getString("owner").orEmpty(), b.getString("mode") ?: "diary",
            b.getString("title").orEmpty(), b.getString("body").orEmpty(),
            b.getString("photo").orEmpty(), b.getString("range").orEmpty(),
            b.getString("counts").orEmpty(), b.getString("moods").orEmpty(),
            b.getString("sourceSummary").orEmpty(), b.getString("returnLabel") ?: "Trở lại"
        )
    }
}

data class AiSuggestion(
    val title: String = "",
    val body: String = "",
    val options: List<String> = emptyList()
) {
    fun bundle() = Bundle().apply {
        putString("title", title); putString("body", body)
        putStringArrayList("options", ArrayList(options))
    }
    companion object {
        fun read(b: Bundle) = AiSuggestion(b.getString("title").orEmpty(),
            b.getString("body").orEmpty(), b.getStringArrayList("options").orEmpty())
    }
}

enum class AiStage { INTRO, LOADING, RESULT, ERROR }
data class AiState(
    val stage: AiStage = AiStage.INTRO,
    val task: AiTask = AiTask.DRAFT,
    val suggestion: AiSuggestion = AiSuggestion(),
    val selected: Int = 0,
    val error: String = ""
)
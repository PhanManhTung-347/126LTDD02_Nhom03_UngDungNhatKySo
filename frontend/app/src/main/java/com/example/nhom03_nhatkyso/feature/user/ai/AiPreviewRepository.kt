package com.example.nhom03_nhatkyso.feature.user.ai

import kotlinx.coroutines.delay
import com.example.nhom03_nhatkyso.BuildConfig

interface AiRepository {
    suspend fun generate(input: AiInput, task: AiTask, variation: Int): AiSuggestion
}

/** Bước 15: dữ liệu xem thử cục bộ, KHÔNG gọi Gemini, KHÔNG phân tích ảnh. */
class AiPreviewRepository : AiRepository {
    override suspend fun generate(input: AiInput, task: AiTask, variation: Int): AiSuggestion {
        delay(900) // Chỉ để kiểm tra màn loading; xóa khi nối API thật.
        if (AiUiConfig.simulateError) error("Lỗi mô phỏng để kiểm tra nút Thử lại.")
        val text = input.body.trim()
        val names = listOf("Một ngày đáng nhớ", "Những điều nhỏ của hôm nay", "Ghi lại một chút bình yên")
        val options = names.drop(variation % 3) + names.take(variation % 3)
        return when (task) {
            AiTask.DRAFT, AiTask.POLISH -> AiSuggestion(
                input.title.ifBlank { options.first() }, text
            )
            AiTask.TITLES -> AiSuggestion(options = options)
            AiTask.QUESTIONS -> AiSuggestion(options = listOf(
                "Điều gì khiến bạn nhớ nhất hôm nay?",
                "Bạn muốn kể thêm về một việc nhỏ nào?",
                "Bạn muốn dành điều gì cho ngày mai?"
            ))
            AiTask.WEEK -> AiSuggestion("Những điều bạn đã ghi lại",
                "${input.counts}\n\n${input.sourceSummary}\n\n" +
                        "Bạn muốn mang điều gì sang tuần mới?")
            AiTask.CAPTION -> AiSuggestion(
                input.title.ifBlank { if (variation % 2 == 0) "Một khoảnh khắc của tôi" else "Điều muốn giữ lại" },
                text.ifBlank { "Một khoảnh khắc mình muốn lưu lại hôm nay." }
            )
        }
    }
}

object AiUiConfig {
    internal var firebaseAvailable = false
    val previewEnabled: Boolean get() = !firebaseAvailable || BuildConfig.NKS_AI_PREVIEW
    val label: String get() = if (previewEnabled)
        "DỮ LIỆU MINH HỌA · KHÔNG GỌI GEMINI"
    else "GEMINI · GỢI Ý CẦN ĐƯỢC BẠN XEM LẠI"
    const val simulateError = false
    val MODEL_NAME: String get() = BuildConfig.NKS_AI_MODEL
    const val TIMEOUT_MILLIS = 25_000L
    const val MIN_REQUEST_INTERVAL_MILLIS = 5_000L
}

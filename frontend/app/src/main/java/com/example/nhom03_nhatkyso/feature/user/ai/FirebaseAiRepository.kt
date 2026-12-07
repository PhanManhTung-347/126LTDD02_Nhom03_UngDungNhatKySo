package com.example.nhom03_nhatkyso.feature.user.ai

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import java.io.IOException

class FirebaseAiRepository(context: Context) : AiRepository {

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private var lastStartedAt: Long? = null

    private val model by lazy { createModel(896) }
    private val longEditModel by lazy { createModel(6144) }

    private fun createModel(outputTokens: Int) =
        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel(
            modelName = AiUiConfig.MODEL_NAME,
            generationConfig = generationConfig {
                maxOutputTokens = outputTokens
                responseMimeType = "application/json"
                responseSchema = Schema.obj(
                    mapOf(
                        "title" to Schema.string(),
                        "body" to Schema.string(),
                        "options" to Schema.array(Schema.string())
                    )
                )
            },
            systemInstruction = content {
                text(AiPromptFactory.systemInstruction)
            }
        )

    override suspend fun generate(
        input: AiInput,
        task: AiTask,
        variation: Int
    ): AiSuggestion {
        AiRequestRules.error(input, task)?.let { message ->
            throw AiUserException(message)
        }

        if (!mutex.tryLock()) {
            throw AiUserException("Một yêu cầu AI đang xử lý. Hãy đợi kết quả.")
        }

        try {
            val now = SystemClock.elapsedRealtime()

            if (
                lastStartedAt?.let {
                    now - it < AiUiConfig.MIN_REQUEST_INTERVAL_MILLIS
                } == true
            ) {
                throw AiUserException(
                    "Bạn vừa gửi yêu cầu. Hãy đợi khoảng 5 giây rồi thử lại."
                )
            }

            lastStartedAt = now

            val longEdit = task == AiTask.POLISH && input.body.length > 1800
            val selectedModel = if (longEdit) longEditModel else model
            val timeout = if (longEdit) 40_000L else AiUiConfig.TIMEOUT_MILLIS
            return withTimeout(timeout) {
                val prompt = AiPromptFactory.create(input, task, variation)
                val jpeg = if (task == AiTask.CAPTION) {
                    AiPhotoUpload.jpeg(appContext, input.photo)
                } else {
                    null
                }

                val request = content {
                    text(prompt)
                    if (jpeg != null) inlineData(jpeg, "image/jpeg")
                }

                val response = selectedModel.generateContent(request)

                if (response.candidates.firstOrNull()?.finishReason != FinishReason.STOP) {
                    throw AiUserException(
                        "Gemini chưa tạo xong kết quả hợp lệ. Hãy thử lại."
                    )
                }

                AiOutputParser.parse(response.text.orEmpty(), task)
            }
        } catch (error: TimeoutCancellationException) {
            Log.e("DiaryAI", "Yêu cầu Gemini bị timeout", error)

            throw AiUserException(
                "Gemini phản hồi quá lâu. Hãy kiểm tra mạng rồi thử lại."
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Log.e("DiaryAI", "Gọi Gemini thất bại", error)

            throw AiUserException(userMessage(error))
        } finally {
            mutex.unlock()
        }
    }

    private fun userMessage(error: Exception): String = when (error) {
        is AiUserException ->
            error.message.orEmpty()

        is PromptBlockedException,
        is ContentBlockedException ->
            "Gemini chưa thể tạo gợi ý cho nội dung này. " +
                    "Bạn có thể tự viết hoặc điều chỉnh nội dung gửi."

        is QuotaExceededException ->
            "Đã đạt giới hạn AI của dự án. Hãy thử lại sau hoặc kiểm tra quota trong AI Studio."

        is InvalidAPIKeyException,
        is APINotConfiguredException,
        is ServiceDisabledException ->
            "Dịch vụ AI chưa được cấu hình đầy đủ. Kiểm tra dự án Firebase và AI Logic."

        is PermissionMissingException ->
            "Yêu cầu AI chưa được cấp quyền. Kiểm tra App Check và cấu hình dự án."

        is UnsupportedUserLocationException ->
            "Dịch vụ AI chưa khả dụng cho vị trí kết nối hiện tại."

        is RequestTimeoutException ->
            "Gemini phản hồi quá lâu. Hãy thử lại sau."

        is ResponseStoppedException ->
            "Kết quả bị dừng trước khi hoàn tất. Hãy thử nội dung ngắn hơn."

        is IOException ->
            "Không đọc được ảnh hoặc không kết nối được mạng. Hãy kiểm tra rồi thử lại."

        is SecurityException ->
            "Không còn quyền đọc ảnh. Hãy quay lại chọn ảnh."

        is IllegalArgumentException ->
            error.message ?: "Dữ liệu gửi AI không hợp lệ."

        else ->
            "Không tạo được gợi ý lúc này. Kiểm tra mạng, App Check, model và quota rồi thử lại."
    }
}

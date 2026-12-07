package com.example.nhom03_nhatkyso.feature.user.ai

import com.example.nhom03_nhatkyso.core.validation.NksValidation
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class AiUserException(message: String) : IllegalArgumentException(message)

object AiOutputParser {
    fun parse(raw: String, task: AiTask): AiSuggestion {
        if (raw.isBlank() || raw.length > 100000) invalid()
        val obj = try {
            val reader = JSONTokener(raw)
            val value = reader.nextValue() as? JSONObject ?: invalid()
            if (reader.nextClean() != 0.toChar()) invalid()
            value
        } catch (_: Exception) { invalid() }
        fun string(key: String): String = (obj.opt(key) as? String)?.trim() ?: invalid()
        val title = string("title")
        val body = string("body")
        val array = obj.opt("options") as? JSONArray ?: invalid()
        if (array.length() > 3) invalid()
        val options = List(array.length()) { index ->
            (array.opt(index) as? String)?.trim() ?: invalid()
        }
        fun checkText(value: String, max: Int, required: Boolean = false) {
            if (NksValidation.text(value, "Kết quả AI", max, required) != null) invalid()
        }
        when (task) {
            AiTask.TITLES, AiTask.QUESTIONS -> {
                if (title.isNotEmpty() || body.isNotEmpty() || options.size != 3 || options.distinct().size != 3) invalid()
                options.forEach { checkText(it, if (task == AiTask.TITLES) 120 else 300, true) }
            }
            else -> {
                if (options.isNotEmpty()) invalid()
                checkText(title, 120, task != AiTask.POLISH)
                checkText(body, when (task) {
                    AiTask.CAPTION -> 1000
                    AiTask.POLISH -> 20000
                    else -> 6000
                }, true)
            }
        }
        return AiSuggestion(title, body, options)
    }

    private fun invalid(): Nothing = throw AiUserException(
        "Gợi ý nhận được chưa đúng định dạng hoặc vượt giới hạn. Bạn có thể thử lại; bản viết vẫn được giữ."
    )
}
package com.example.nhom03_nhatkyso.data.remote

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MAX_MEDIA_BYTES = 5 * 1024 * 1024

internal class ApiFailure(
    val status: Int,
    val body: String
) : Exception(
    runCatching {
        val problem = JSONObject(body)
        problem.optString("detail").ifBlank { problem.optString("title") }
    }.getOrDefault("").ifBlank { "Yêu cầu chưa thành công (HTTP $status)." }
) {
    fun problem(): JSONObject =
        runCatching { JSONObject(body) }.getOrElse { JSONObject() }
}

internal data class ApiReply(
    val status: Int,
    val body: String
) {
    fun json(): JSONObject =
        if (body.isBlank()) JSONObject() else JSONObject(body)
}

internal fun json(vararg fields: Pair<String, Any?>): JSONObject =
    JSONObject().apply {
        fields.forEach { (key, value) ->
            put(key, value ?: JSONObject.NULL)
        }
    }

internal fun InputStream.readBoundedMedia(): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)

    while (true) {
        val count = read(buffer)
        if (count < 0) break

        require(output.size() + count <= MAX_MEDIA_BYTES) {
            "Ảnh vượt giới hạn 5 MiB."
        }
        output.write(buffer, 0, count)
    }

    require(output.size() > 0) { "Ảnh không có dữ liệu." }
    return output.toByteArray()
}

internal class BackendHttp(private val base: String) {

    suspend fun call(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null
    ): ApiReply = withContext(Dispatchers.IO) {
        val connection = open(method, path, token)

        try {
            connection.setRequestProperty(
                "Accept",
                "application/json, application/problem+json"
            )

            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)

                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=utf-8"
                )

                connection.outputStream.use { output ->
                    output.write(bytes)
                }
            }

            val status = requireSuccess(connection)
            val text = if (status == HttpURLConnection.HTTP_NO_CONTENT) {
                ""
            } else {
                connection.inputStream.bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            }

            ApiReply(status, text)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun media(
        token: String,
        mediaId: String,
        photo: ByteArray? = null
    ): ByteArray = withContext(Dispatchers.IO) {
        val id = UUID.fromString(mediaId).toString()
        val method = if (photo == null) "GET" else "POST"
        val path = if (photo == null) {
            "/api/media/$id"
        } else {
            "/api/media?mediaId=$id"
        }

        val connection = open(method, path, token)

        try {
            if (photo != null) {
                require(photo.size in 1..MAX_MEDIA_BYTES) {
                    "Mỗi ảnh phải có dữ liệu và tối đa 5 MiB."
                }
                writeMultipartPhoto(connection, photo)
            }

            requireSuccess(connection)
            connection.inputStream.use { it.readBoundedMedia() }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(
        method: String,
        path: String,
        token: String?
    ): HttpURLConnection {
        require(path.startsWith("/api/")) { "Đường dẫn API không hợp lệ." }

        return (URL(base.trimEnd('/') + path).openConnection() as HttpURLConnection)
            .apply {
                requestMethod = method
                connectTimeout = 6_000
                readTimeout = 25_000
                instanceFollowRedirects = false

                if (token != null) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
    }

    private fun requireSuccess(connection: HttpURLConnection): Int {
        val status = connection.responseCode

        if (status !in 200..299) {
            val body = connection.errorStream
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            throw ApiFailure(status, body)
        }

        return status
    }

    private fun writeMultipartPhoto(
        connection: HttpURLConnection,
        photo: ByteArray
    ) {
        val boundary = "nks-${UUID.randomUUID()}"
        val header = (
                "--$boundary\r\n" +
                        "Content-Disposition: form-data; name=\"file\"; filename=\"photo\"\r\n" +
                        "Content-Type: application/octet-stream\r\n\r\n"
                ).toByteArray(Charsets.UTF_8)
        val ending = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        connection.doOutput = true
        connection.setRequestProperty(
            "Content-Type",
            "multipart/form-data; boundary=$boundary"
        )
        connection.setFixedLengthStreamingMode(header.size + photo.size + ending.size)

        connection.outputStream.use { output ->
            output.write(header)
            output.write(photo)
            output.write(ending)
        }
    }
}

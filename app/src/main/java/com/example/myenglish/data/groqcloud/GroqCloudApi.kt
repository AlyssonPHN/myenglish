package com.example.myenglish.data.groqcloud

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.example.myenglish.data.http.call
import org.json.JSONArray
import org.json.JSONObject

data class GroqCloudModel(val id: String)

class GroqCloudException(val code: Int, message: String) : Exception(message)

class GroqCloudApi(private val client: OkHttpClient) {
    suspend fun listModels(apiKey: String): List<GroqCloudModel> {
        val request = Request.Builder()
            .url("$BASE_URL/models")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()
        val response = client.call(request)
        return GroqCloudParser.parseModels(response.code, response.body)
    }

    suspend fun generate(apiKey: String, model: String, prompt: String, jsonOutput: Boolean = false): String {
        val body = JSONObject()
            .put("model", model.trim())
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        if (jsonOutput) body.put("response_format", JSONObject().put("type", "json_object"))
        val request = Request.Builder()
            .url("$BASE_URL/chat/completions")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val response = client.call(request)
        return GroqCloudParser.parseCompletion(response.code, response.body)
    }

    suspend fun transcribe(apiKey: String, bytes: ByteArray, mimeType: String): String {
        val extension = mimeType.substringAfter('/').substringBefore(';').ifBlank { "ogg" }
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-large-v3-turbo")
            .addFormDataPart("language", "en")
            .addFormDataPart("response_format", "json")
            .addFormDataPart("file", "answer.$extension", bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        val request = Request.Builder()
            .url("$BASE_URL/audio/transcriptions")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(requestBody)
            .build()
        val response = client.call(request)
        return GroqCloudParser.parseTranscription(response.code, response.body)
    }

    private companion object {
        const val BASE_URL = "https://api.groq.com/openai/v1"
    }
}

object GroqCloudParser {
    fun parseModels(code: Int, body: String): List<GroqCloudModel> =
        parseResponse(code, body).optJSONArray("data").orEmptyArray()
            .let { array -> (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("id") } }
            .filter { it.isNotBlank() && !it.contains("whisper", ignoreCase = true) }
            .distinct()
            .sorted()
            .map(::GroqCloudModel)

    fun parseCompletion(code: Int, body: String): String {
        val json = parseResponse(code, body)
        return json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf(String::isNotBlank)
            ?: throw GroqCloudException(code, "A API Groq Cloud retornou uma resposta vazia.")
    }

    fun parseTranscription(code: Int, body: String): String =
        parseResponse(code, body).optString("text").trim().ifBlank {
            throw GroqCloudException(code, "O Groq Cloud não conseguiu transcrever o áudio.")
        }

    private fun parseResponse(code: Int, body: String): JSONObject {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw GroqCloudException(code, "Resposta inválida do Groq Cloud (HTTP $code).")
        if (code !in 200..299) {
            val error = json.optJSONObject("error")
            val message = error?.optString("message").orEmpty().ifBlank { json.optString("message") }
            val hint = when (code) {
                401, 403 -> "API key Groq Cloud inválida."
                429 -> "Limite gratuito ou cota do Groq Cloud atingidos."
                503 -> "Groq Cloud está temporariamente indisponível."
                else -> null
            }
            throw GroqCloudException(
                code,
                listOfNotNull(hint, "Groq Cloud HTTP $code: $message".takeIf { message.isNotBlank() })
                    .joinToString(" "),
            )
        }
        return json
    }

    private fun JSONArray?.orEmptyArray() = this ?: JSONArray()
}

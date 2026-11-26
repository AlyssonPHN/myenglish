package com.example.myenglish.data.grok

import com.example.myenglish.data.gemini.GeminiException
import com.example.myenglish.data.http.call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class GrokModel(val id: String)

class GrokApi(private val client: OkHttpClient) {

    suspend fun listModels(apiKey: String): List<GrokModel> {
        val request = Request.Builder()
            .url("$BASE_URL/models")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()
        val response = client.call(request)
        return GrokParser.parseModels(response.code, response.body)
    }

    suspend fun generate(
        apiKey: String,
        model: String,
        prompt: String,
        jsonOutput: Boolean = false,
        temperature: Double = 0.9,
    ): String {
        val body = JSONObject()
            .put("model", model.trim())
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("temperature", temperature)
        if (jsonOutput) body.put("response_format", JSONObject().put("type", "json_object"))
        val request = Request.Builder()
            .url("$BASE_URL/chat/completions")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val response = client.call(request)
        return GrokParser.parseCompletion(response.code, response.body)
    }

    suspend fun transcribe(apiKey: String, bytes: ByteArray, mimeType: String): String {
        val file = "answer.${mimeType.substringAfter('/').substringBefore(';').let { if (it == "ogg") "ogg" else it }}"
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "grok-voice-transcribe-2.0")
            .addFormDataPart("language", "en")
            .addFormDataPart("format", "true")
            .addFormDataPart(
                "file",
                file,
                bytes.toRequestBody(mimeType.toMediaType()),
            )
            .build()
        val request = Request.Builder()
            .url("$BASE_URL/stt")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(requestBody)
            .build()
        val response = client.call(request)
        return GrokParser.parseTranscription(response.code, response.body)
    }

    private companion object {
        const val BASE_URL = "https://api.x.ai/v1"
    }
}

object GrokParser {
    fun parseModels(code: Int, body: String): List<GrokModel> =
        parseResponse(code, body).optJSONArray("data")
            .orEmptyArray()
            .let { array -> (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("id") } }
            .filter(String::isNotBlank)
            .distinct()
            .sorted()
            .map(::GrokModel)

    fun parseCompletion(code: Int, body: String): String {
        val json = parseResponse(code, body)
        return json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf(String::isNotBlank)
            ?: throw GeminiException(code, "A API do Grok retornou uma resposta vazia.")
    }

    fun parseTranscription(code: Int, body: String): String =
        parseResponse(code, body).optString("text").trim().ifBlank {
            throw GeminiException(code, "O Grok não conseguiu transcrever o áudio.")
        }

    private fun parseResponse(code: Int, body: String): JSONObject {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw GeminiException(code, "Resposta inválida da API Grok (HTTP $code).")
        if (code !in 200..299) {
            val error = json.optJSONObject("error")
            val message = error?.optString("message").orEmpty().ifBlank { json.optString("message") }
            val hint = when (code) {
                401, 403 -> "Chave da API xAI inválida ou sem créditos/permissão."
                429 -> "Limite de uso da API xAI atingido."
                503 -> "A API xAI está temporariamente indisponível."
                else -> null
            }
            throw GeminiException(code, listOfNotNull(hint, "Grok HTTP $code: $message".takeIf { message.isNotBlank() }).joinToString(" "))
        }
        return json
    }

    private fun JSONArray?.orEmptyArray() = this ?: JSONArray()
}

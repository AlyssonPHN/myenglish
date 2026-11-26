package com.example.myenglish.data.gemini

import com.example.myenglish.data.http.call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

class GeminiException(val code: Int, message: String) : Exception(message)

data class GeminiModel(val name: String, val displayName: String)

/** Binary content sent inline with the prompt (e.g. a voice note). Inline requests are limited to ~20 MB. */
class InlineMedia(val mimeType: String, val bytes: ByteArray)

class GeminiApi(private val client: OkHttpClient) {

    suspend fun listModels(apiKey: String): List<GeminiModel> {
        val models = mutableListOf<GeminiModel>()
        var pageToken: String? = null
        val seenTokens = mutableSetOf<String>()
        do {
            val url = "https://generativelanguage.googleapis.com/v1beta/models".toHttpUrl()
                .newBuilder()
                .addQueryParameter("pageSize", "100")
                .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                .build()
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey.trim())
                .get()
                .build()
            val response = client.call(request)
            val page = GeminiParser.parseModels(response.code, response.body)
            models += page.models
            pageToken = page.nextPageToken?.takeIf { seenTokens.add(it) }
        } while (pageToken != null)

        return models.distinctBy { it.name }.sortedBy { it.displayName.lowercase() }
    }

    suspend fun generate(
        apiKey: String,
        model: String,
        prompt: String,
        jsonOutput: Boolean = false,
        media: InlineMedia? = null,
        temperature: Double = 0.9,
    ): String {
        val generationConfig = JSONObject().put("temperature", temperature)
        if (jsonOutput) generationConfig.put("responseMimeType", "application/json")
        val parts = JSONArray()
        media?.let {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", it.mimeType)
                        .put("data", Base64.getEncoder().encodeToString(it.bytes)),
                )
            )
        }
        parts.put(JSONObject().put("text", prompt))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", generationConfig)

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/${model.trim()}:generateContent")
            .header("x-goog-api-key", apiKey.trim())
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val response = client.call(request)
        return GeminiParser.parse(response.code, response.body)
    }
}

object GeminiParser {
    data class ModelPage(val models: List<GeminiModel>, val nextPageToken: String?)

    fun parseModels(httpCode: Int, body: String): ModelPage {
        val json = parseJson(httpCode, body)
        val models = json.optJSONArray("models")
            ?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    val model = array.optJSONObject(index) ?: return@mapNotNull null
                    val methods = model.optJSONArray("supportedGenerationMethods")
                    val supportsGenerateContent = methods?.let { items ->
                        (0 until items.length()).any { items.optString(it) == "generateContent" }
                    } == true
                    val name = model.optString("name").removePrefix("models/").trim()
                    if (!supportsGenerateContent || name.isBlank()) return@mapNotNull null
                    GeminiModel(name, model.optString("displayName").ifBlank { name })
                }
            }
            .orEmpty()
        return ModelPage(models, json.optString("nextPageToken").ifBlank { null })
    }

    fun parse(httpCode: Int, body: String): String {
        val json = parseJson(httpCode, body)

        val parts = json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
        val text = parts?.let { array ->
            (0 until array.length())
                .mapNotNull { array.optJSONObject(it) }
                .filterNot { it.optBoolean("thought") }
                .joinToString("") { it.optString("text") }
        }.orEmpty().trim()
        if (text.isEmpty()) {
            val reason = json.optJSONObject("promptFeedback")?.optString("blockReason")
            throw GeminiException(httpCode, "Gemini retornou resposta vazia${reason?.let { " ($it)" } ?: ""}")
        }
        return text
    }

    private fun parseJson(httpCode: Int, body: String): JSONObject {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw GeminiException(httpCode, "Resposta inválida do Gemini (HTTP $httpCode)")
        json.optJSONObject("error")?.let { error ->
            val code = error.optInt("code", httpCode)
            val hint = when (code) {
                400 -> "Requisição inválida (verifique o modelo)."
                401, 403 -> "Gemini API key inválida ou sem permissão para listar modelos."
                404 -> "Modelo do Gemini não encontrado."
                429 -> "Cota gratuita do Gemini esgotada no momento, tente mais tarde."
                503 -> "O Gemini está temporariamente indisponível ou sobrecarregado."
                else -> null
            }
            throw GeminiException(code, listOfNotNull(hint, "Gemini $code: ${error.optString("message")}").joinToString(" "))
        }
        if (httpCode !in 200..299) throw GeminiException(httpCode, "Gemini HTTP $httpCode")
        return json
    }
}

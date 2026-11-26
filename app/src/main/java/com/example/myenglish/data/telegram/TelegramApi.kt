package com.example.myenglish.data.telegram

import com.example.myenglish.data.http.call
import com.example.myenglish.data.http.callBytes
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** A voice note (or audio file) attached to a message. */
data class TelegramAudio(
    val fileId: String,
    val durationSeconds: Int,
    val mimeType: String,
    val fileSize: Long?,
)

data class TelegramUpdate(
    val updateId: Long,
    val chatId: Long?,
    val text: String?,
    val audio: TelegramAudio? = null,
)

class TelegramException(val code: Int, message: String) : Exception(message)

class TelegramApi(private val client: OkHttpClient) {

    suspend fun getMe(token: String): String {
        val result = JSONObject(request(token, "getMe", JSONObject()))
        return result.optString("username")
    }

    suspend fun deleteWebhook(token: String) {
        request(token, "deleteWebhook", JSONObject())
    }

    /** Long polling: blocks up to [timeoutSeconds] waiting for new messages. A null offset doesn't confirm anything. */
    suspend fun getUpdates(token: String, offset: Long?, timeoutSeconds: Int): List<TelegramUpdate> {
        val body = JSONObject()
            .put("timeout", timeoutSeconds)
            .put("allowed_updates", org.json.JSONArray().put("message"))
        if (offset != null && offset > 0) body.put("offset", offset)
        val pollingClient = client.newBuilder()
            .readTimeout(timeoutSeconds + 20L, TimeUnit.SECONDS)
            .callTimeout(timeoutSeconds + 30L, TimeUnit.SECONDS)
            .build()
        return TelegramParser.parseUpdates(request(token, "getUpdates", body, pollingClient))
    }

    suspend fun sendMessage(token: String, chatId: String, text: String) {
        TelegramParser.chunk(text).forEach { part ->
            request(token, "sendMessage", JSONObject().put("chat_id", chatId).put("text", part))
        }
    }

    /** Shows "typing…" in the chat while a slow operation (e.g. audio analysis) runs. */
    suspend fun sendChatAction(token: String, chatId: String, action: String = "typing") {
        request(token, "sendChatAction", JSONObject().put("chat_id", chatId).put("action", action))
    }

    /** Downloads a file sent to the bot (Bot API limit: 20 MB). */
    suspend fun downloadFile(token: String, fileId: String): ByteArray {
        val file = JSONObject(request(token, "getFile", JSONObject().put("file_id", fileId)))
        val path = file.optString("file_path").ifBlank {
            throw TelegramException(0, "O Telegram não liberou o arquivo (pode ser maior que 20 MB).")
        }
        val request = Request.Builder()
            .url("https://api.telegram.org/file/bot${token.trim()}/$path".toHttpUrl())
            .get()
            .build()
        val response = client.callBytes(request)
        if (response.code !in 200..299) throw TelegramException(response.code, "Falha ao baixar o áudio (HTTP ${response.code}).")
        return response.bytes
    }

    /** Returns the raw JSON of the "result" field. */
    private suspend fun request(
        token: String,
        method: String,
        body: JSONObject,
        httpClient: OkHttpClient = client,
    ): String {
        val url = "https://api.telegram.org/bot${token.trim()}/$method".toHttpUrl()
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(JSON))
            .build()
        val response = httpClient.call(request)
        return TelegramParser.unwrap(response.code, response.body)
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

object TelegramParser {
    private const val MAX_MESSAGE_LENGTH = 4000

    fun unwrap(httpCode: Int, body: String): String {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: throw TelegramException(httpCode, "Resposta inválida do Telegram (HTTP $httpCode)")
        if (!json.optBoolean("ok")) {
            val code = json.optInt("error_code", httpCode)
            val description = json.optString("description", "erro desconhecido")
            val hint = when (code) {
                401, 404 -> "Token do bot inválido."
                403 -> "O bot foi bloqueado ou não pode falar com esse chat."
                409 -> "Outro app/servidor está lendo este bot (getUpdates/webhook). Use um bot exclusivo."
                429 -> "Muitas requisições ao Telegram, aguarde."
                else -> null
            }
            throw TelegramException(code, listOfNotNull(hint, "Telegram $code: $description").joinToString(" "))
        }
        return json.opt("result")?.toString().orEmpty()
    }

    fun parseUpdates(resultJson: String): List<TelegramUpdate> {
        val array = org.json.JSONArray(resultJson)
        return (0 until array.length()).map { i ->
            val update = array.getJSONObject(i)
            val message = update.optJSONObject("message")
            TelegramUpdate(
                updateId = update.getLong("update_id"),
                chatId = message?.optJSONObject("chat")?.optLong("id"),
                text = message?.takeIf { it.has("text") }?.getString("text"),
                audio = message?.let(::parseAudio),
            )
        }
    }

    /** Voice notes are OGG/Opus; "audio" covers audio files shared from other apps. */
    private fun parseAudio(message: JSONObject): TelegramAudio? {
        val (json, defaultMime) = message.optJSONObject("voice")?.let { it to "audio/ogg" }
            ?: message.optJSONObject("audio")?.let { it to "audio/mpeg" }
            ?: return null
        val fileId = json.optString("file_id").ifBlank { return null }
        return TelegramAudio(
            fileId = fileId,
            durationSeconds = json.optInt("duration"),
            mimeType = json.optString("mime_type").ifBlank { defaultMime },
            fileSize = if (json.has("file_size")) json.optLong("file_size") else null,
        )
    }

    fun chunk(text: String): List<String> {
        if (text.length <= MAX_MESSAGE_LENGTH) return listOf(text)
        val parts = mutableListOf<String>()
        var remaining = text
        while (remaining.length > MAX_MESSAGE_LENGTH) {
            val cut = remaining.lastIndexOf('\n', MAX_MESSAGE_LENGTH).takeIf { it > MAX_MESSAGE_LENGTH / 2 }
                ?: MAX_MESSAGE_LENGTH
            parts += remaining.substring(0, cut)
            remaining = remaining.substring(cut).trimStart('\n')
        }
        if (remaining.isNotEmpty()) parts += remaining
        return parts
    }
}

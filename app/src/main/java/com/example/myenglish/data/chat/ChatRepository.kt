package com.example.myenglish.data.chat

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

enum class ChatRole { USER, TUTOR }

data class ChatMessage(val role: ChatRole, val text: String)
data class ChatHistory(val messages: List<ChatMessage> = emptyList(), val pendingQuestion: String? = null)

class ChatRepository(private val store: DataStore<Preferences>) {
    val history: Flow<ChatHistory> = store.data.map { preferences ->
        ChatHistory(
            messages = decodeMessages(preferences[MESSAGES] ?: "[]"),
            pendingQuestion = preferences[PENDING],
        )
    }

    suspend fun current(): ChatHistory = history.first()

    suspend fun append(messages: List<ChatMessage>, pendingQuestion: String?) {
        store.edit { preferences ->
            val existing = decodeMessages(preferences[MESSAGES] ?: "[]")
            preferences[MESSAGES] = encodeMessages((existing + messages).takeLast(MAX_MESSAGES))
            if (pendingQuestion == null) preferences.remove(PENDING) else preferences[PENDING] = pendingQuestion
        }
    }

    companion object {
        private val MESSAGES = stringPreferencesKey("messages")
        private val PENDING = stringPreferencesKey("pending_question")
        private const val MAX_MESSAGES = 100

        fun encodeMessages(messages: List<ChatMessage>): String = JSONArray().apply {
            messages.forEach { put(JSONObject().put("role", it.role.name).put("text", it.text)) }
        }.toString()

        fun decodeMessages(json: String): List<ChatMessage> {
            val array = JSONArray(json)
            return (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                ChatMessage(ChatRole.valueOf(item.getString("role")), item.getString("text"))
            }
        }
    }
}

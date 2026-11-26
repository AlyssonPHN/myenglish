package com.example.myenglish.data.state

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class TutorState(
    val updateOffset: Long = 0,
    val pendingQuestion: String? = null,
    val lastActivityAt: Long = 0,
    val recentQuestions: List<String> = emptyList(),
    val lastError: String? = null,
    val lastErrorAt: Long = 0,
)

class TutorStateRepository(private val dataStore: DataStore<Preferences>) {

    val state: Flow<TutorState> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map {
            TutorState(
                updateOffset = it[OFFSET] ?: 0,
                pendingQuestion = it[PENDING],
                lastActivityAt = it[LAST_ACTIVITY] ?: 0,
                recentQuestions = it[RECENT]?.split(SEPARATOR)?.filter(String::isNotBlank).orEmpty(),
                lastError = it[LAST_ERROR],
                lastErrorAt = it[LAST_ERROR_AT] ?: 0,
            )
        }

    suspend fun current(): TutorState = state.first()

    suspend fun setUpdateOffset(offset: Long) {
        dataStore.edit { it[OFFSET] = offset }
    }

    /** Called when the bot token changes: offsets are per-bot and the old conversation no longer applies. */
    suspend fun resetForNewBot() {
        dataStore.edit {
            it.remove(OFFSET)
            it.remove(PENDING)
        }
    }

    suspend fun onQuestionSent(question: String, now: Long) {
        dataStore.edit {
            val recent = it[RECENT]?.split(SEPARATOR)?.filter(String::isNotBlank).orEmpty()
            it[RECENT] = (recent + question).takeLast(MAX_RECENT).joinToString(SEPARATOR)
            it[PENDING] = question
            it[LAST_ACTIVITY] = now
        }
    }

    suspend fun onAnswerProcessed(now: Long) {
        dataStore.edit {
            it.remove(PENDING)
            it[LAST_ACTIVITY] = now
        }
    }

    suspend fun setError(message: String, now: Long) {
        dataStore.edit {
            it[LAST_ERROR] = message
            it[LAST_ERROR_AT] = now
        }
    }

    suspend fun clearError() {
        if (current().lastError == null) return
        dataStore.edit {
            it.remove(LAST_ERROR)
            it.remove(LAST_ERROR_AT)
        }
    }

    private companion object {
        const val SEPARATOR = "\u001F"
        const val MAX_RECENT = 30
        val OFFSET = longPreferencesKey("update_offset")
        val PENDING = stringPreferencesKey("pending_question")
        val LAST_ACTIVITY = longPreferencesKey("last_activity_at")
        val RECENT = stringPreferencesKey("recent_questions")
        val LAST_ERROR = stringPreferencesKey("last_error")
        val LAST_ERROR_AT = longPreferencesKey("last_error_at")
    }
}

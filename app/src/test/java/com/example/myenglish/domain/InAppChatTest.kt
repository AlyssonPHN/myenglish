package com.example.myenglish.domain

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.myenglish.data.chat.ChatRepository
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.data.settings.Settings
import com.example.myenglish.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InAppChatTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow<Preferences>(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(data.value)
            data.value = updated
            return updated
        }
    }

    @Test fun `question and answer persist independently without Telegram`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val store = MemoryStore()
        val repository = ChatRepository(store)
        val prompts = mutableListOf<String>()
        val chat = DefaultInAppChat(repository, settings) { _, prompt, json ->
            prompts += prompt
            if (json) """{"corrected":"I am fine.","feedback":"Muito bem.","score":9,"next_question":"What do you like?"}"""
            else "How are you?"
        }
        chat.askQuestion()
        assertEquals("How are you?", repository.current().pendingQuestion)
        chat.sendAnswer("I am fine")
        val restored = ChatRepository(store).current()
        assertEquals("What do you like?", restored.pendingQuestion)
        assertEquals(listOf(ChatRole.TUTOR, ChatRole.USER, ChatRole.TUTOR, ChatRole.TUTOR), restored.messages.map { it.role })
        assertEquals("I am fine", restored.messages[1].text)
        assertTrue(restored.messages[2].text.contains("Muito bem."))
        assertTrue(prompts[1].contains("How are you?"))
    }

    @Test fun `failed response does not persist answer or change pending question`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val repository = ChatRepository(MemoryStore())
        val chat = DefaultInAppChat(repository, settings) { _, _, json ->
            if (json) error("network failed") else "How are you?"
        }
        chat.askQuestion()
        try {
            chat.sendAnswer("Hi")
            throw AssertionError("Expected failure")
        } catch (e: IllegalStateException) {
            assertEquals("network failed", e.message)
        }
        assertEquals("How are you?", repository.current().pendingQuestion)
        assertEquals(1, repository.current().messages.size)
    }

    @Test fun `voice answer is evaluated and transcript is saved in chat`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val repository = ChatRepository(MemoryStore())
        var evaluatedPrompt = ""
        val chat = DefaultInAppChat(
            repository = repository,
            settings = settings,
            generateVoice = { _, prompt, transcribedPrompt, media ->
                evaluatedPrompt = prompt
                assertEquals("audio/ogg", media.mimeType)
                assertEquals(byteArrayOf(1, 2, 3).toList(), media.bytes.toList())
                assertTrue(transcribedPrompt("I goed to work").contains("I goed to work"))
                """{"transcript":"I goed to work","corrected":"I went to work","feedback":"Use went.","pronunciation":"Practice went.","score":6,"next_question":"What happened?"}"""
            },
            generate = { _, _, json ->
                if (json) error("Text generation should not be used for voice answers.") else "How are you?"
            },
        )

        chat.askQuestion()
        chat.sendVoiceAnswer(byteArrayOf(1, 2, 3), "audio/ogg")

        val history = repository.current()
        assertTrue(evaluatedPrompt.contains("Question asked"))
        assertEquals("🎙️ Mensagem de voz", history.messages[1].text)
        assertTrue(history.messages[2].text.contains("I goed to work"))
        assertEquals("❓ What happened?", history.messages.last().text)
        assertEquals("What happened?", history.pendingQuestion)
    }
}

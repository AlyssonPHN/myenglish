package com.example.myenglish.domain

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRepository
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.data.settings.AiProvider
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

    @Test fun `new question retries when the model repeats a recent question`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val repository = ChatRepository(MemoryStore())
        repository.append(
            listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion("How are you?"))),
            "How are you?",
        )
        val responses = ArrayDeque(listOf("How are you?", "What do you enjoy doing?"))
        val prompts = mutableListOf<String>()
        val chat = DefaultInAppChat(repository, settings) { _, prompt, _ ->
            prompts += prompt
            responses.removeFirst()
        }

        chat.askQuestion()

        assertEquals("What do you enjoy doing?", repository.current().pendingQuestion)
        assertEquals(2, prompts.size)
        assertTrue(prompts[1].contains("How are you?"))
    }

    @Test fun `new question uses a fresh fallback when the model keeps repeating`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val repository = ChatRepository(MemoryStore())
        repository.append(
            listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion("How are you?"))),
            "How are you?",
        )
        var generationCount = 0
        val chat = DefaultInAppChat(repository, settings) { _, _, _ ->
            generationCount++
            "How are you?"
        }

        chat.askQuestion()

        val question = repository.current().pendingQuestion
        assertEquals(3, generationCount)
        assertTrue(question != null && !TutorPrompts.isRepeatedQuestion(question, listOf("How are you?")))
    }

    @Test fun `local model falls back after one repeated question instead of running extra inferences`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(aiProvider = AiProvider.LITERT_LOCAL, localModelPath = "/models/model.litertlm"))
        val repository = ChatRepository(MemoryStore())
        repository.append(
            listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion("How are you?"))),
            "How are you?",
        )
        var generationCount = 0
        val chat = DefaultInAppChat(repository, settings) { _, _, _ ->
            generationCount++
            "How are you?"
        }

        chat.askQuestion()

        val question = repository.current().pendingQuestion
        assertEquals(1, generationCount)
        assertTrue(question != null && !TutorPrompts.isRepeatedQuestion(question, listOf("How are you?")))
    }

    @Test fun `repeated next question is regenerated before being shown`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val repository = ChatRepository(MemoryStore())
        repository.append(
            listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion("How are you?"))),
            "How are you?",
        )
        val regeneratingChat = DefaultInAppChat(repository, settings) { _, _, json ->
            if (json) """{"corrected":"I am fine.","feedback":"Muito bem.","score":9,"next_question":"How are you?"}"""
            else "What do you enjoy doing?"
        }
        regeneratingChat.sendAnswer("I am fine")

        val messages = repository.current().messages
        assertEquals("What do you enjoy doing?", repository.current().pendingQuestion)
        assertEquals("❓ What do you enjoy doing?", messages.last().text)
    }

    @Test fun `local answer uses fallback without a second model call for repeated next question`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(aiProvider = AiProvider.LITERT_LOCAL, localModelPath = "/models/model.litertlm"))
        val repository = ChatRepository(MemoryStore())
        repository.append(
            listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion("How are you?"))),
            "How are you?",
        )
        var generationCount = 0
        val chat = DefaultInAppChat(repository, settings) { _, _, _ ->
            generationCount++
            """{"corrected":"I am fine.","feedback":"Muito bem.","score":9,"next_question":"How are you?"}"""
        }

        chat.sendAnswer("I am fine")

        val messages = repository.current().messages
        assertEquals(1, generationCount)
        assertTrue(messages.last().text.startsWith("❓ "))
        assertTrue(!TutorPrompts.isRepeatedQuestion(
            messages.last().text.removePrefix("❓ "),
            listOf("How are you?"),
        ))
    }

    @Test fun `answer feedback does not treat the previous question as a correction`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(aiProvider = AiProvider.LITERT_LOCAL, localModelPath = "/models/model.litertlm"))
        val repository = ChatRepository(MemoryStore())
        repository.append(
            listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion("What did you do yesterday?"))),
            "What did you do yesterday?",
        )
        var generationCount = 0
        val chat = DefaultInAppChat(repository, settings) { _, prompt, json ->
            generationCount++
            when {
                json -> """{"corrected":"What did you do yesterday?","feedback":"Use the past tense.","score":8,"next_question":"What do you like to do?"}"""
                prompt.contains("<student_answer>") -> "I went to work yesterday."
                else -> "What do you like to do?"
            }
        }

        chat.sendAnswer("I go to work yesterday")

        val feedback = repository.current().messages[2].text
        assertTrue(feedback.contains("Versão corrigida:\nI went to work yesterday."))
        assertTrue(feedback.contains("Use the past tense."))
        assertTrue(feedback.contains("Nota: 8/10"))
        assertEquals(2, generationCount)
    }

    @Test fun `next question from non-json evaluation is stored in its own card message`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(geminiApiKey = "key"))
        val repository = ChatRepository(MemoryStore())
        val chat = DefaultInAppChat(repository, settings) { _, _, json ->
            if (json) "Good effort!\nNext question: What do you enjoy doing on weekends?"
            else "How are you?"
        }

        chat.askQuestion()
        chat.sendAnswer("I am fine")

        val messages = repository.current().messages
        assertEquals(4, messages.size)
        assertTrue(messages[2].text.contains("Good effort!"))
        assertTrue(!messages[2].text.contains("What do you enjoy doing on weekends?"))
        assertEquals("❓ What do you enjoy doing on weekends?", messages[3].text)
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

    @Test fun `local model configuration can power in-app chat without an API key`() = runTest {
        val settings = SettingsRepository(MemoryStore())
        settings.save(Settings(aiProvider = AiProvider.LITERT_LOCAL, localModelPath = "/models/model.litertlm"))
        var usedLocalSettings = false
        val chat = DefaultInAppChat(ChatRepository(MemoryStore()), settings) { config, _, _ ->
            usedLocalSettings = config.aiProvider == AiProvider.LITERT_LOCAL &&
                config.activeApiKey.isEmpty() && config.localModelPath.endsWith(".litertlm")
            "What do you like to read?"
        }

        chat.askQuestion()

        assertTrue(usedLocalSettings)
    }
}

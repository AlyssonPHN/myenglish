package com.example.myenglish.domain

import com.example.myenglish.data.chat.ChatHistory
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRepository
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.data.settings.Settings
import com.example.myenglish.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface InAppChat {
    val history: Flow<ChatHistory>
    suspend fun askQuestion()
    suspend fun sendAnswer(answer: String)
}

class DefaultInAppChat(
    private val repository: ChatRepository,
    private val settings: SettingsRepository,
    private val generate: suspend (Settings, String, Boolean) -> String,
) : InAppChat {
    private val mutex = Mutex()
    override val history: Flow<ChatHistory> = repository.history

    override suspend fun askQuestion() = mutex.withLock {
        val config = configuredSettings()
        val current = repository.current()
        val questions = current.messages
            .filter { it.role == ChatRole.TUTOR && it.text.startsWith("❓ ") }
            .map { it.text.removePrefix("❓ ") }
        val question = TutorPrompts.cleanQuestion(generate(config, TutorPrompts.questionPrompt(config.level, questions), false))
        check(question.isNotBlank()) { "A IA não retornou uma pergunta. Tente novamente." }
        repository.append(listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion(question))), question)
    }

    override suspend fun sendAnswer(answer: String) = mutex.withLock {
        val text = answer.trim()
        require(text.isNotEmpty()) { "Digite uma resposta." }
        val config = configuredSettings()
        val current = repository.current()
        val prompt = TutorPrompts.inAppEvaluationPrompt(config.level, current.pendingQuestion, text, current.messages)
        val evaluation = TutorPrompts.parseEvaluation(generate(config, prompt, true))
        val feedback = TutorPrompts.formatEvaluation(evaluation)
        check(feedback.isNotBlank()) { "A IA retornou uma avaliação vazia. Tente novamente." }
        val next = evaluation.nextQuestion?.let(TutorPrompts::cleanQuestion)?.takeIf(String::isNotBlank)
        val messages = mutableListOf(ChatMessage(ChatRole.USER, text), ChatMessage(ChatRole.TUTOR, feedback))
        if (next != null) messages += ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion(next))
        repository.append(messages, next)
    }

    private suspend fun configuredSettings(): Settings = settings.current().also {
        check(it.isAiConfigured) {
            "Configure e salve uma API key e modelo ou importe um modelo LiteRT-LM antes de conversar."
        }
    }
}

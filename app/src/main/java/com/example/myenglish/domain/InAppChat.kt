package com.example.myenglish.domain

import com.example.myenglish.data.gemini.InlineMedia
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
    suspend fun sendVoiceAnswer(bytes: ByteArray, mimeType: String)
}

class DefaultInAppChat(
    private val repository: ChatRepository,
    private val settings: SettingsRepository,
    private val generateVoice: suspend (Settings, String, (String) -> String, InlineMedia) -> String =
        { _, _, _, _ -> error("O envio de áudio não está configurado.") },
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

    override suspend fun sendVoiceAnswer(bytes: ByteArray, mimeType: String) = mutex.withLock {
        require(bytes.isNotEmpty()) { "Grave um áudio antes de enviar." }
        require(bytes.size.toLong() <= MAX_VOICE_BYTES) { "O áudio é muito grande. Grave uma mensagem mais curta." }
        val config = configuredSettings()
        val current = repository.current()
        val recentQuestions = current.messages
            .filter { it.role == ChatRole.TUTOR && it.text.startsWith("❓ ") }
            .map { it.text.removePrefix("❓ ") }
        val prompt = TutorPrompts.voiceEvaluationPrompt(config.level, current.pendingQuestion, recentQuestions)
        val raw = generateVoice(
            config,
            prompt,
            { transcript ->
                TutorPrompts.transcribedVoiceEvaluationPrompt(
                    config.level,
                    current.pendingQuestion,
                    transcript,
                    recentQuestions,
                )
            },
            InlineMedia(mimeType, bytes),
        )
        val evaluation = TutorPrompts.parseEvaluation(raw)
        val feedback = TutorPrompts.formatEvaluation(evaluation)
        check(feedback.isNotBlank()) { "A IA retornou uma avaliação vazia. Tente novamente." }
        val next = evaluation.nextQuestion?.let(TutorPrompts::cleanQuestion)?.takeIf(String::isNotBlank)
        val messages = mutableListOf(
            ChatMessage(ChatRole.USER, VOICE_MESSAGE),
            ChatMessage(ChatRole.TUTOR, feedback),
        )
        if (next != null) messages += ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion(next))
        repository.append(messages, next)
    }

    private suspend fun configuredSettings(): Settings = settings.current().also {
        check(it.isAiConfigured) { "Configure e salve a API key e o modelo de IA antes de conversar." }
    }

    private companion object {
        const val VOICE_MESSAGE = "🎙️ Mensagem de voz"
        const val MAX_VOICE_BYTES = 19L * 1024 * 1024
    }
}

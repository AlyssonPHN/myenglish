package com.example.myenglish.domain

import com.example.myenglish.data.chat.ChatHistory
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRepository
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.data.settings.AiProvider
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
        val question = generateUniqueQuestion(config, questions)
        check(question != null) {
            "Não consegui gerar uma pergunta nova. Tente novamente."
        }
        repository.append(listOf(ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion(question))), question)
    }

    override suspend fun sendAnswer(answer: String) = mutex.withLock {
        val text = answer.trim()
        require(text.isNotEmpty()) { "Digite uma resposta." }
        val config = configuredSettings()
        val current = repository.current()
        val prompt = TutorPrompts.inAppEvaluationPrompt(config.level, current.pendingQuestion, text, current.messages)
        var evaluation = TutorPrompts.parseEvaluation(generate(config, prompt, true))
        if (TutorPrompts.isQuestionEcho(evaluation.corrected, text, current.pendingQuestion)) {
            val retry = TutorPrompts.cleanCorrection(
                generate(config, TutorPrompts.correctionRetryPrompt(text, current.pendingQuestion), false)
            )
            evaluation = if (
                retry.isNotBlank() &&
                !TutorPrompts.isQuestionEcho(retry, text, current.pendingQuestion)
            ) {
                evaluation.copy(corrected = retry)
            } else {
                evaluation.copy(
                    corrected = text,
                    feedback = TutorPrompts.correctionFailureFeedback(),
                    score = null,
                    pronunciation = "",
                )
            }
        }
        var feedback = TutorPrompts.formatEvaluation(evaluation)
        check(feedback.isNotBlank()) { "A IA retornou uma avaliação vazia. Tente novamente." }
        val previousQuestions = current.messages
            .filter { it.role == ChatRole.TUTOR && it.text.startsWith("❓ ") }
            .map { it.text.removePrefix("❓ ") }
        val suggestedNext = evaluation.nextQuestion?.let(TutorPrompts::cleanQuestion)?.takeIf(String::isNotBlank)
        val next = suggestedNext?.let { generateUniqueQuestion(config, previousQuestions, it) }
        if (suggestedNext != null && next == null) {
            feedback += "\n\nNão consegui gerar uma pergunta diferente agora. Toque em Nova pergunta para continuar."
        }
        val messages = mutableListOf(ChatMessage(ChatRole.USER, text), ChatMessage(ChatRole.TUTOR, feedback))
        if (next != null) messages += ChatMessage(ChatRole.TUTOR, TutorPrompts.formatQuestion(next))
        repository.append(messages, next)
    }

    private suspend fun generateUniqueQuestion(
        config: Settings,
        previousQuestions: List<String>,
        initialQuestion: String? = null,
    ): String? {
        val excludedQuestions = previousQuestions.toMutableList()
        var candidate = initialQuestion
        val attempts = if (config.aiProvider == AiProvider.LITERT_LOCAL) 1 else MAX_QUESTION_ATTEMPTS
        repeat(attempts) {
            val question = candidate?.also { candidate = null }
                ?: TutorPrompts.cleanQuestion(
                    generate(config, TutorPrompts.questionPrompt(config.level, excludedQuestions), false)
                )
            if (question.isNotBlank() && !TutorPrompts.isRepeatedQuestion(question, excludedQuestions)) {
                return question
            }
            if (question.isNotBlank()) excludedQuestions += question
            if (config.aiProvider == AiProvider.LITERT_LOCAL) {
                return FALLBACK_QUESTIONS.firstOrNull {
                    !TutorPrompts.isRepeatedQuestion(it, excludedQuestions)
                }
            }
        }
        return FALLBACK_QUESTIONS.firstOrNull { !TutorPrompts.isRepeatedQuestion(it, excludedQuestions) }
    }

    private suspend fun configuredSettings(): Settings = settings.current().also {
        check(it.isAiConfigured) {
            "Configure e salve uma API key e modelo ou importe um modelo LiteRT-LM antes de conversar."
        }
    }

    private companion object {
        const val MAX_QUESTION_ATTEMPTS = 3
        val FALLBACK_QUESTIONS = listOf(
            "What do you usually do on weekends?",
            "What is your favorite meal, and how do you make it?",
            "Tell me about a place you would like to visit.",
            "What is something new you learned recently?",
            "Describe a movie or book you really enjoyed.",
            "What do you like doing with your friends?",
            "What is one thing you would like to get better at?",
            "Describe your ideal day off.",
            "What kind of music do you enjoy, and when do you listen to it?",
            "What is a happy memory from your childhood?",
            "If you could learn any new skill, what would you choose?",
            "What is something you are looking forward to?",
            "Describe a person who has taught you something important.",
            "What would you change about your daily routine?",
            "What is the best trip you have ever taken?",
            "How do you like to relax after a busy day?",
            "What is a tradition you enjoy with your family?",
            "If you could live in another city, where would you choose?",
            "What is something you would like to try for the first time?",
            "What do you think makes a good friend?",
        )
    }
}

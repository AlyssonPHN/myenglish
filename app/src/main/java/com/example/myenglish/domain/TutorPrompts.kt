package com.example.myenglish.domain

import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.data.settings.EnglishLevel
import org.json.JSONObject

data class Evaluation(
    val corrected: String,
    val feedback: String,
    val score: Int?,
    val nextQuestion: String?,
    /** What the student said (voice answers only). */
    val transcript: String = "",
    /** Pronunciation/fluency feedback in Portuguese (voice answers only). */
    val pronunciation: String = "",
)

object TutorPrompts {

    fun questionPrompt(level: EnglishLevel, recentQuestions: List<String>): String = """
        You are a friendly English tutor chatting with a Brazilian Portuguese speaker whose English level is ${level.name} (CEFR).
        Write ONE short open-ended question in English that makes the student practice writing a few sentences.
        Vary topics (daily life, work, travel, food, opinions, hypotheticals, past experiences, future plans) and use grammar and vocabulary appropriate for the level.
        ${recentBlock(recentQuestions)}
        Reply with only the question text, with no preamble, quotes or translation.
    """.trimIndent()

    fun inAppEvaluationPrompt(
        level: EnglishLevel,
        question: String?,
        answer: String,
        history: List<ChatMessage>,
    ): String {
        val recentQuestions = history
            .asSequence()
            .filter { it.role == ChatRole.TUTOR && it.text.startsWith("❓ ") }
            .map { it.text.removePrefix("❓ ") }
            .toList()
            .takeLast(3)
        return evaluationPrompt(level, question, answer, recentQuestions)
    }

    fun evaluationPrompt(level: EnglishLevel, question: String?, answer: String, recentQuestions: List<String>): String = """
        You are a friendly English tutor for a Brazilian Portuguese speaker whose English level is ${level.name} (CEFR).
        ${if (question != null) "Question asked: \"$question\"" else "No question was asked; the student sent free writing."}
        Student's message: "$answer"

        Evaluate the student's English and return a JSON object with exactly these keys:
        - "corrected": the student's message rewritten in natural, correct English keeping their meaning (repeat it if already correct).
        - "feedback": at most two short sentences in Brazilian Portuguese explaining the main mistake and one practical tip. If there are no mistakes, praise briefly.
        - "score": an integer from 0 to 10 for the quality of the English.
        - "next_question": one new open-ended question in English suitable for the level, continuing the conversation naturally.
        ${recentBlock(recentQuestions)}
    """.trimIndent()

    fun voiceEvaluationPrompt(level: EnglishLevel, question: String?, recentQuestions: List<String>): String = """
        You are a friendly English tutor for a Brazilian Portuguese speaker whose English level is ${level.name} (CEFR).
        ${if (question != null) "Question asked: \"$question\"" else "No question was asked; the student sent a free voice message."}
        The attached audio is the student's spoken answer.

        Listen carefully and return a JSON object with exactly these keys:
        - "transcript": a verbatim transcription of what the student actually said, keeping their mistakes (do not fix anything here). Use an empty string if the audio is silent or unintelligible.
        - "corrected": what they said rewritten in natural, correct English keeping their meaning (repeat it if already correct).
        - "feedback": a short explanation in Brazilian Portuguese of each grammar/vocabulary mistake and one practical tip. If the audio is unintelligible or not in English, explain that in Portuguese and ask the student to try again.
        - "pronunciation": short, specific feedback in Brazilian Portuguese about pronunciation and fluency: list the words that sounded wrong or unclear and how to pronounce them (simple hints a Brazilian understands, e.g. "think": put the tongue between the teeth for "th"; "live" /ɪ/ is short, unlike "leave"), plus comments on rhythm, hesitation or intonation. If pronunciation was good, say so briefly. Be honest that this is an approximate assessment.
        - "score": an integer from 0 to 10 for the overall quality of the spoken English (grammar, vocabulary and pronunciation).
        - "next_question": one new open-ended question in English suitable for the level, continuing the conversation naturally.
        ${recentBlock(recentQuestions)}
    """.trimIndent()

    fun transcribedVoiceEvaluationPrompt(
        level: EnglishLevel,
        question: String?,
        transcript: String,
        recentQuestions: List<String>,
    ): String = """
        You are a friendly English tutor for a Brazilian Portuguese speaker whose English level is ${level.name} (CEFR).
        ${if (question != null) "Question asked: \"$question\"" else "The student sent a free voice message."}
        The following is an automatic speech-to-text transcript of the student's answer. It may contain recognition errors:
        <transcript>
        $transcript
        </transcript>

        Return a JSON object with exactly these keys:
        - "transcript": copy the provided transcript exactly.
        - "corrected": rewrite it in natural, correct English while preserving the student's meaning.
        - "feedback": briefly explain grammar/vocabulary mistakes in Brazilian Portuguese. Mention that the transcript can contain recognition errors if relevant.
        - "pronunciation": say in Brazilian Portuguese that pronunciation cannot be assessed from a text transcript.
        - "score": integer from 0 to 10 for grammar and vocabulary only; do not score pronunciation.
        - "next_question": one new open-ended question in English suitable for this level.
        ${recentBlock(recentQuestions)}
    """.trimIndent()

    fun parseEvaluation(raw: String): Evaluation {
        val cleaned = raw.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = runCatching { JSONObject(cleaned.substring(cleaned.indexOf('{'), cleaned.lastIndexOf('}') + 1)) }
            .getOrNull()
            ?: return Evaluation(corrected = "", feedback = raw.trim(), score = null, nextQuestion = null)
        return Evaluation(
            corrected = json.optString("corrected").trim(),
            feedback = json.optString("feedback").trim(),
            score = if (json.has("score")) json.optInt("score").coerceIn(0, 10) else null,
            nextQuestion = json.optString("next_question").trim().ifBlank { null },
            transcript = json.optString("transcript").trim(),
            pronunciation = json.optString("pronunciation").trim(),
        )
    }

    fun formatEvaluation(evaluation: Evaluation): String = buildString {
        if (evaluation.transcript.isNotBlank()) append("🎙️ Você disse:\n${evaluation.transcript}\n\n")
        evaluation.score?.let { append("📊 Nota: $it/10\n\n") }
        if (evaluation.corrected.isNotBlank()) append("✍️ Versão corrigida:\n${evaluation.corrected}\n\n")
        if (evaluation.feedback.isNotBlank()) append("💡 ${evaluation.feedback}\n\n")
        if (evaluation.pronunciation.isNotBlank()) append("🗣️ Pronúncia:\n${evaluation.pronunciation}")
    }.trim()

    fun formatQuestion(question: String) = "❓ $question"

    fun cleanQuestion(raw: String) = raw.trim().trim('"', '“', '”').trim()

    private fun recentBlock(recent: List<String>): String =
        if (recent.isEmpty()) ""
        else "Do not repeat or closely paraphrase these recent questions:\n" +
            recent.takeLast(15).joinToString("\n") { "- $it" }
}

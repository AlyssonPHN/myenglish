package com.example.myenglish.domain

import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.data.settings.EnglishLevel
import com.example.myenglish.data.telegram.TelegramAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorPromptsTest {

    @Test fun `parses evaluation json, even inside code fences`() {
        val raw = """```json
            {"corrected":"I went to the beach.","feedback":"Use 'went'.","score":7,"next_question":"Do you like swimming?"}
            ```"""
        val evaluation = TutorPrompts.parseEvaluation(raw)
        assertEquals("I went to the beach.", evaluation.corrected)
        assertEquals(7, evaluation.score)
        assertEquals("Do you like swimming?", evaluation.nextQuestion)
    }

    @Test fun `falls back to raw text when not json`() {
        val evaluation = TutorPrompts.parseEvaluation("Great answer!")
        assertEquals("Great answer!", evaluation.feedback)
        assertNull(evaluation.nextQuestion)
    }

    @Test fun `recognizes repeated questions despite case and punctuation differences`() {
        assertTrue(
            TutorPrompts.isRepeatedQuestion(
                "How are you?",
                listOf("How are you!"),
            )
        )
    }

    @Test fun `detects when the previous question was echoed as the corrected answer`() {
        val answer = "I go to work yesterday"
        val question = "What did you do yesterday?"
        assertTrue(TutorPrompts.isQuestionEcho(question, answer, question))
        assertTrue(!TutorPrompts.isQuestionEcho("I went to work yesterday.", answer, question))
        assertTrue(!TutorPrompts.isQuestionEcho(question, question, question))
        val retryPrompt = TutorPrompts.correctionRetryPrompt(answer, question)
        assertTrue(retryPrompt.contains("<student_answer>"))
        assertTrue(retryPrompt.contains(answer))
        assertTrue(retryPrompt.contains("</student_answer>"))
        assertTrue(retryPrompt.contains("must not be used as the answer"))
    }

    @Test fun `clamps score and formats message`() {
        val text = TutorPrompts.formatEvaluation(TutorPrompts.parseEvaluation("""{"corrected":"Hi","feedback":"Ok","score":15}"""))
        assertTrue(text.startsWith("📊 Nota: 10/10"))
        assertTrue(text.contains("Hi"))
    }

    @Test fun `parses and formats voice evaluation with transcript and pronunciation`() {
        val evaluation = TutorPrompts.parseEvaluation(
            """{"transcript":"I go to beach yesterday","corrected":"I went to the beach yesterday.","feedback":"Use o passado.","pronunciation":"Bom ritmo; cuidado com 'yesterday'.","score":6,"next_question":"What did you do there?"}"""
        )
        assertEquals("I go to beach yesterday", evaluation.transcript)
        assertEquals("Bom ritmo; cuidado com 'yesterday'.", evaluation.pronunciation)
        val text = TutorPrompts.formatEvaluation(evaluation)
        assertTrue(text.startsWith("🎙️ Você disse:\nI go to beach yesterday"))
        assertTrue(text.endsWith("🗣️ Pronúncia:\nBom ritmo; cuidado com 'yesterday'."))
    }

    @Test fun `text evaluation has no voice sections`() {
        val text = TutorPrompts.formatEvaluation(TutorPrompts.parseEvaluation("""{"corrected":"Hi","feedback":"Ok","score":8}"""))
        assertTrue(!text.contains("🎙️") && !text.contains("🗣️"))
    }

    @Test fun `unwraps bracketed array fields from evaluation`() {
        val evaluation = TutorPrompts.parseEvaluation(
            """{"corrected":["I went home."],"feedback":["[Use the past tense.]"],"score":8}"""
        )

        assertEquals("I went home.", evaluation.corrected)
        assertEquals("Use the past tense.", evaluation.feedback)
    }

    @Test fun `always shows corrected answer heading when model omits correction`() {
        val text = TutorPrompts.formatEvaluation(
            TutorPrompts.parseEvaluation("""{"feedback":"Good effort.","score":7}""")
        )

        assertTrue(text.contains("✍️ Versão corrigida:\nA IA não forneceu uma versão corrigida."))
    }

    @Test fun `removes square brackets from plain text fallback`() {
        val evaluation = TutorPrompts.parseEvaluation("[Great effort!]")

        assertEquals("Great effort!", evaluation.feedback)
    }

    @Test fun `extracts labeled next question from a non-json response`() {
        val evaluation = TutorPrompts.parseEvaluation(
            "Great effort!\nNext question: What do you enjoy doing on weekends?"
        )

        assertEquals("Great effort!", evaluation.feedback)
        assertEquals("What do you enjoy doing on weekends?", evaluation.nextQuestion)
    }

    @Test fun `voice prompt asks for transcript and pronunciation`() {
        val prompt = TutorPrompts.voiceEvaluationPrompt(EnglishLevel.B1, "What did you do?", emptyList())
        assertTrue(prompt.contains("\"transcript\""))
        assertTrue(prompt.contains("\"pronunciation\""))
        assertTrue(prompt.contains("What did you do?"))
    }

    @Test fun `in-app evaluation keeps only three recent questions as context`() {
        val history = listOf(
            ChatMessage(ChatRole.TUTOR, "❓ First old question?"),
            ChatMessage(ChatRole.TUTOR, "Old feedback that should not be repeated."),
            ChatMessage(ChatRole.TUTOR, "❓ Second question?"),
            ChatMessage(ChatRole.TUTOR, "❓ Third question?"),
            ChatMessage(ChatRole.TUTOR, "❓ Fourth question?"),
        )

        val prompt = TutorPrompts.inAppEvaluationPrompt(
            EnglishLevel.B1,
            "Current question?",
            "Current answer.",
            history,
        )

        assertTrue(prompt.contains("Second question?"))
        assertTrue(prompt.contains("Third question?"))
        assertTrue(prompt.contains("Fourth question?"))
        assertTrue(!prompt.contains("First old question?"))
        assertTrue(!prompt.contains("Old feedback"))
        assertTrue(prompt.contains("Current answer."))
    }

    @Test fun `audio limits`() {
        fun audio(seconds: Int, size: Long?) = TelegramAudio("f", seconds, "audio/ogg", size)
        assertNull(TutorEngine.audioLimitMessage(audio(120, 500_000)))
        assertNull(TutorEngine.audioLimitMessage(audio(30, null)))
        assertTrue(TutorEngine.audioLimitMessage(audio(121, 500_000))!!.contains("121s"))
        assertTrue(TutorEngine.audioLimitMessage(audio(60, 25L * 1024 * 1024)) != null)
    }
}

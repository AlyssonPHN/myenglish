package com.example.myenglish.data

import com.example.myenglish.data.gemini.GeminiException
import com.example.myenglish.data.gemini.GeminiParser
import com.example.myenglish.data.grok.GrokParser
import com.example.myenglish.data.groqcloud.GroqCloudException
import com.example.myenglish.data.groqcloud.GroqCloudParser
import com.example.myenglish.data.telegram.TelegramException
import com.example.myenglish.data.telegram.TelegramParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {

    @Test fun `parses telegram updates`() {
        val result = TelegramParser.unwrap(
            200,
            """{"ok":true,"result":[{"update_id":10,"message":{"chat":{"id":42},"text":"Hello"}},{"update_id":11,"message":{"chat":{"id":42},"sticker":{}}}]}""",
        )
        val updates = TelegramParser.parseUpdates(result)
        assertEquals(2, updates.size)
        assertEquals(42L, updates[0].chatId)
        assertEquals("Hello", updates[0].text)
        assertNull(updates[1].text)
        assertNull(updates[1].audio)
    }

    @Test fun `parses voice and audio messages`() {
        val result = TelegramParser.unwrap(
            200,
            """{"ok":true,"result":[
                {"update_id":1,"message":{"chat":{"id":7},"voice":{"file_id":"v1","duration":12,"mime_type":"audio/ogg","file_size":3000}}},
                {"update_id":2,"message":{"chat":{"id":7},"audio":{"file_id":"a1","duration":40}}}
            ]}""",
        )
        val updates = TelegramParser.parseUpdates(result)
        val voice = updates[0].audio!!
        assertEquals("v1", voice.fileId)
        assertEquals(12, voice.durationSeconds)
        assertEquals("audio/ogg", voice.mimeType)
        assertEquals(3000L, voice.fileSize)
        assertNull(updates[0].text)
        val audio = updates[1].audio!!
        assertEquals("audio/mpeg", audio.mimeType)
        assertNull(audio.fileSize)
    }

    @Test fun `telegram conflict error has helpful message`() {
        val e = assertThrows(TelegramException::class.java) {
            TelegramParser.unwrap(409, """{"ok":false,"error_code":409,"description":"Conflict"}""")
        }
        assertEquals(409, e.code)
        assertTrue(e.message!!.contains("bot exclusivo"))
    }

    @Test fun `chunks long telegram messages`() {
        val parts = TelegramParser.chunk("a".repeat(9000))
        assertEquals(3, parts.size)
        assertEquals(9000, parts.sumOf { it.length })
    }

    @Test fun `parses gemini text skipping thoughts`() {
        val text = GeminiParser.parse(
            200,
            """{"candidates":[{"content":{"parts":[{"text":"thinking","thought":true},{"text":"What is your hobby?"}]}}]}""",
        )
        assertEquals("What is your hobby?", text)
    }

    @Test fun `gemini quota error`() {
        val e = assertThrows(GeminiException::class.java) {
            GeminiParser.parse(429, """{"error":{"code":429,"message":"Quota exceeded"}}""")
        }
        assertTrue(e.message!!.contains("Cota"))
    }

    @Test fun `lists only models supporting generate content`() {
        val page = GeminiParser.parseModels(
            200,
            """{"models":[
                {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent","countTokens"]},
                {"name":"models/embedding-001","displayName":"Embedding","supportedGenerationMethods":["embedContent"]},
                {"name":"models/gemini-2.5-pro","supportedGenerationMethods":["generateContent"]}
            ],"nextPageToken":"next"}""",
        )
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), page.models.map { it.name })
        assertEquals("Gemini 2.5 Flash", page.models[0].displayName)
        assertEquals("gemini-2.5-pro", page.models[1].displayName)
        assertEquals("next", page.nextPageToken)
    }

    @Test fun `gemini model list reports overload errors`() {
        val error = assertThrows(GeminiException::class.java) {
            GeminiParser.parseModels(503, """{"error":{"code":503,"message":"High demand"}}""")
        }
        assertTrue(error.message!!.contains("temporariamente indisponível"))
    }

    @Test fun `parses grok models completions and transcription`() {
        val models = GrokParser.parseModels(
            200,
            """{"data":[{"id":"grok-4.7"},{"id":"grok-4.1-fast"},{"id":"grok-4.7"}]}""",
        )
        assertEquals(listOf("grok-4.1-fast", "grok-4.7"), models.map { it.id })
        assertEquals(
            """{"corrected":"Hello"}""",
            GrokParser.parseCompletion(
                200,
                """{"choices":[{"message":{"content":"{\"corrected\":\"Hello\"}"}}]}""",
            ),
        )
        assertEquals("I like reading.", GrokParser.parseTranscription(200, """{"text":"I like reading."}"""))
    }

    @Test fun `grok reports unavailable credits and service errors`() {
        val unauthorized = assertThrows(GeminiException::class.java) {
            GrokParser.parseModels(401, """{"error":{"message":"Invalid API key"}}""")
        }
        assertTrue(unauthorized.message!!.contains("créditos/permissão"))
        val unavailable = assertThrows(GeminiException::class.java) {
            GrokParser.parseCompletion(503, """{"error":{"message":"Unavailable"}}""")
        }
        assertTrue(unavailable.message!!.contains("temporariamente indisponível"))
    }

    @Test fun `parses groq cloud models chat and speech transcript`() {
        val models = GroqCloudParser.parseModels(
            200,
            """{"data":[{"id":"llama-3.3-70b-versatile"},{"id":"whisper-large-v3-turbo"},{"id":"llama-3.3-70b-versatile"}]}""",
        )
        assertEquals(listOf("llama-3.3-70b-versatile"), models.map { it.id })
        assertEquals(
            """{"corrected":"I like music."}""",
            GroqCloudParser.parseCompletion(
                200,
                """{"choices":[{"message":{"content":"{\"corrected\":\"I like music.\"}"}}]}""",
            ),
        )
        assertEquals("I like music.", GroqCloudParser.parseTranscription(200, """{"text":"I like music."}"""))
    }

    @Test fun `groq cloud reports rate and credit errors`() {
        val error = assertThrows(GroqCloudException::class.java) {
            GroqCloudParser.parseCompletion(429, """{"error":{"message":"Rate limit reached"}}""")
        }
        assertTrue(error.message!!.contains("Limite gratuito ou cota"))
    }
}

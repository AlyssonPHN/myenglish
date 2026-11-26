package com.example.myenglish.ui.chat

import com.example.myenglish.data.chat.ChatHistory
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRepository
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.domain.InAppChat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    private class FakeChat : InAppChat {
        override val history = MutableStateFlow(ChatHistory())
        var fail = false
        var nextQuestion: String? = null
        var receivedAudio: ByteArray? = null
        override suspend fun askQuestion() {
            history.value = ChatHistory(listOf(ChatMessage(ChatRole.TUTOR, "How are you?")), "How are you?")
        }
        override suspend fun sendAnswer(answer: String) {
            check(!fail) { "Sem conexão" }
            val reply = mutableListOf(ChatMessage(ChatRole.USER, answer))
            nextQuestion?.let {
                reply += ChatMessage(ChatRole.TUTOR, "Feedback")
                reply += ChatMessage(ChatRole.TUTOR, "❓ $it")
            }
            history.value = history.value.copy(messages = history.value.messages + reply)
        }
        override suspend fun sendVoiceAnswer(bytes: ByteArray, mimeType: String) {
            check(!fail) { "Sem conexão" }
            assertEquals("audio/ogg", mimeType)
            receivedAudio = bytes
            history.value = history.value.copy(
                messages = history.value.messages + listOf(
                    ChatMessage(ChatRole.USER, "🎙️ Mensagem de voz"),
                    ChatMessage(ChatRole.TUTOR, "Feedback de voz"),
                ),
            )
        }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `conversation loads questions and sends answers`() = runTest {
        val vm = ChatViewModel(FakeChat())
        vm.onIntent(ChatIntent.NewQuestion)
        assertEquals("How are you?", vm.state.value.messages.single().text)
        vm.onIntent(ChatIntent.EditDraft("I'm fine"))
        vm.onIntent(ChatIntent.Send)
        assertEquals("I'm fine", vm.state.value.messages.last().text)
        assertEquals("", vm.state.value.draft)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `failure keeps draft for retry`() = runTest {
        val vm = ChatViewModel(FakeChat().apply { fail = true })
        vm.onIntent(ChatIntent.EditDraft("hello"))
        vm.onIntent(ChatIntent.Send)
        assertEquals("hello", vm.state.value.draft)
        assertTrue(vm.state.value.error!!.contains("Sem conexão"))
        assertTrue(vm.state.value.messages.isEmpty())
    }

    @Test fun `audio intent sends recording and updates conversation`() = runTest {
        val chat = FakeChat()
        val vm = ChatViewModel(chat)
        val bytes = byteArrayOf(1, 2, 3)

        vm.onIntent(ChatIntent.SendAudio(bytes, "audio/ogg"))

        assertEquals(bytes.toList(), chat.receivedAudio!!.toList())
        assertEquals(listOf("🎙️ Mensagem de voz", "Feedback de voz"), vm.state.value.messages.map { it.text })
        assertFalse(vm.state.value.busy)
    }

    @Test fun `history serialization preserves text and roles`() {
        val messages = listOf(ChatMessage(ChatRole.USER, "Olá\n\"hello\""), ChatMessage(ChatRole.TUTOR, "Resposta"))
        assertEquals(messages, ChatRepository.decodeMessages(ChatRepository.encodeMessages(messages)))
    }

    @Test fun `feedback is shown immediately and next question appears after three seconds`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val chat = FakeChat().apply { nextQuestion = "What next?" }
        val vm = ChatViewModel(chat)
        runCurrent()
        vm.onIntent(ChatIntent.EditDraft("Hello"))
        vm.onIntent(ChatIntent.Send)
        runCurrent()

        assertEquals(listOf("Hello", "Feedback"), vm.state.value.messages.map { it.text })
        assertEquals("❓ What next?", chat.history.value.messages.last().text)
        assertTrue(vm.state.value.generatingNextQuestion)
        assertTrue(vm.state.value.busy)
        vm.onIntent(ChatIntent.NewQuestion)
        advanceTimeBy(2_999)
        runCurrent()
        assertEquals("Feedback", vm.state.value.messages.last().text)
        assertTrue(vm.state.value.generatingNextQuestion)
        advanceTimeBy(1)
        runCurrent()
        assertEquals("❓ What next?", vm.state.value.messages.last().text)
        assertFalse(vm.state.value.generatingNextQuestion)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `restored history is displayed without waiting`() = runTest {
        val chat = FakeChat().apply {
            history.value = ChatHistory(listOf(ChatMessage(ChatRole.TUTOR, "❓ Existing question")))
        }
        val vm = ChatViewModel(chat)
        assertEquals("❓ Existing question", vm.state.value.messages.single().text)
        assertFalse(vm.state.value.generatingNextQuestion)
    }
}

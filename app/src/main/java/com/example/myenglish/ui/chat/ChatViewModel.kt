package com.example.myenglish.ui.chat

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.domain.InAppChat
import com.example.myenglish.ui.mvi.MviViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val busy: Boolean = false,
    val generatingNextQuestion: Boolean = false,
    val error: String? = null,
)

sealed interface ChatIntent {
    data class EditDraft(val text: String) : ChatIntent
    data class SendAudio(val bytes: ByteArray, val mimeType: String) : ChatIntent
    data object Send : ChatIntent
    data object NewQuestion : ChatIntent
}

class ChatViewModel(private val chat: InAppChat) : MviViewModel<ChatState, ChatIntent, Unit>(ChatState()) {
    private var presentingAnswer = false

    init {
        viewModelScope.launch {
            try {
                chat.history.collect { history ->
                    if (!presentingAnswer) setState { copy(messages = history.messages) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setState { copy(error = "Não foi possível carregar o histórico: ${e.message ?: "erro desconhecido"}") }
            }
        }
    }

    override fun onIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.EditDraft -> setState { copy(draft = intent.text, error = null) }
            ChatIntent.Send -> {
                val answer = currentState.draft.trim()
                if (answer.isNotEmpty()) sendAnswer(answer) { chat.sendAnswer(answer) }
            }
            is ChatIntent.SendAudio -> sendAnswer(VOICE_MESSAGE) {
                chat.sendVoiceAnswer(intent.bytes, intent.mimeType)
            }
            ChatIntent.NewQuestion -> execute { chat.askQuestion() }
        }
    }

    private fun sendAnswer(answer: String, submit: suspend () -> Unit) = execute {
        presentingAnswer = true
        try {
            submit()
            val messages = chat.history.first().messages
            val last = messages.lastOrNull()
            val hasNextQuestion = messages.size >= 3 &&
                messages[messages.lastIndex - 2].role == ChatRole.USER &&
                messages[messages.lastIndex - 2].text == answer &&
                messages[messages.lastIndex - 1].role == ChatRole.TUTOR &&
                last?.role == ChatRole.TUTOR &&
                last.text.startsWith("❓ ")
            setState {
                copy(
                    messages = if (hasNextQuestion) messages.dropLast(1) else messages,
                    draft = if (draft.trim() == answer) "" else draft,
                    generatingNextQuestion = hasNextQuestion,
                )
            }
            if (hasNextQuestion) {
                delay(NEXT_QUESTION_DELAY_MILLIS)
                setState { copy(messages = messages, generatingNextQuestion = false) }
            }
        } finally {
            presentingAnswer = false
            setState { copy(generatingNextQuestion = false) }
        }
    }

    private fun execute(action: suspend () -> Unit) {
        if (currentState.busy) return
        setState { copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setState { copy(error = e.message ?: "Não foi possível processar a mensagem.") }
            } finally {
                setState { copy(busy = false) }
            }
        }
    }

    companion object {
        private const val NEXT_QUESTION_DELAY_MILLIS = 3_000L
        private const val VOICE_MESSAGE = "🎙️ Mensagem de voz"

        fun factory(chat: InAppChat): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChatViewModel(chat) }
        }
    }
}

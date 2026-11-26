package com.example.myenglish.ui.chat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRole
import com.example.myenglish.ui.theme.MyEnglishTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChatScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun menuOpensSettingsAndGuide() {
        var destination = ""
        compose.setContent {
            MyEnglishTheme {
                ChatScreen(ChatState(), {}, { destination = "settings" }, { destination = "guide" })
            }
        }

        compose.onNodeWithContentDescription("Opções").performClick()
        compose.onNodeWithText("Configurações").performClick()
        assertEquals("settings", destination)
        compose.onNodeWithContentDescription("Opções").performClick()
        compose.onNodeWithText("Ajuda").performClick()
        assertEquals("guide", destination)
    }

    @Test
    fun chatDisplaysMessagesAndDispatchesActions() {
        var intent: ChatIntent? = null
        compose.setContent {
            MyEnglishTheme {
                ChatScreen(
                    state = ChatState(messages = listOf(ChatMessage(ChatRole.TUTOR, "Hello!")), draft = "Hi"),
                    onIntent = { intent = it },
                    onOpenSettings = {},
                    onOpenGuide = {},
                )
            }
        }

        compose.onNodeWithText("Hello!").assertIsDisplayed()
        compose.onNodeWithContentDescription("Gravar áudio").assertIsDisplayed()
        compose.onNodeWithText("Enviar").performClick()
        assertEquals(ChatIntent.Send, intent)
        compose.onNodeWithText("Nova pergunta").performClick()
        assertEquals(ChatIntent.NewQuestion, intent)
    }

    @Test
    fun busyChatDisablesActions() {
        compose.setContent {
            MyEnglishTheme {
                ChatScreen(ChatState(draft = "Hi", busy = true), {}, {}, {})
            }
        }

        compose.onNodeWithText("O tutor está pensando…").assertIsDisplayed()
        compose.onNodeWithText("Enviar").assertIsNotEnabled()
        compose.onNodeWithText("Nova pergunta").assertIsNotEnabled()
    }

    @Test
    fun feedbackAndQuestionHaveDistinctLabelsAndKeepTheirContent() {
        var state by mutableStateOf(ChatState())
        compose.setContent {
            MyEnglishTheme { ChatScreen(state, {}, {}, {}) }
        }
        compose.runOnIdle {
            state = ChatState(messages = listOf(
                ChatMessage(ChatRole.USER, "I goed home"),
                ChatMessage(ChatRole.TUTOR, "📊 Nota: 8/10\n\n✍️ Versão corrigida:\nI went home"),
                ChatMessage(ChatRole.TUTOR, "❓ What did you do next?"),
            ))
        }

        compose.onNodeWithText("Feedback do tutor").assertIsDisplayed()
        compose.onNodeWithText("📊 Nota: 8/10\n\n✍️ Versão corrigida:\nI went home").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToIndex(2)
        compose.onNodeWithText("Sua próxima pergunta").assertIsDisplayed()
        compose.onNodeWithText("What did you do next?").assertIsDisplayed()
    }

    @Test
    fun messagesFromTheUserAreNotClassifiedAsQuestions() {
        compose.setContent {
            MyEnglishTheme {
                ChatScreen(ChatState(messages = listOf(ChatMessage(ChatRole.USER, "❓ Is this correct?"))), {}, {}, {})
            }
        }

        compose.onNodeWithText("❓ Is this correct?").assertIsDisplayed()
        compose.onNodeWithText("Você").assertIsDisplayed()
        compose.onNodeWithText("Sua próxima pergunta").assertDoesNotExist()
    }

    @Test
    fun newFeedbackAndQuestionScrollIntoViewAutomatically() {
        val history = (1..30).map { ChatMessage(ChatRole.USER, "Previous message $it") }
        var state by mutableStateOf(ChatState(messages = history))
        compose.setContent {
            MyEnglishTheme { ChatScreen(state, {}, {}, {}) }
        }
        compose.onNode(hasScrollAction()).performScrollToIndex(0)
        compose.runOnIdle {
            state = ChatState(
                messages = history + ChatMessage(ChatRole.TUTOR, "New feedback"),
                busy = true,
                generatingNextQuestion = true,
            )
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            runCatching { compose.onNodeWithText("New feedback").assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Gerando a próxima pergunta").assertIsDisplayed()
        compose.onNodeWithText("Enviar").assertIsNotEnabled()

        compose.runOnIdle {
            state = ChatState(messages = state.messages + ChatMessage(ChatRole.TUTOR, "❓ New question"))
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            runCatching { compose.onNodeWithText("New question").assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Gerando a próxima pergunta").assertDoesNotExist()
    }
}

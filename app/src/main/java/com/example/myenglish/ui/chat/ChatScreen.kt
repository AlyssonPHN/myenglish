package com.example.myenglish.ui.chat

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myenglish.data.chat.ChatMessage
import com.example.myenglish.data.chat.ChatRole
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChatRoute(viewModel: ChatViewModel, onOpenSettings: () -> Unit, onOpenGuide: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ChatScreen(state, viewModel::onIntent, onOpenSettings, onOpenGuide)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatState,
    onIntent: (ChatIntent) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val audioRecorder = remember(context) { ChatAudioRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableStateOf(0) }
    var recordingError by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    val animatedFeedbackKeys = remember { mutableSetOf<String>() }
    var previousKeys by remember { mutableStateOf(emptySet<String>()) }
    val messageKeys = remember(state.messages) {
        val occurrences = mutableMapOf<ChatMessage, Int>()
        state.messages.map { message ->
            val occurrence = occurrences.getOrDefault(message, 0)
            occurrences[message] = occurrence + 1
            "${message.role.name}:$occurrence:${message.text}"
        }
    }
    fun startRecording() {
        try {
            audioRecorder.start()
            recording = true
            recordingError = null
        } catch (e: Exception) {
            recordingError = "Não foi possível iniciar a gravação: ${e.message ?: "erro desconhecido"}"
        }
    }
    fun sendRecording() {
        try {
            val bytes = audioRecorder.stop()
            recording = false
            if (bytes.isNotEmpty()) onIntent(ChatIntent.SendAudio(bytes, "audio/ogg"))
            else recordingError = "O áudio ficou vazio. Tente gravar novamente."
        } catch (e: Exception) {
            recording = false
            recordingError = "Não foi possível finalizar a gravação: ${e.message ?: "tente gravar por mais tempo"}"
        }
    }
    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording() else recordingError = "Permita o acesso ao microfone para gravar áudio."
    }
    DisposableEffect(audioRecorder) {
        onDispose { audioRecorder.cancel() }
    }
    LaunchedEffect(recording) {
        if (recording) {
            for (second in 1..MAX_RECORDING_SECONDS) {
                delay(1_000)
                recordingSeconds = second
            }
            sendRecording()
        } else {
            recordingSeconds = 0
        }
    }
    LaunchedEffect(state.messages) {
        val firstNewFeedback = if (previousKeys.isEmpty()) -1 else state.messages.indices.firstOrNull { index ->
            state.messages[index].isFeedback() && messageKeys[index] !in previousKeys
        } ?: -1
        previousKeys = messageKeys.toSet()
        animatedFeedbackKeys.retainAll(previousKeys)
        if (state.messages.isNotEmpty()) {
            val target = firstNewFeedback.takeIf { it >= 0 } ?: state.messages.lastIndex
            listState.animateScrollToItem(target)
            if (state.messages[target].isFeedback()) {
                delay(550)
                listState.animateScrollToItem(target)
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("MyEnglish", fontWeight = FontWeight.Bold)
                        Text("Seu espaço para praticar", style = MaterialTheme.typography.labelMedium)
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.semantics { contentDescription = "Opções" },
                        ) { SettingsIcon() }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(text = { Text("Configurações") }, onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            })
                            DropdownMenuItem(text = { Text("Ajuda") }, onClick = {
                                menuExpanded = false
                                onOpenGuide()
                            })
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding()
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Let's practice!", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text("Escreva em inglês, grave um áudio ou peça uma nova pergunta para começar.")
                                Text(
                                    "Antes, configure e salve sua chave de IA no menu de opções.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                itemsIndexed(state.messages, key = { index, _ -> messageKeys[index] }) { index, message ->
                    val modifier = Modifier.animateItem(fadeInSpec = tween(350), placementSpec = tween(250))
                    if (message.isFeedback()) {
                        AnimatedFeedback(message, messageKeys[index], animatedFeedbackKeys, modifier)
                    } else {
                        MessageBubble(message, modifier)
                    }
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    recordingError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (recording) {
                        Text(
                            "Gravando áudio ($recordingSeconds/$MAX_RECORDING_SECONDS s). Toque no microfone para enviar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (state.generatingNextQuestion) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Column(
                                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "Gerando a próxima pergunta",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                )
                            }
                        }
                    } else if (state.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("O tutor está pensando…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    OutlinedTextField(
                        value = state.draft,
                        onValueChange = { onIntent(ChatIntent.EditDraft(it)) },
                        label = { Text("Sua mensagem em inglês") },
                        enabled = !state.busy && !recording,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        maxLines = 5,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onIntent(ChatIntent.NewQuestion) },
                            enabled = !state.busy && !recording,
                            modifier = Modifier.weight(1f),
                        ) { Text("Nova pergunta") }
                        IconButton(
                            onClick = {
                                recordingError = null
                                if (recording) {
                                    sendRecording()
                                } else if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    startRecording()
                                } else {
                                    microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            enabled = !state.busy,
                            modifier = Modifier.semantics {
                                contentDescription = if (recording) "Parar e enviar áudio" else "Gravar áudio"
                            },
                        ) { Text(if (recording) "■" else "🎙️") }
                        Button(
                            onClick = { onIntent(ChatIntent.Send) },
                            enabled = !state.busy && !recording && state.draft.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) { Text("Enviar") }
                    }
                }
            }
        }
    }
}

private fun ChatMessage.isQuestion() = role == ChatRole.TUTOR && text.startsWith("❓ ")

private fun ChatMessage.isFeedback() = role == ChatRole.TUTOR && !isQuestion()

private const val MAX_RECORDING_SECONDS = 120

@Composable
private fun AnimatedFeedback(message: ChatMessage, key: String, animatedKeys: MutableSet<String>, modifier: Modifier) {
    var visible by remember(key) { mutableStateOf(key in animatedKeys) }
    LaunchedEffect(key) {
        animatedKeys.add(key)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 6 } +
            expandVertically(tween(500), expandFrom = Alignment.Top),
    ) {
        MessageBubble(message)
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, modifier: Modifier = Modifier) {
    val isUser = message.role == ChatRole.USER
    val isQuestion = message.isQuestion()
    val isFeedback = message.isFeedback()
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Surface(
            modifier = Modifier.fillMaxWidth(if (isQuestion) 1f else 0.88f).widthIn(max = 560.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 20.dp,
            ),
            color = when {
                isQuestion -> colors.primaryContainer
                isUser -> colors.secondaryContainer
                isFeedback -> colors.tertiaryContainer
                else -> colors.surface
            },
            contentColor = when {
                isQuestion -> colors.onPrimaryContainer
                isUser -> colors.onSecondaryContainer
                isFeedback -> colors.onTertiaryContainer
                else -> colors.onSurface
            },
            border = if (isQuestion) BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f)) else null,
            tonalElevation = if (isQuestion) 3.dp else 0.dp,
        ) {
            Column(
                Modifier.padding(horizontal = if (isQuestion) 20.dp else 16.dp, vertical = if (isQuestion) 18.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (isQuestion) 8.dp else 4.dp),
            ) {
                Text(
                    when {
                        isUser -> "Você"
                        isQuestion -> "Sua próxima pergunta"
                        else -> "Feedback do tutor"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (isQuestion) message.text.removePrefix("❓ ") else message.text,
                    style = if (isQuestion) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isQuestion) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun SettingsIcon() {
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val inner = size.minDimension * 0.30f
        val outer = size.minDimension * 0.43f
        drawCircle(color, radius = inner, center = center, style = Stroke(width = 2.dp.toPx()))
        drawCircle(color, radius = size.minDimension * 0.10f, center = center, style = Stroke(width = 2.dp.toPx()))
        repeat(8) { index ->
            val angle = index * Math.PI / 4
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            drawLine(color, center + Offset(x * inner, y * inner), center + Offset(x * outer, y * outer), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

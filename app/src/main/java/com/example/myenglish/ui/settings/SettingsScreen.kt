package com.example.myenglish.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myenglish.data.settings.EnglishLevel
import com.example.myenglish.data.settings.AiProvider
import com.example.myenglish.ui.guide.BOT_FATHER_URL
import com.example.myenglish.ui.guide.GEMINI_KEY_URL
import com.example.myenglish.ui.guide.GROK_KEY_URL
import com.example.myenglish.ui.guide.GROQ_CLOUD_KEY_URL
import com.example.myenglish.ui.theme.MyEnglishTheme
import java.io.File

/** Stateful entry point: wires the ViewModel and handles one-shot effects. */
@Composable
fun SettingsRoute(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Denied is fine: the service still runs, the ongoing notification is just hidden. */ }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                SettingsEffect.RequestNotificationPermission -> {
                    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    if (needsPermission) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                SettingsEffect.OpenBatteryOptimizationSettings -> {
                    val powerManager = context.getSystemService(PowerManager::class.java)
                    if (powerManager.isIgnoringBatteryOptimizations(context.packageName)) {
                        snackbarHostState.showSnackbar("O app já está liberado da otimização de bateria")
                    } else {
                        @SuppressLint("BatteryLife")
                        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData("package:${context.packageName}".toUri())
                        try {
                            context.startActivity(request)
                        } catch (_: ActivityNotFoundException) {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                }
            }
        }
    }

    SettingsScreen(state = state, snackbarHostState = snackbarHostState, onIntent = viewModel::onIntent, onBack = onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    snackbarHostState: SnackbarHostState,
    onIntent: (SettingsIntent) -> Unit,
    onBack: () -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configurações") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Voltar") } },
                actions = { TextButton(onClick = { onIntent(SettingsIntent.OpenGuide) }) { Text("Ajuda") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StatusCard(state, onIntent)
            TelegramCard(state, onIntent)
            GeminiCard(state, onIntent)
            StudyCard(state, onIntent)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                BusyButton(
                    text = "Salvar",
                    busy = state.busy == BusyAction.Saving,
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f),
                ) { onIntent(SettingsIntent.Save) }
                BusyButton(
                    text = "Testar conexão",
                    busy = state.busy == BusyAction.Testing,
                    enabled = !state.isBusy,
                    outlined = true,
                    modifier = Modifier.weight(1f),
                ) { onIntent(SettingsIntent.TestConnection) }
            }
            TextButton(onClick = { onIntent(SettingsIntent.OpenBatterySettings) }) {
                Text("Liberar app da otimização de bateria (recomendado)")
            }
        }
    }
}

@Composable
private fun StatusCard(state: SettingsState, onIntent: (SettingsIntent) -> Unit) {
    SectionCard("Tutor no Telegram") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (state.enabled) "Ativado" else "Pausado", fontWeight = FontWeight.Bold)
                Text(
                    text = if (state.serviceRunning) "Serviço em execução" else "Serviço parado",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (state.busy == BusyAction.Toggling) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Switch(
                checked = state.enabled,
                enabled = !state.isBusy,
                onCheckedChange = { onIntent(SettingsIntent.ToggleTutor(it)) },
            )
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Text(
                text = "👉 ${state.nextStepHint()}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
            )
        }
        state.status.pendingQuestion?.let {
            Text("Pergunta atual:", style = MaterialTheme.typography.labelMedium)
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        state.status.lastActivity?.let {
            Text("Última atividade: $it", style = MaterialTheme.typography.bodySmall)
        }
        state.status.lastError?.let {
            Text("Último erro: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        BusyButton(
            text = "Enviar pergunta agora",
            busy = state.busy == BusyAction.SendingQuestion,
            enabled = !state.isBusy,
            outlined = true,
            modifier = Modifier.fillMaxWidth(),
        ) { onIntent(SettingsIntent.SendQuestionNow) }
    }
}

@Composable
private fun TelegramCard(state: SettingsState, onIntent: (SettingsIntent) -> Unit) {
    val uriHandler = LocalUriHandler.current
    SectionCard("Telegram (opcional)") {
        Text(
            "1. No Telegram, fale com @BotFather, envie /newbot e copie o token.\n" +
                "2. Abra o seu bot e envie /start.\n" +
                "3. Cole o token abaixo e toque em Detectar.",
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onClick = { uriHandler.openUri(BOT_FATHER_URL) }) { Text("Abrir @BotFather no Telegram") }
        SecretField(
            label = "Token do bot",
            value = state.form.botToken,
            error = state.errors[FormField.BotToken],
            hint = "Enviado pelo @BotFather. Ex.: 123456:ABC-xyz…",
        ) { onIntent(SettingsIntent.BotTokenChanged(it)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FormTextField(
                label = "Chat ID",
                value = state.form.chatId,
                error = state.errors[FormField.ChatId],
                hint = "Seu chat com o bot",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f),
            ) { onIntent(SettingsIntent.ChatIdChanged(it)) }
            Spacer(Modifier.width(8.dp))
            BusyButton(
                text = "Detectar",
                busy = state.busy == BusyAction.DetectingChatId,
                enabled = !state.isBusy,
                outlined = true,
            ) { onIntent(SettingsIntent.DetectChatId) }
        }
    }
}

@Composable
private fun GeminiCard(state: SettingsState, onIntent: (SettingsIntent) -> Unit) {
    val uriHandler = LocalUriHandler.current
    SectionCard("Inteligência artificial") {
        Text(
            "Escolha um provedor em nuvem ou importe um modelo para processar as mensagens neste aparelho.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            AiProvider.entries.forEach { provider ->
                FilterChip(
                    selected = state.form.aiProvider == provider,
                    onClick = { onIntent(SettingsIntent.AiProviderSelected(provider)) },
                    label = { Text(provider.label) },
                )
            }
        }
        when (state.form.aiProvider) {
            AiProvider.GEMINI -> {
                TextButton(onClick = { uriHandler.openUri(GEMINI_KEY_URL) }) {
                    Text("Criar API key do Gemini")
                }
                SecretField(
                    label = "Gemini API key",
                    value = state.form.geminiApiKey,
                    error = state.errors[FormField.AiApiKey],
                ) { onIntent(SettingsIntent.GeminiApiKeyChanged(it)) }
            }
            AiProvider.GROK -> {
                TextButton(onClick = { uriHandler.openUri(GROK_KEY_URL) }) {
                    Text("Criar API key da xAI")
                }
                Text(
                    "A API da xAI é cobrada conforme o uso e pode exigir créditos; não é uma alternativa gratuita garantida.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                SecretField(
                    label = "xAI API key",
                    value = state.form.grokApiKey,
                    error = state.errors[FormField.AiApiKey],
                ) { onIntent(SettingsIntent.GrokApiKeyChanged(it)) }
            }
            AiProvider.GROQ_CLOUD -> {
                TextButton(onClick = { uriHandler.openUri(GROQ_CLOUD_KEY_URL) }) {
                    Text("Criar API key no Groq Cloud")
                }
                Text(
                    "O Groq Cloud oferece cotas gratuitas sujeitas a limites; confira as cotas atuais da sua conta.",
                    style = MaterialTheme.typography.bodySmall,
                )
                SecretField(
                    label = "Groq Cloud API key",
                    value = state.form.groqCloudApiKey,
                    error = state.errors[FormField.AiApiKey],
                ) { onIntent(SettingsIntent.GroqCloudApiKeyChanged(it)) }
            }
            AiProvider.LITERT_LOCAL -> {
                val installedModel = state.form.localModelPath
                    .takeIf(String::isNotBlank)
                    ?.let { File(it).isFile } == true
                Text(
                    "O modelo roda neste aparelho; seus prompts não são enviados à nuvem. Baixe o modelo recomendado " +
                        "uma vez para começar.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (installedModel) {
                    Text("Modelo local instalado • pronto para usar", style = MaterialTheme.typography.bodySmall)
                }
                state.errors[FormField.LocalModel]?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                state.localModelDownloadProgress?.let { progress ->
                    val percent = (progress.fraction * 100).toInt().coerceIn(0, 100)
                    LinearProgressIndicator(progress = progress.fraction, modifier = Modifier.fillMaxWidth())
                    Text(
                        "Baixando modelo: $percent% " +
                            "(${formatMiB(progress.downloadedBytes)} / ${formatMiB(progress.totalBytes)} MiB)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                BusyButton(
                    text = if (installedModel) "Modelo baixado"
                    else "Baixar Qwen3 0.6B (${com.example.myenglish.data.litert.LocalLiteRtModel.MODEL_SIZE_LABEL})",
                    busy = state.busy == BusyAction.DownloadingLocalModel,
                    enabled = !state.isBusy && !installedModel,
                    outlined = true,
                    modifier = Modifier.fillMaxWidth(),
                ) { onIntent(SettingsIntent.PrepareLocalModelDownload) }
                if (state.showLocalModelConfirmation) {
                    AlertDialog(
                        onDismissRequest = { onIntent(SettingsIntent.DismissLocalModelDownload) },
                        title = { Text("Baixar modelo local?") },
                        text = {
                            Text(
                                "Qwen3 0.6B ocupa cerca de 328 MiB para baixar e precisa de aproximadamente 2 GB " +
                                    "de memória livre para executar. O download usa a conexão atual; Wi-Fi é recomendado. " +
                                    "O arquivo será verificado e guardado neste aparelho.",
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { onIntent(SettingsIntent.ConfirmLocalModelDownload) }) {
                                Text("Baixar modelo")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { onIntent(SettingsIntent.DismissLocalModelDownload) }) {
                                Text("Agora não")
                            }
                        },
                    )
                }
            }
        }

        if (state.form.aiProvider != AiProvider.LITERT_LOCAL) ModelPicker(state, onIntent)
    }
}

private fun formatMiB(bytes: Long): String = String.format("%.1f", bytes / (1024f * 1024f))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPicker(state: SettingsState, onIntent: (SettingsIntent) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val models = state.availableModels.takeIf { state.modelsProvider == state.form.aiProvider }.orEmpty()
    val selectedModel = models.firstOrNull { it == state.form.activeModel }
    val modelHint = when {
        state.modelsLoaded && state.modelsProvider == state.form.aiProvider && selectedModel == null ->
            "Este modelo não apareceu na lista de ${state.form.aiProvider.label}. Selecione um modelo disponível."
        models.isEmpty() ->
            "Busque os modelos de ${state.form.aiProvider.label} usando a chave acima."
        else ->
            "Lista de ${state.form.aiProvider.label}. Se um modelo falhar, atualize a lista e tente outro."
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded && models.isNotEmpty() },
    ) {
        OutlinedTextField(
            value = selectedModel ?: state.form.activeModel,
            onValueChange = {},
            readOnly = true,
            label = { Text("Modelo") },
            isError = state.errors[FormField.GeminiModel] != null ||
                (state.modelsLoaded && state.modelsProvider == state.form.aiProvider && selectedModel == null),
            supportingText = {
                Text(state.errors[FormField.GeminiModel] ?: modelHint)
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            enabled = models.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().menuAnchor(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            models.forEach { model ->
                DropdownMenuItem(
                    text = { Text(model) },
                    onClick = {
                        onIntent(
                            when (state.form.aiProvider) {
                                AiProvider.GEMINI -> SettingsIntent.GeminiModelChanged(model)
                                AiProvider.GROK -> SettingsIntent.GrokModelChanged(model)
                                AiProvider.GROQ_CLOUD -> SettingsIntent.GroqCloudModelChanged(model)
                                AiProvider.LITERT_LOCAL -> SettingsIntent.PrepareLocalModelDownload
                            }
                        )
                        expanded = false
                    },
                )
            }
        }
    }
    OutlinedButton(
        onClick = { onIntent(SettingsIntent.LoadModels) },
        enabled = !state.isBusy && state.form.activeApiKey.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (state.busy == BusyAction.LoadingModels) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            if (models.isEmpty()) "Buscar modelos de ${state.form.aiProvider.label}"
            else "Atualizar modelos de ${state.form.aiProvider.label}",
        )
    }
}

@Composable
private fun StudyCard(state: SettingsState, onIntent: (SettingsIntent) -> Unit) {
    SectionCard("Estudo") {
        Text("Nível de inglês", style = MaterialTheme.typography.labelMedium)
        Text(
            "As perguntas e correções se adaptam ao nível escolhido. Na dúvida, comece pelo B1.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            EnglishLevel.entries.forEach { level ->
                FilterChip(
                    selected = state.form.level == level,
                    onClick = { onIntent(SettingsIntent.LevelSelected(level)) },
                    label = { Text(level.label) },
                )
            }
        }
        FormTextField(
            label = "Intervalo entre perguntas (minutos)",
            value = state.form.intervalMinutes,
            error = state.errors[FormField.Interval],
            hint = "Tempo sem conversa até uma nova pergunta (mín. 15)",
            keyboardType = KeyboardType.Number,
        ) { onIntent(SettingsIntent.IntervalChanged(it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormTextField(
                label = "Início (hora)",
                value = state.form.activeStartHour,
                error = state.errors[FormField.ActiveStart],
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f),
            ) { onIntent(SettingsIntent.ActiveStartChanged(it)) }
            FormTextField(
                label = "Fim (hora)",
                value = state.form.activeEndHour,
                error = state.errors[FormField.ActiveEnd],
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f),
            ) { onIntent(SettingsIntent.ActiveEndChanged(it)) }
        }
        Text(
            "Perguntas automáticas só são enviadas nesse horário (0–23h; início = fim significa o dia todo). " +
                "Respostas são corrigidas a qualquer hora.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun FormTextField(
    label: String,
    value: String,
    error: String?,
    modifier: Modifier = Modifier.fillMaxWidth(),
    hint: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        modifier = modifier,
    )
}

@Composable
private fun SecretField(
    label: String,
    value: String,
    error: String?,
    hint: String? = null,
    onValueChange: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    FormTextField(
        label = label,
        value = value,
        error = error,
        hint = hint,
        keyboardType = KeyboardType.Password,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { visible = !visible }) { Text(if (visible) "Ocultar" else "Mostrar") }
        },
        onValueChange = onValueChange,
    )
}

@Composable
private fun BusyButton(
    text: String,
    busy: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(text)
    }
    if (outlined) {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) { content() }
    } else {
        Button(onClick = onClick, enabled = enabled, modifier = modifier) { content() }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    MyEnglishTheme {
        SettingsScreen(
            state = SettingsState(
                isLoading = false,
                enabled = true,
                serviceRunning = true,
                status = TutorStatusUi(pendingQuestion = "What did you do last weekend?", lastActivity = "06/11 10:30"),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIntent = {},
        )
    }
}

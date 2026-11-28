# MyEnglish — English Tutor in the App and Telegram

🇺🇸 [English](#-english) ·  🇧🇷 [Português](#-português)

---
## 🇺🇸 English

### What it is

**MyEnglish** is a native Android app (Kotlin + Jetpack Compose, **MVI** architecture) that acts as a personal English tutor, with a choice of cloud **Gemini (Google)**, **Grok (xAI)**, **Groq Cloud** or local **LiteRT-LM**:

**In-app chat:** opens as the main screen. Use the gear menu to open **Configurações**, configure and save a cloud AI key/model, or select **LiteRT-LM (neste aparelho)** and download the recommended model from the app. Write in English or tap **Nova pergunta** to get a question; the tutor shows corrections and the next question. The history is stored unencrypted on the device (up to 100 messages), separately from Telegram. In-app chat is text-only and does not require Telegram or the background tutor. LiteRT-LM processes prompts locally; cloud-provider prompts are sent to the selected provider.

**Optional Telegram:** configure a bot and Chat ID to use the existing flow, including scheduled questions and audio:

1. At configurable intervals, the app generates an English question with the selected AI provider and sends it to you on **Telegram**.
2. You reply directly in the Telegram chat — **by text or voice message** 🎙️.
3. The app picks up your reply (via *long polling*), asks the selected AI to correct/evaluate it, and sends back **a corrected version + feedback in Portuguese + a score (0–10)**, together with the **next question**. Voice replies are transcribed; pronunciation assessment is available with Gemini.

Each user configures an API key for a selected cloud provider, or imports a local model for LiteRT-LM. Telegram credentials are only needed for Telegram. Groq Cloud offers a free tier subject to limits and change; xAI/Grok usage may incur charges.

### Features

- **In-app "How to use" guide**: opens automatically on first launch and can be reopened from **Ajuda** in the gear menu or settings (step-by-step setup, commands, schedule rules, what each button does, troubleshooting and privacy).
- **Next-step hint** on the Telegram tutor card, plus links to the providers' key pages and helper text under the fields.
- **In-app text chat** on the main screen, with a special entrance animation for tutor feedback and highlighted question cards. After feedback, a progress indicator is shown for three seconds before the already-generated next question appears; the chat scrolls to each new item. Its local history and pending question are independent of Telegram.
- Questions adapted to the learner's level (A1–C2).
- **AI provider**: choose Gemini, Grok (xAI), Groq Cloud or LiteRT-LM on-device. Each cloud provider keeps its own key/model; LiteRT-LM uses a model file imported from the device.
- **On-device inference**: LiteRT-LM downloads Qwen3 0.6B (about 328 MiB) from the official LiteRT Community model on Hugging Face, with explicit confirmation, progress, and SHA-256 verification. After downloading, local chat needs no API key or network connection. The app prefers GPU acceleration, explicitly falls back to CPU if GPU initialization is unavailable, and prepares the model in the background when LiteRT-LM is selected. About 2 GB of free memory is required.
- **Voice answers**: send a voice message (up to 2 min). Gemini analyzes audio directly and can provide approximate pronunciation tips. Grok transcribes the audio through xAI's speech API and evaluates the transcript; it does not assess pronunciation.
- Groq Cloud transcribes audio with Whisper Large V3 Turbo and evaluates the transcript; it does not assess pronunciation.
- **Available models**: enter the key and tap **Buscar modelos disponíveis** (Fetch available models) to load models compatible with the selected provider. A listed model may still be temporarily unavailable or require credits.
- Telegram: configurable interval between questions (minimum 15 min, default 60 min) and active hours (default 8:00–22:00; start = end means "always active").
- Telegram: the interval counts from the last activity; in-app messages do not reset it.
- Automatic Chat ID detection (**Detectar** button).
- **Testar conexão** (test connection): tests the selected AI provider; when Telegram is configured, also tests the bot and sends a message.
- **Enviar pergunta agora** sends a question to Telegram. The enabled Telegram tutor is rescheduled after device reboot or app update.
- Telegram chat commands:

| Command | Action |
|---------|--------|
| `/start`, `/id` | Replies with that chat's Chat ID |
| `/next` | Sends a new question |
| `/help` | Shows help |
| any text | Evaluated as the answer to the pending question |
| voice message / audio | Gemini: correction + approximate pronunciation tips; Grok and Groq Cloud: transcription and text correction |

### Setup (end user)

#### In-app chat

1. Open **Configurações** from the gear menu in the chat. In **Inteligência artificial**, choose Gemini, Grok (xAI) or Groq Cloud and create an API key at <https://aistudio.google.com/apikey>, <https://console.x.ai/team/default/api-keys> or <https://console.groq.com/keys>. To run locally, select **LiteRT-LM (neste aparelho)** instead.
2. For a cloud provider, paste the key and optionally tap **Buscar modelos de...**. For LiteRT-LM, tap **Baixar Qwen3 0.6B**, review the download size and memory requirements, and confirm. The app downloads and verifies the model. Choose your English level and tap **Salvar**. **Testar conexão** runs a prompt with the selected provider/model.
3. Tap **Voltar** to return to the chat. Write an English message and tap **Enviar**, or tap **Nova pergunta** to start with a question. The tutor displays feedback and, when provided by the AI, the next question.
4. The chat keeps its own pending question and up to 100 messages on the device; it is separate from Telegram and is not synchronized with it. If sending fails, the draft remains available for retry.

The in-app chat accepts text only and does not schedule questions or require Telegram, a bot, or the background service. Cloud providers require internet and a saved key/model. LiteRT-LM downloads Qwen3 0.6B (about 328 MiB) once, stores it in the app's private storage, and runs it locally with GPU acceleration and CPU fallback; around 2 GB of free memory is needed. The model is prepared in the background when LiteRT-LM is selected. Wi-Fi is recommended for the download.

#### Telegram (optional)

1. In Telegram, open **@BotFather**, send `/newbot` and copy the bot **token**.
2. Open the chat with your bot and send `/start`.
3. In the app, open **Configurações** from the gear menu, paste the token and tap **Detectar** to fill in the Chat ID.
4. Configure a cloud AI provider as described above, then choose the interval and active hours → **Salvar** → **Testar conexão**. LiteRT-LM can also generate Telegram text responses locally, but Telegram voice messages require a cloud provider.
5. Turn the Telegram tutor switch on. Grant notification permission and, ideally, disable battery optimization for the app.

> **Why does each user need their own bot?** The Telegram Bot API allows only one `getUpdates` consumer per bot. Multiple devices polling the same bot get **409 Conflict** errors and messages are lost. A shared bot would require a server with a webhook.

### Architecture

```
Settings UI ──▶ SettingsViewModel (MVI) ──▶ TutorController ──▶ Settings DataStore
Chat UI ──▶ ChatViewModel (MVI) ──▶ DefaultInAppChat ──▶ Chat DataStore
                                             │
                                             └──▶ TutorEngine.generateForTutor ──▶ Cloud APIs or local LiteRT-LM
Telegram service / worker ──▶ TutorEngine ──▶ Telegram API + cloud/local text model + Telegram state
```

**Layers and packages** (`app/src/main/java/com/example/myenglish/`):

| Package | Responsibility |
|---------|----------------|
| `ui/mvi` | Base `MviViewModel`: `state` (StateFlow), `effects` (Channel → Flow), `setState`, `sendEffect` |
| `ui/settings` | MVI contract (`SettingsState`, `SettingsIntent`, `SettingsEffect`), pure reducer, ViewModel and Compose screen |
| `ui/chat` | `ChatState`, `ChatIntent`, `ChatViewModel` and Compose conversation screen |
| `ui/guide` | `GuideScreen` (usage guide), shown through `SettingsState.showGuide` |
| `domain` | `TutorEngine` (Telegram and AI generation), `DefaultInAppChat` (independent in-app conversation), `TutorPrompts`, `TutorSchedule` and `TutorController` |
| `data/chat` | In-app messages and pending question in a separate Preferences DataStore; keeps the most recent 100 messages |
| `data/telegram` | Bot API client: `getMe`, `deleteWebhook`, `getUpdates`, `sendMessage` (splits texts > 4000 chars) |
| `data/gemini`, `data/grok`, `data/groqcloud`, `data/litert` | Gemini, xAI Grok, Groq Cloud and on-device LiteRT-LM runtime/model import |
| `data/settings`, `data/state` | DataStore persistence: user settings and tutor state (Telegram offset, pending question, recent history, last error) |
| `service` | `TutorService` (Foreground Service) and `BootReceiver` |
| `worker` | `QuestionWorker` + `TutorScheduler` (periodic WorkManager) |
| `di` | `AppContainer` (manual DI) and `DefaultTutorController` |

**MVI flow:**
- The screen emits `SettingsIntent`s (field edit, save, toggle, detect, test…).
- Form edits go through a **pure reducer** (`SettingsReducer`) with no side effects.
- Async actions run in the ViewModel with a busy indicator; results become a new `SettingsState` or a `SettingsEffect` (snackbar, permission request, open battery settings).
- The chat screen emits `ChatIntent`s for editing, sending and requesting a question. `ChatViewModel` exposes `ChatState`, observes the stored history and shows busy or error states; successful messages, feedback and pending question are saved together.

**Telegram background execution (reliability):**
- **Foreground Service** (type `specialUse`, persistent notification): long-polling loop (`getUpdates` with a 25 s timeout) + scheduled-question check. Near real-time replies. On errors it backs off exponentially from 5 s up to 5 min.
- **WorkManager** (periodic, ≥ 15 min, requires network): safety net if the system kills the service — tries to restart it, processes pending replies and sends the scheduled question. Doze-friendly.
- **BootReceiver**: reschedules everything after `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`.
- `TutorEngine` uses two `Mutex`es: one ensures a single `getUpdates` at a time; the other serializes question sending and answer evaluation.
- The Telegram offset always advances, even if evaluation fails (the user gets a ⚠️ warning), avoiding reprocessing loops.
- Messages from other chats are ignored (except `/start` and `/id`).

### Stack

- Kotlin 2.4, AGP 9.5 (built-in Kotlin), Gradle 9.6, JDK 17
- minSdk 31 (Android 12), target/compileSdk 37
- Jetpack Compose + Material 3, Lifecycle ViewModel
- LiteRT-LM 0.20.0 (GPU backend with CPU fallback; `.litertlm` models)
- WorkManager, DataStore Preferences
- OkHttp + org.json, Kotlin Coroutines

### Build and tests

```bash
./gradlew assembleDebug          # build debug APK
./gradlew installDebug           # install on connected device/emulator
./gradlew testDebugUnitTest      # unit tests
./gradlew lintDebug              # lint
```

Unit tests (`app/src/test`): time rules, prompts/parsing, provider parsers, settings, and in-app chat state and persistence.

### Limitations and notes

- Bot token, AI keys and in-app chat history are stored **unencrypted** in DataStore; app backup is disabled (`allowBackup=false`).
- The real end-to-end Telegram/Gemini flow was not tested in the development environment (network blocked `api.telegram.org`); UI, service, WorkManager and permissions were verified on an emulator.
- On **Google Play**, the `specialUse` service type and the direct battery-optimization exemption request require justification/review. There is no such restriction for APK sideloading.
- UI texts are hardcoded in Portuguese (no full i18n `strings.xml`).
- Availability and limits depend on the provider. Groq Cloud's free quota may change or be reached; xAI Grok and speech transcription may incur charges. Check limits and pricing before use.
- Audio: 2-minute limit (and < 20 MB, Telegram's `getFile` limit); uses more quota than text; pronunciation feedback is an AI estimate, not a precise phonetic assessment.

---

## 🇧🇷 Português

### O que é

**MyEnglish** é um app Android nativo (Kotlin + Jetpack Compose, arquitetura **MVI**) que funciona como um tutor de inglês pessoal, com opção de IA na nuvem **Gemini (Google)**, **Grok (xAI)**, **Groq Cloud** ou local **LiteRT-LM**:

**Chat no próprio app:** é a tela principal. Use o menu da engrenagem para abrir **Configurações**, configure e salve uma chave/modelo de IA na nuvem ou selecione **LiteRT-LM (neste aparelho)** e baixe o modelo recomendado pelo app. Escreva em inglês ou peça uma **Nova pergunta**; o tutor mostra a correção e a próxima pergunta. O histórico é guardado sem criptografia neste aparelho (até 100 mensagens), separado do Telegram. O chat interno é somente por texto e não requer Telegram nem tutor em segundo plano. Com LiteRT-LM, os prompts são processados localmente; com um provedor em nuvem, são enviados a esse provedor.

**Telegram opcional:** configure o bot e o Chat ID para usar o fluxo existente, inclusive perguntas agendadas e áudio:

1. Em intervalos configuráveis, o app gera uma pergunta em inglês com o provedor escolhido e a envia para você no **Telegram**.
2. Você responde no próprio chat do Telegram — **por texto ou por mensagem de voz** 🎙️.
3. O app capta a resposta (via *long polling*), pede à IA escolhida para corrigir/avaliar e devolve **versão corrigida + feedback em português + nota (0–10)**, já com a **próxima pergunta**. Em respostas por áudio, também envia a transcrição; a avaliação de pronúncia está disponível com Gemini.

Cada usuário configura uma chave para o provedor em nuvem ou importa um modelo local para LiteRT-LM. As credenciais do Telegram só são necessárias para usar o Telegram. Groq Cloud oferece um nível gratuito sujeito a limites e alterações; Grok (xAI) pode gerar cobrança.

### Funcionalidades

- **Guia "Como usar"** dentro do app: abre automaticamente no primeiro acesso e pode ser reaberto em **Ajuda** no menu da engrenagem ou nas configurações (passo a passo, comandos, regras de horário, função de cada botão, problemas comuns e privacidade).
- **Dica de próximo passo** no cartão do tutor do Telegram, links para criar as chaves dos provedores e textos de ajuda nos campos.
- **Chat por texto na tela principal**, com animação especial para o feedback do tutor e cartões de pergunta destacados. Após o feedback, um indicador aparece por três segundos antes de mostrar a próxima pergunta já gerada; o chat rola automaticamente para cada novo conteúdo. O histórico local e a pergunta pendente são independentes do Telegram.
- Perguntas adaptadas ao nível (A1–C2).
- **Provedor de IA**: escolha Gemini, Grok (xAI), Groq Cloud ou LiteRT-LM local. Cada provedor em nuvem mantém sua própria chave/modelo; o LiteRT-LM usa um arquivo importado do aparelho.
- **Inferência no aparelho**: o app baixa Qwen3 0.6B (cerca de 328 MiB) do modelo oficial LiteRT Community no Hugging Face, com confirmação explícita, progresso e verificação SHA-256. Depois, o chat local não precisa de API key nem conexão de rede. O app prioriza a GPU, usa a CPU como fallback explícito se a inicialização da GPU não estiver disponível e prepara o modelo em segundo plano quando LiteRT-LM é selecionado. São necessários cerca de 2 GB de memória livre.
- **Respostas por áudio**: mande uma mensagem de voz (até 2 min). Com Gemini, o áudio é analisado diretamente e pode receber dicas aproximadas de pronúncia. Com Grok, o áudio é transcrito pela API de voz da xAI e a transcrição é corrigida; pronúncia não é avaliada.
- Com Groq Cloud, áudios são transcritos pelo Whisper Large V3 Turbo e o texto é corrigido; não há avaliação de pronúncia.
- **Modelos disponíveis**: preencha a chave e toque em **Buscar modelos disponíveis** para consultar modelos compatíveis com o provedor. Um modelo listado ainda pode ficar temporariamente indisponível ou exigir créditos.
- Telegram: intervalo configurável entre perguntas (mínimo de 15 min, padrão 60 min) e horário ativo (padrão 8h–22h; início = fim significa "sempre ativo").
- Telegram: o intervalo conta a partir da última atividade; mensagens no app não reiniciam esse intervalo.
- Detecção automática do Chat ID (botão **Detectar**).
- **Testar conexão** verifica a IA selecionada e, se o Telegram estiver configurado, também testa o bot e envia uma mensagem.
- **Enviar pergunta agora** envia uma pergunta ao Telegram. Quando ativado, o tutor do Telegram é reagendado após reinício do aparelho ou atualização do app.
- Comandos no chat do Telegram:

| Comando | Ação |
|---------|------|
| `/start`, `/id` | Responde com o Chat ID daquele chat |
| `/next` | Envia uma nova pergunta |
| `/help` | Mostra a ajuda |
| qualquer texto | É avaliado como resposta à pergunta pendente |
| mensagem de voz / áudio | Gemini: correção + dicas aproximadas de pronúncia; Grok e Groq Cloud: transcrição e correção do texto |

### Como configurar (usuário final)

#### Chat no app

1. Abra **Configurações** pelo menu da engrenagem no chat. Em **Inteligência artificial**, escolha Gemini, Grok (xAI) ou Groq Cloud e crie uma API key em <https://aistudio.google.com/apikey>, <https://console.x.ai/team/default/api-keys> ou <https://console.groq.com/keys>. Para inferência local, escolha **LiteRT-LM (neste aparelho)**.
2. Para um provedor em nuvem, cole a chave e opcionalmente toque em **Buscar modelos de...**. Para LiteRT-LM, toque em **Baixar Qwen3 0.6B**, confira o tamanho e o requisito de memória e confirme; o app baixa e verifica o modelo. Escolha o nível de inglês e toque em **Salvar**. **Testar conexão** executa um prompt usando o provedor/modelo escolhido.
3. Toque em **Voltar** para retornar ao chat. Escreva uma mensagem em inglês e toque em **Enviar**, ou toque em **Nova pergunta** para começar com uma pergunta. O tutor mostra a correção e, quando a IA fornecer, a próxima pergunta.
4. O chat mantém sua própria pergunta pendente e até 100 mensagens no aparelho; ele é separado do Telegram e não é sincronizado com ele. Se o envio falhar, o texto permanece disponível para tentar novamente.

O chat no app aceita somente texto; não agenda perguntas e não exige Telegram, bot ou serviço em segundo plano. Provedores em nuvem precisam de internet e chave/modelo salvos. LiteRT-LM baixa Qwen3 0.6B uma vez (cerca de 328 MiB), guarda o modelo no armazenamento privado do app e executa localmente, priorizando a GPU e usando a CPU como fallback explícito; são necessários aproximadamente 2 GB de memória livre. O modelo é preparado em segundo plano ao selecionar LiteRT-LM. Recomenda-se Wi-Fi para baixar.

#### Telegram (opcional)

1. No Telegram, abra o **@BotFather**, envie `/newbot` e copie o **token** do bot.
2. Abra o chat com o seu bot e envie `/start`.
3. No app, abra **Configurações** pelo menu da engrenagem, cole o token e toque em **Detectar** para preencher o Chat ID.
4. Configure um provedor de IA em nuvem conforme descrito acima, escolha o intervalo e o horário ativo → **Salvar** → **Testar conexão**. LiteRT-LM também pode gerar respostas de texto do Telegram localmente, mas mensagens de voz do Telegram exigem um provedor em nuvem.
5. Ative o tutor do Telegram no switch. Aceite a permissão de notificação e, de preferência, desative a otimização de bateria para o app.

> **Por que cada usuário precisa do próprio bot?** A Bot API do Telegram só permite um consumidor de `getUpdates` por bot. Vários aparelhos fazendo polling no mesmo bot geram erro **409 Conflict** e mensagens se perdem. Um bot compartilhado exigiria um servidor com webhook.

### Arquitetura

```
Tela de configurações ──▶ SettingsViewModel (MVI) ──▶ TutorController ──▶ DataStore de configurações
Tela de chat ──▶ ChatViewModel (MVI) ──▶ DefaultInAppChat ──▶ DataStore do chat
                                                │
                                                └──▶ TutorEngine.generateForTutor ──▶ APIs na nuvem ou LiteRT-LM local
Serviço / worker do Telegram ──▶ TutorEngine ──▶ API Telegram + modelo de texto local/nuvem + estado do Telegram
```

**Camadas e pacotes** (`app/src/main/java/com/example/myenglish/`):

| Pacote | Responsabilidade |
|--------|------------------|
| `ui/mvi` | `MviViewModel` base: `state` (StateFlow), `effects` (Channel → Flow), `setState`, `sendEffect` |
| `ui/settings` | Contrato MVI (`SettingsState`, `SettingsIntent`, `SettingsEffect`), reducer puro, ViewModel e tela Compose |
| `ui/chat` | `ChatState`, `ChatIntent`, `ChatViewModel` e tela Compose de conversa |
| `ui/guide` | Tela `GuideScreen` (guia de uso), exibida via `SettingsState.showGuide` |
| `domain` | `TutorEngine` (Telegram e geração com IA), `DefaultInAppChat` (conversa independente no app), `TutorPrompts`, `TutorSchedule` e `TutorController` |
| `data/chat` | Mensagens e pergunta pendente do chat no app, em DataStore Preferences separado; mantém as 100 mensagens mais recentes |
| `data/telegram` | Cliente da Bot API: `getMe`, `deleteWebhook`, `getUpdates`, `sendMessage` (quebra textos > 4000 caracteres) |
| `data/gemini`, `data/grok`, `data/groqcloud`, `data/litert` | Clientes Gemini, xAI Grok, Groq Cloud e runtime LiteRT-LM local/importação de modelos |
| `data/settings`, `data/state` | Persistência com DataStore: configurações do usuário e estado do tutor (offset do Telegram, pergunta pendente, histórico recente, último erro) |
| `service` | `TutorService` (Foreground Service) e `BootReceiver` |
| `worker` | `QuestionWorker` + `TutorScheduler` (WorkManager periódico) |
| `di` | `AppContainer` (injeção manual) e `DefaultTutorController` |

**Fluxo MVI:**
- A tela emite `SettingsIntent` (edição de campo, salvar, ativar, detectar, testar…).
- Edições de formulário passam por um **reducer puro** (`SettingsReducer`), sem efeitos colaterais.
- Ações assíncronas rodam no ViewModel com indicador de ocupado; resultados viram novo `SettingsState` ou `SettingsEffect` (snackbar, pedir permissão, abrir configurações de bateria).
- A tela de chat emite `ChatIntent` para editar, enviar e pedir pergunta. `ChatViewModel` expõe `ChatState`, observa o histórico salvo e apresenta os estados de processamento e erro; mensagens, correção e pergunta pendente são gravadas juntas após sucesso.

**Execução em segundo plano do Telegram (confiabilidade):**
- **Foreground Service** (tipo `specialUse`, notificação persistente): loop de long polling (`getUpdates` com timeout de 25 s) + verificação de pergunta agendada. Responde quase em tempo real. Em caso de erro faz *backoff* exponencial de 5 s até 5 min.
- **WorkManager** (periódico, ≥ 15 min, exige rede): rede de segurança caso o sistema mate o serviço — tenta reiniciá-lo, processa respostas pendentes e envia a pergunta agendada. Resistente ao Doze.
- **BootReceiver**: reagenda tudo após `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`.
- `TutorEngine` usa dois `Mutex`: um garante um único `getUpdates` por vez; outro serializa envio de perguntas e avaliação de respostas.
- O offset do Telegram é sempre avançado, mesmo se a avaliação falhar (o usuário recebe um aviso ⚠️), evitando loops de reprocessamento.
- Mensagens de outros chats são ignoradas (exceto `/start` e `/id`).

### Stack

- Kotlin 2.4, AGP 9.5 (Kotlin embutido), Gradle 9.6, JDK 17
- minSdk 31 (Android 12), target/compileSdk 37
- Jetpack Compose + Material 3, Lifecycle ViewModel
- WorkManager, DataStore Preferences
- OkHttp + org.json, Kotlin Coroutines

### Build e testes

```bash
./gradlew assembleDebug          # gera o APK de debug
./gradlew installDebug           # instala no aparelho/emulador conectado
./gradlew testDebugUnitTest      # testes unitários
./gradlew lintDebug              # lint
```

Testes unitários (`app/src/test`): regras de horário, prompts/parsing, parsers dos provedores, configurações, estado e persistência do chat no app.

### Limitações e observações

- O token do bot, as chaves de IA e o histórico do chat no app são salvos **sem criptografia** no DataStore; o backup do app está desativado (`allowBackup=false`).
- O fluxo real ponta a ponta com Telegram/Gemini não foi testado no ambiente de desenvolvimento (rede bloqueava `api.telegram.org`); UI, serviço, WorkManager e permissões foram validados em emulador.
- Na **Google Play**, o tipo de serviço `specialUse` e o pedido direto de isenção de otimização de bateria exigem justificativa/revisão. Para distribuição por APK não há impedimento.
- Os textos estão fixos em português (sem `strings.xml` de i18n completo).
- O LiteRT-LM baixa Qwen3 0.6B (cerca de 328 MiB) do Hugging Face com SHA-256 fixado no app. O download requer internet; depois, o modelo é executado localmente priorizando a GPU, com fallback explícito para CPU, e os prompts não são enviados à nuvem. A licença do modelo é Apache 2.0.
- A disponibilidade e os limites dependem do provedor. Groq Cloud tem cotas gratuitas que podem mudar ou ser atingidas; xAI Grok e transcrição de áudio podem gerar cobrança. Confira limites e preços antes de usar.
- Áudios: limite de 2 minutos (e < 20 MB, limite do `getFile` do Telegram); consomem mais cota que texto; o feedback de pronúncia é uma estimativa da IA, não uma avaliação fonética precisa.

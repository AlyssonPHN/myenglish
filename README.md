# MyEnglish — English Tutor via Telegram + Gemini/Grok

🇺🇸 [English](#-english) ·  🇧🇷 [Português](#-português)

---
## 🇺🇸 English

### What it is

**MyEnglish** is a native Android app (Kotlin + Jetpack Compose, **MVI** architecture) that acts as a personal English tutor, with a choice of **Gemini (Google)**, **Grok (xAI)** or **Groq Cloud**:

1. At configurable intervals, the app generates an English question with the selected AI provider and sends it to you on **Telegram**.
2. You reply directly in the Telegram chat — **by text or voice message** 🎙️.
3. The app picks up your reply (via *long polling*), asks the selected AI to correct/evaluate it, and sends back **a corrected version + feedback in Portuguese + a score (0–10)**, together with the **next question**. Voice replies are transcribed; pronunciation assessment is available with Gemini.

Each user configures their Telegram credentials and an API key for the selected AI provider. Groq Cloud offers a free tier subject to limits and change; xAI/Grok usage may incur charges.

### Features

- **In-app "How to use" guide**: opens automatically on first launch and can be reopened from the **Ajuda** (help) button (step-by-step setup, commands, schedule rules, what each button does, troubleshooting and privacy).
- **Next-step hint** on the "Tutor" card that follows setup progress (Step 1 of 4 … "All set!"), plus shortcuts to open @BotFather and AI Studio and helper text under each field.
- Questions adapted to the learner's level (A1–C2).
- **AI provider**: choose Gemini, Grok (xAI) or Groq Cloud; each provider keeps its own key and model.
- **Voice answers**: send a voice message (up to 2 min). Gemini analyzes audio directly and can provide approximate pronunciation tips. Grok transcribes the audio through xAI's speech API and evaluates the transcript; it does not assess pronunciation.
- Groq Cloud transcribes audio with Whisper Large V3 Turbo and evaluates the transcript; it does not assess pronunciation.
- **Available models**: enter the key and tap **Buscar modelos disponíveis** (Fetch available models) to load models compatible with the selected provider. A listed model may still be temporarily unavailable or require credits.
- Configurable interval between questions (minimum 15 min, default 60 min).
- Configurable active hours (default 8:00–22:00; windows crossing midnight are supported; start = end means "always active").
- No new question while you are chatting (the interval counts from the last activity).
- Automatic Chat ID detection (**Detectar** button).
- **Testar conexão** (test connection) button: validates the bot token and Gemini key and sends a test message.
- **Enviar pergunta agora** (send question now) button.
- Restarts automatically after device reboot or app update.
- Telegram chat commands:

| Command | Action |
|---------|--------|
| `/start`, `/id` | Replies with that chat's Chat ID |
| `/next` | Sends a new question |
| `/help` | Shows help |
| any text | Evaluated as the answer to the pending question |
| voice message / audio | Gemini: correction + approximate pronunciation tips; Grok: transcription and text correction |

### Setup (end user)

1. In Telegram, open **@BotFather**, send `/newbot` and copy the bot **token**.
2. Open the chat with your bot and send `/start`.
3. In the app, paste the token and tap **Detectar** to fill in the Chat ID.
4. In **Inteligência artificial**, choose Gemini, Grok (xAI) or Groq Cloud, create a key at <https://aistudio.google.com/apikey>, <https://console.x.ai/team/default/api-keys> or <https://console.groq.com/keys>, paste it and tap **Buscar modelos disponíveis**. Groq Cloud's free quota is limited; xAI's API may be paid.
5. Choose level, interval and active hours → **Salvar** (save) → **Testar conexão** (test).
6. Turn the tutor switch on. Grant the notification permission and, ideally, disable battery optimization for the app (button at the bottom of the screen).

> **Why does each user need their own bot?** The Telegram Bot API allows only one `getUpdates` consumer per bot. Multiple devices polling the same bot get **409 Conflict** errors and messages are lost. A shared bot would require a server with a webhook.

### Architecture

```
UI (Compose) ──Intent──▶ SettingsViewModel (MVI) ──▶ TutorController
     ▲                         │                          │
     └──── State / Effect ─────┘                          ▼
                                     TutorService (Foreground) / QuestionWorker (WorkManager)
                                                          │
                                                     TutorEngine
                                              ┌───────────┼───────────┐
                                         TelegramApi   GeminiApi / GrokApi   Repositories (DataStore)
```

**Layers and packages** (`app/src/main/java/com/example/myenglish/`):

| Package | Responsibility |
|---------|----------------|
| `ui/mvi` | Base `MviViewModel`: `state` (StateFlow), `effects` (Channel → Flow), `setState`, `sendEffect` |
| `ui/settings` | MVI contract (`SettingsState`, `SettingsIntent`, `SettingsEffect`), pure reducer, ViewModel and Compose screen |
| `ui/guide` | `GuideScreen` (usage guide), shown through `SettingsState.showGuide` |
| `domain` | `TutorEngine` (core logic), `TutorPrompts` (prompts and Gemini JSON parsing), `TutorSchedule` (time rules), `TutorController` interface |
| `data/telegram` | Bot API client: `getMe`, `deleteWebhook`, `getUpdates`, `sendMessage` (splits texts > 4000 chars) |
| `data/gemini`, `data/grok`, `data/groqcloud` | Gemini, xAI Grok and Groq Cloud clients (`chat/completions`, `models`, speech transcription) |
| `data/settings`, `data/state` | DataStore persistence: user settings and tutor state (Telegram offset, pending question, recent history, last error) |
| `service` | `TutorService` (Foreground Service) and `BootReceiver` |
| `worker` | `QuestionWorker` + `TutorScheduler` (periodic WorkManager) |
| `di` | `AppContainer` (manual DI) and `DefaultTutorController` |

**MVI flow:**
- The screen emits `SettingsIntent`s (field edit, save, toggle, detect, test…).
- Form edits go through a **pure reducer** (`SettingsReducer`) with no side effects.
- Async actions run in the ViewModel with a busy indicator; results become a new `SettingsState` or a `SettingsEffect` (snackbar, permission request, open battery settings).

**Background execution (reliability):**
- **Foreground Service** (type `specialUse`, persistent notification): long-polling loop (`getUpdates` with a 25 s timeout) + scheduled-question check. Near real-time replies. On errors it backs off exponentially from 5 s up to 5 min.
- **WorkManager** (periodic, ≥ 15 min, requires network): safety net if the system kills the service — tries to restart it, processes pending replies and sends the scheduled question. Doze-friendly.
- **BootReceiver**: reschedules everything after `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`.
- `TutorEngine` uses two `Mutex`es: one ensures a single `getUpdates` at a time; the other serializes question sending and answer evaluation.
- The Telegram offset always advances, even if evaluation fails (the user gets a ⚠️ warning), avoiding reprocessing loops.
- Messages from other chats are ignored (except `/start` and `/id`).

### Stack

- Kotlin 2.2, AGP 9.5 (built-in Kotlin), Gradle 9.6, JDK 17
- minSdk 31 (Android 12), target/compileSdk 37
- Jetpack Compose + Material 3, Lifecycle ViewModel
- WorkManager, DataStore Preferences
- OkHttp + org.json, Kotlin Coroutines

### Build and tests

```bash
./gradlew assembleDebug          # build debug APK
./gradlew installDebug           # install on connected device/emulator
./gradlew testDebugUnitTest      # unit tests
./gradlew lintDebug              # lint
```

Unit tests (`app/src/test`): time rules, prompt/parsing, Telegram/Gemini/Grok parsers and `SettingsViewModel` (with a fake controller).

### Limitations and notes

- Keys (bot token and Gemini/xAI keys) are stored **unencrypted** in DataStore; app backup is disabled (`allowBackup=false`).
- The real end-to-end Telegram/Gemini flow was not tested in the development environment (network blocked `api.telegram.org`); UI, service, WorkManager and permissions were verified on an emulator.
- On **Google Play**, the `specialUse` service type and the direct battery-optimization exemption request require justification/review. There is no such restriction for APK sideloading.
- UI texts are hardcoded in Portuguese (no full i18n `strings.xml`).
- Availability and limits depend on the provider. Groq Cloud's free quota may change or be reached; xAI Grok and speech transcription may incur charges. Check limits and pricing before use.
- Audio: 2-minute limit (and < 20 MB, Telegram's `getFile` limit); uses more quota than text; pronunciation feedback is an AI estimate, not a precise phonetic assessment.

---

## 🇧🇷 Português

### O que é

**MyEnglish** é um app Android nativo (Kotlin + Jetpack Compose, arquitetura **MVI**) que funciona como um tutor de inglês pessoal, com opção de IA **Gemini (Google)**, **Grok (xAI)** ou **Groq Cloud**:

1. Em intervalos configuráveis, o app gera uma pergunta em inglês com o provedor escolhido e a envia para você no **Telegram**.
2. Você responde no próprio chat do Telegram — **por texto ou por mensagem de voz** 🎙️.
3. O app capta a resposta (via *long polling*), pede à IA escolhida para corrigir/avaliar e devolve **versão corrigida + feedback em português + nota (0–10)**, já com a **próxima pergunta**. Em respostas por áudio, também envia a transcrição; a avaliação de pronúncia está disponível com Gemini.

Cada usuário configura suas credenciais do Telegram e a chave do provedor de IA escolhido. Groq Cloud oferece um nível gratuito sujeito a limites e alterações; Grok (xAI) pode gerar cobrança.

### Funcionalidades

- **Guia "Como usar"** dentro do app: abre automaticamente no primeiro acesso e pode ser reaberto pelo botão **Ajuda** (passo a passo, comandos, regras de horário, função de cada botão, problemas comuns e privacidade).
- **Dica de próximo passo** no cartão "Tutor", que acompanha o progresso da configuração (Passo 1 de 4 … "Tudo certo!"), além de atalhos para abrir o @BotFather e o AI Studio e textos de ajuda em cada campo.
- Perguntas adaptadas ao nível (A1–C2).
- **Provedor de IA**: escolha Gemini, Grok (xAI) ou Groq Cloud; cada um mantém sua própria chave e modelo.
- **Respostas por áudio**: mande uma mensagem de voz (até 2 min). Com Gemini, o áudio é analisado diretamente e pode receber dicas aproximadas de pronúncia. Com Grok, o áudio é transcrito pela API de voz da xAI e a transcrição é corrigida; pronúncia não é avaliada.
- Com Groq Cloud, áudios são transcritos pelo Whisper Large V3 Turbo e o texto é corrigido; não há avaliação de pronúncia.
- **Modelos disponíveis**: preencha a chave e toque em **Buscar modelos disponíveis** para consultar modelos compatíveis com o provedor. Um modelo listado ainda pode ficar temporariamente indisponível ou exigir créditos.
- Intervalo entre perguntas configurável (mínimo de 15 min, padrão 60 min).
- Horário ativo configurável (padrão 8h–22h; suporta janelas que atravessam a meia-noite; início = fim significa "sempre ativo").
- Não envia pergunta nova enquanto você está conversando (o intervalo conta a partir da última atividade).
- Detecção automática do Chat ID (botão **Detectar**).
- Botão **Testar conexão** (valida token do bot, chave do Gemini e envia mensagem de teste).
- Botão **Enviar pergunta agora**.
- Reinicia sozinho após reboot do aparelho ou atualização do app.
- Comandos no chat do Telegram:

| Comando | Ação |
|---------|------|
| `/start`, `/id` | Responde com o Chat ID daquele chat |
| `/next` | Envia uma nova pergunta |
| `/help` | Mostra a ajuda |
| qualquer texto | É avaliado como resposta à pergunta pendente |
| mensagem de voz / áudio | Gemini: correção + dicas aproximadas de pronúncia; Grok: transcrição e correção do texto |

### Como configurar (usuário final)

1. No Telegram, abra o **@BotFather**, envie `/newbot` e copie o **token** do bot.
2. Abra o chat com o seu bot e envie `/start`.
3. No app, cole o token e toque em **Detectar** para preencher o Chat ID.
4. Na seção **Inteligência artificial**, escolha Gemini, Grok (xAI) ou Groq Cloud. Crie a chave em <https://aistudio.google.com/apikey>, <https://console.x.ai/team/default/api-keys> ou <https://console.groq.com/keys>, cole a chave e toque em **Buscar modelos disponíveis**. Groq Cloud tem cotas gratuitas sujeitas a limites; a API xAI pode ser paga.
5. Escolha nível, intervalo e horário ativo → **Salvar** → **Testar conexão**.
6. Ative o tutor no switch. Aceite a permissão de notificação e, de preferência, desative a otimização de bateria para o app (botão no fim da tela).

> **Por que cada usuário precisa do próprio bot?** A Bot API do Telegram só permite um consumidor de `getUpdates` por bot. Vários aparelhos fazendo polling no mesmo bot geram erro **409 Conflict** e mensagens se perdem. Um bot compartilhado exigiria um servidor com webhook.

### Arquitetura

```
UI (Compose) ──Intent──▶ SettingsViewModel (MVI) ──▶ TutorController
     ▲                         │                          │
     └──── State / Effect ─────┘                          ▼
                                     TutorService (Foreground) / QuestionWorker (WorkManager)
                                                          │
                                                     TutorEngine
                                              ┌───────────┼───────────┐
                                         TelegramApi   GeminiApi / GrokApi   Repositórios (DataStore)
```

**Camadas e pacotes** (`app/src/main/java/com/example/myenglish/`):

| Pacote | Responsabilidade |
|--------|------------------|
| `ui/mvi` | `MviViewModel` base: `state` (StateFlow), `effects` (Channel → Flow), `setState`, `sendEffect` |
| `ui/settings` | Contrato MVI (`SettingsState`, `SettingsIntent`, `SettingsEffect`), reducer puro, ViewModel e tela Compose |
| `ui/guide` | Tela `GuideScreen` (guia de uso), exibida via `SettingsState.showGuide` |
| `domain` | `TutorEngine` (lógica central), `TutorPrompts` (prompts e parsing do JSON do Gemini), `TutorSchedule` (regras de horário), interface `TutorController` |
| `data/telegram` | Cliente da Bot API: `getMe`, `deleteWebhook`, `getUpdates`, `sendMessage` (quebra textos > 4000 caracteres) |
| `data/gemini`, `data/grok`, `data/groqcloud` | Clientes Gemini, xAI Grok e Groq Cloud (`chat/completions`, `models`, transcrição de áudio) |
| `data/settings`, `data/state` | Persistência com DataStore: configurações do usuário e estado do tutor (offset do Telegram, pergunta pendente, histórico recente, último erro) |
| `service` | `TutorService` (Foreground Service) e `BootReceiver` |
| `worker` | `QuestionWorker` + `TutorScheduler` (WorkManager periódico) |
| `di` | `AppContainer` (injeção manual) e `DefaultTutorController` |

**Fluxo MVI:**
- A tela emite `SettingsIntent` (edição de campo, salvar, ativar, detectar, testar…).
- Edições de formulário passam por um **reducer puro** (`SettingsReducer`), sem efeitos colaterais.
- Ações assíncronas rodam no ViewModel com indicador de ocupado; resultados viram novo `SettingsState` ou `SettingsEffect` (snackbar, pedir permissão, abrir configurações de bateria).

**Execução em segundo plano (confiabilidade):**
- **Foreground Service** (tipo `specialUse`, notificação persistente): loop de long polling (`getUpdates` com timeout de 25 s) + verificação de pergunta agendada. Responde quase em tempo real. Em caso de erro faz *backoff* exponencial de 5 s até 5 min.
- **WorkManager** (periódico, ≥ 15 min, exige rede): rede de segurança caso o sistema mate o serviço — tenta reiniciá-lo, processa respostas pendentes e envia a pergunta agendada. Resistente ao Doze.
- **BootReceiver**: reagenda tudo após `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`.
- `TutorEngine` usa dois `Mutex`: um garante um único `getUpdates` por vez; outro serializa envio de perguntas e avaliação de respostas.
- O offset do Telegram é sempre avançado, mesmo se a avaliação falhar (o usuário recebe um aviso ⚠️), evitando loops de reprocessamento.
- Mensagens de outros chats são ignoradas (exceto `/start` e `/id`).

### Stack

- Kotlin 2.2, AGP 9.5 (Kotlin embutido), Gradle 9.6, JDK 17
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

Testes unitários (`app/src/test`): regras de horário, prompts/parsing, parsers do Telegram/Gemini/Grok e o `SettingsViewModel` (com controller fake).

### Limitações e observações

- As chaves (token do bot e chaves Gemini/xAI) são salvas **sem criptografia** no DataStore; o backup do app está desativado (`allowBackup=false`).
- O fluxo real ponta a ponta com Telegram/Gemini não foi testado no ambiente de desenvolvimento (rede bloqueava `api.telegram.org`); UI, serviço, WorkManager e permissões foram validados em emulador.
- Na **Google Play**, o tipo de serviço `specialUse` e o pedido direto de isenção de otimização de bateria exigem justificativa/revisão. Para distribuição por APK não há impedimento.
- Os textos estão fixos em português (sem `strings.xml` de i18n completo).
- A disponibilidade e os limites dependem do provedor. Groq Cloud tem cotas gratuitas que podem mudar ou ser atingidas; xAI Grok e transcrição de áudio podem gerar cobrança. Confira limites e preços antes de usar.
- Áudios: limite de 2 minutos (e < 20 MB, limite do `getFile` do Telegram); consomem mais cota que texto; o feedback de pronúncia é uma estimativa da IA, não uma avaliação fonética precisa.

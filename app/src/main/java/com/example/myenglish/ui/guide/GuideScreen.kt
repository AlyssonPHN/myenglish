package com.example.myenglish.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.myenglish.ui.theme.MyEnglishTheme

const val BOT_FATHER_URL = "https://t.me/BotFather"
const val GEMINI_KEY_URL = "https://aistudio.google.com/apikey"
const val GROK_KEY_URL = "https://console.x.ai/team/default/api-keys"
const val GROQ_CLOUD_KEY_URL = "https://console.groq.com/keys"

/** Stateless "how to use" guide. Shown on first launch and from the "Ajuda" button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(firstLaunch: Boolean, onClose: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Como usar o MyEnglish") },
                actions = { if (!firstLaunch) TextButton(onClick = onClose) { Text("Fechar") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GuideSection("📚 O que é") {
                Paragraph(
                    "O MyEnglish é seu tutor de inglês no app e, opcionalmente, no Telegram. Você responde em inglês " +
                        "e recebe a sua frase corrigida, " +
                        "uma explicação em português, uma nota de 0 a 10 e a próxima pergunta."
                )
                Paragraph(
                    "Você pode escolher Gemini (Google), Grok (xAI), Groq Cloud ou LiteRT-LM local. Os provedores em nuvem " +
                        "usam API key e têm limites de uso; LiteRT-LM baixa Qwen3 0.6B pelo app e processa os prompts localmente."
                )
            }

            GuideSection("💬 Conversar no app") {
                Paragraph("No menu de opções no canto superior do chat, abra Configurações. Escolha um provedor em nuvem e informe a API key/modelo, ou selecione LiteRT-LM e baixe o modelo recomendado (328 MiB; cerca de 2 GB de memória livre). Toque em Salvar e volte ao chat.")
                Bullet("Escreva em inglês ou toque em Nova pergunta. O tutor mostra a correção e a próxima pergunta.")
                Bullet("O histórico do app fica neste aparelho e é independente do Telegram. O chat do app aceita texto; áudios continuam disponíveis no Telegram.")
                Bullet("Perguntas automáticas e o serviço em segundo plano são exclusivos do Telegram.")
            }

            GuideSection("🚀 Primeiros passos (uma vez só)") {
                Paragraph("Abra Configurações pelo menu no canto superior do chat. Os passos abaixo configuram o Telegram, que é opcional para conversar no próprio app.")
                Step(1, buildAnnotatedString {
                    append("No Telegram, abra o ")
                    link("@BotFather", BOT_FATHER_URL)
                    append(", envie ")
                    code("/newbot")
                    append(", escolha um nome e copie o token que ele devolver (algo como ")
                    code("123456:ABC-xyz…")
                    append(").")
                })
                Step(2, buildAnnotatedString {
                    append("Abra o chat com o bot que você criou e envie ")
                    code("/start")
                    append(".")
                })
                Step(3, buildAnnotatedString {
                    append("Aqui no app, cole o token em \"Token do bot\" e toque em ")
                    bold("Detectar")
                    append(" para preencher o seu Chat ID automaticamente.")
                })
                Step(4, buildAnnotatedString {
                    append("Na seção de IA, escolha um provedor em nuvem e crie uma API key, ou escolha LiteRT-LM e baixe o Qwen3 0.6B pelo app (328 MiB; Wi-Fi recomendado). Para Gemini, crie a chave em ")
                    link("aistudio.google.com/apikey", GEMINI_KEY_URL)
                    append("; para Grok, crie a chave da xAI em ")
                    link("console.x.ai", GROK_KEY_URL)
                    append("; para Groq Cloud, crie uma chave em ")
                    link("console.groq.com/keys", GROQ_CLOUD_KEY_URL)
                    append(". Grok pode cobrar pelo uso; a cota do Groq Cloud depende dos limites atuais da conta.")
                })
                Step(5, buildAnnotatedString {
                    append("Escolha seu nível de inglês, de quanto em quanto tempo quer perguntas e o horário. Toque em ")
                    bold("Salvar")
                    append(" e depois em ")
                    bold("Testar conexão")
                    append(": você deve receber uma mensagem ✅ no Telegram.")
                })
                Step(6, buildAnnotatedString {
                    append("Ative o ")
                    bold("Tutor")
                    append(" no botão do topo. Permita as notificações e libere o app da otimização de bateria.")
                })
                Note(
                    "Por que eu preciso criar o meu próprio bot? O Telegram só deixa um aparelho por vez ler as " +
                        "mensagens de um bot. Se duas pessoas usarem o mesmo bot, as mensagens se perdem."
                )
            }

            GuideSection("💬 Usando no Telegram") {
                Paragraph("Basta responder em inglês à última pergunta, digitando ou gravando um áudio. Você também pode mandar qualquer frase em inglês para correção.")
                Command("/next", "pede uma nova pergunta na hora")
                Command("/help", "mostra os comandos")
                Command("/id", "mostra o seu Chat ID")
                Command("/start", "mensagem de boas-vindas com o seu Chat ID")
                Paragraph("Cada correção traz a frase corrigida, o que estava errado (em português), uma nota e a próxima pergunta.")
            }

            GuideSection("🎙️ Respondendo por áudio") {
                Bullet("Segure o microfone no chat do bot e fale a sua resposta em inglês (até 2 minutos).")
                Bullet("Com Gemini, você recebe transcrição, correção, explicação e dicas aproximadas de pronúncia.")
                Bullet("Com Grok, o áudio é transcrito pela API de voz da xAI e o texto é corrigido; pronúncia não é avaliada.")
                Bullet("Com Groq Cloud, o áudio é transcrito com Whisper e o texto é corrigido; pronúncia não é avaliada.")
                Bullet("LiteRT-LM local aceita texto; para responder por áudio no Telegram, selecione um provedor em nuvem.")
                Bullet("O uso das APIs pode consumir créditos ou gerar cobrança; confira os preços e limites do provedor escolhido.")
            }

            GuideSection("⏰ Quando as perguntas chegam no Telegram") {
                Bullet("Uma pergunta nova é enviada quando você fica sem conversar com o tutor pelo tempo definido em \"Intervalo\" (mínimo de 15 minutos).")
                Bullet("Perguntas automáticas só chegam entre a hora de início e a de fim. Se início e fim forem iguais, o tutor fica ativo o dia todo.")
                Bullet("Suas respostas são corrigidas a qualquer hora, mesmo fora desse horário.")
                Bullet("Enquanto você está conversando, o tutor não manda perguntas extras.")
            }

            GuideSection("📱 O que cada botão faz") {
                Bullet("Menu de opções no chat: abre as configurações ou este guia.")
                Bullet("Tutor nas configurações: liga ou pausa o tutor do Telegram. Ligado, aparece uma notificação fixa e o app continua funcionando em segundo plano, mesmo depois de reiniciar o celular.")
                Bullet("Enviar pergunta agora: manda uma pergunta imediatamente no Telegram.")
                Bullet("Detectar: descobre o seu Chat ID (envie /start ao bot antes).")
                Bullet("Salvar: grava as configurações.")
                Bullet("Testar conexão: verifica a chave de IA; se o Telegram estiver configurado, verifica também o bot e envia uma mensagem de teste.")
                Bullet("Liberar otimização de bateria: evita que o Android pause o tutor. Recomendado.")
                Bullet("Modelo na nuvem: toque em \"Buscar modelos de...\" para carregar os que sua API key pode usar. Para LiteRT-LM, baixe o Qwen3 0.6B pelo app; a execução precisa de cerca de 2 GB de memória livre. Se um modelo na nuvem responder com erro 503, tente outro da lista.")
            }

            GuideSection("🛠️ Problemas comuns") {
                Problem("Não recebo perguntas", "Confira se o tutor está ativado, se está dentro do horário ativo e se o app está liberado da otimização de bateria. Use \"Enviar pergunta agora\" para testar.")
                Problem("\"Detectar\" não encontra o Chat ID", "Envie /start para o seu bot no Telegram e toque em Detectar de novo.")
                Problem("Erro de token inválido (401)", "Copie o token do @BotFather de novo, completo.")
                Problem("Erro 409 / conflito", "O bot está sendo usado em outro aparelho ou serviço. Use um bot só seu.")
                Problem("Erro de limite ou créditos (429)", "O limite do provedor de IA foi atingido ou faltam créditos. Confira a conta do provedor e tente mais tarde.")
                Problem("O tutor parou sozinho", "Alguns celulares (Xiaomi, Samsung, Motorola…) fecham apps em segundo plano. Libere a otimização de bateria e permita o \"início automático\" nas configurações do aparelho.")
                Paragraph("O último erro do Telegram aparece no cartão \"Tutor no Telegram\" das configurações.")
            }

            GuideSection("🔒 Privacidade") {
                Paragraph(
                    "O token, o Chat ID, as API keys, o caminho do modelo e o histórico do chat no app ficam salvos neste aparelho, sem criptografia. " +
                        "Com LiteRT-LM, o arquivo do modelo é baixado do Hugging Face e fica no armazenamento privado do app; os prompts são processados localmente. " +
                        "Com um provedor em nuvem, os prompts são enviados a esse provedor; as conversas do Telegram também passam pelo Telegram."
                )
            }

            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text(if (firstLaunch) "Entendi, vamos configurar" else "Voltar")
            }
        }
    }
}

@Composable
private fun GuideSection(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Step(number: Int, text: AnnotatedString) {
    Row {
        Text("$number.", fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("•", modifier = Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Command(command: String, description: String) {
    Row {
        Text(
            command,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(72.dp),
        )
        Text(description, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Problem(title: String, solution: String) {
    Column {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        Text(solution, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Note(text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Text("ℹ️ $text", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
    }
}

private fun AnnotatedString.Builder.link(text: String, url: String) {
    withLink(
        LinkAnnotation.Url(
            url,
            TextLinkStyles(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)),
        )
    ) { append(text) }
}

private fun AnnotatedString.Builder.code(text: String) {
    // Word joiner after "/" stops line breaks inside commands such as "/start".
    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)) {
        append(text.replace("/", "/\u2060"))
    }
}

private fun AnnotatedString.Builder.bold(text: String) {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text) }
}

@Preview(showBackground = true)
@Composable
private fun GuideScreenPreview() {
    MyEnglishTheme { GuideScreen(firstLaunch = true, onClose = {}) }
}

package com.example.myenglish.data.litert

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class LocalModelDownloadProgress(val downloadedBytes: Long, val totalBytes: Long) {
    val fraction: Float
        get() = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes else 0f
}

class LocalLiteRtModel(context: Context) {
    private val modelsDirectory = File(context.applicationContext.filesDir, "litert-models")
    private val modelFile = File(modelsDirectory, MODEL_FILENAME)
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.MINUTES)
        .build()
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var enginePath: String? = null
    private var engineUsesGpu = false

    suspend fun download(onProgress: suspend (LocalModelDownloadProgress) -> Unit): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                check(modelsDirectory.exists() || modelsDirectory.mkdirs()) {
                    "Não foi possível criar o diretório para o modelo local."
                }
                check(modelsDirectory.usableSpace >= MODEL_SIZE_BYTES + REQUIRED_FREE_SPACE_BYTES) {
                    "Libere pelo menos 400 MB de armazenamento e tente baixar o modelo novamente."
                }

                val temporaryFile = File(modelsDirectory, "$MODEL_FILENAME.download")
                try {
                    onProgress(LocalModelDownloadProgress(0, MODEL_SIZE_BYTES))
                    val request = Request.Builder().url(MODEL_URL).build()
                    client.newCall(request).execute().use { response ->
                        check(response.isSuccessful) {
                            "Falha ao baixar o modelo (HTTP ${response.code}). Tente novamente."
                        }
                        val body = response.body
                            ?: throw IOException("O servidor não enviou o arquivo do modelo.")
                        check(body.contentLength() == MODEL_SIZE_BYTES) {
                            "O arquivo recebido tem tamanho inesperado. Tente novamente."
                        }

                        val digest = MessageDigest.getInstance("SHA-256")
                        var downloaded = 0L
                        body.byteStream().use { input ->
                            temporaryFile.outputStream().buffered().use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                var lastReported = 0L
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                    digest.update(buffer, 0, count)
                                    downloaded += count
                                    if (downloaded - lastReported >= PROGRESS_INTERVAL_BYTES) {
                                        onProgress(LocalModelDownloadProgress(downloaded, MODEL_SIZE_BYTES))
                                        lastReported = downloaded
                                    }
                                }
                            }
                        }
                        check(downloaded == MODEL_SIZE_BYTES) {
                            "O download foi interrompido antes de terminar. Tente novamente."
                        }
                        check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) } == MODEL_SHA256) {
                            "A verificação do modelo falhou. Apague o download e tente novamente."
                        }
                    }

                    currentCoroutineContext().ensureActive()
                    onProgress(LocalModelDownloadProgress(MODEL_SIZE_BYTES, MODEL_SIZE_BYTES))
                    check(modelFile.parentFile?.exists() == true) {
                        "O diretório do modelo local não está disponível."
                    }
                    engine?.close()
                    engine = null
                    enginePath = null
                    engineUsesGpu = false
                    Files.move(
                        temporaryFile.toPath(),
                        modelFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                    modelFile.absolutePath
                } finally {
                    temporaryFile.delete()
                }
            }
        }

    suspend fun generate(modelPath: String, prompt: String): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val model = File(modelPath)
            check(model.isFile && model.length() > 0L) {
                "O modelo LiteRT-LM não foi encontrado. Baixe o modelo local novamente."
            }
            val activeEngine = engineFor(model.absolutePath)
            activeEngine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(
                        "You are a helpful English tutor. Follow the user's instructions and return only the requested answer."
                    ),
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                ),
            ).use { conversation ->
                conversation.sendMessage(prompt).toString().trim()
            }.also { response ->
                check(response.isNotBlank()) { "O modelo LiteRT-LM retornou uma resposta vazia." }
            }
        }
    }

    suspend fun prepare(modelPath: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val model = File(modelPath)
            check(model.isFile && model.length() > 0L) {
                "O modelo LiteRT-LM não foi encontrado. Baixe o modelo local novamente."
            }
            engineFor(model.absolutePath)
            engineUsesGpu
        }
    }

    private fun engineFor(path: String): Engine {
        if (enginePath == path) return checkNotNull(engine)
        engine?.close()
        engine = null
        enginePath = null
        engineUsesGpu = false

        var gpuEngine: Engine? = null
        val gpuFailure = try {
            val created = Engine(EngineConfig(modelPath = path, backend = Backend.GPU()))
            gpuEngine = created
            created.initialize()
            engine = created
            enginePath = path
            engineUsesGpu = true
            return created
        } catch (error: Exception) {
            runCatching { gpuEngine?.close() }
            error
        }

        val cpuEngine = Engine(EngineConfig(modelPath = path, backend = Backend.CPU()))
        try {
            cpuEngine.initialize()
        } catch (cpuError: Exception) {
            runCatching { cpuEngine.close() }
            cpuError.addSuppressed(gpuFailure)
            throw IllegalStateException(
                "Não foi possível carregar o modelo LiteRT-LM com GPU nem com CPU. Confira a memória disponível e tente novamente.",
                cpuError,
            )
        }
        engine = cpuEngine
        enginePath = path
        return cpuEngine
    }

    companion object {
        const val MODEL_NAME = "Qwen3-0.6B"
        const val MODEL_DOWNLOAD_BYTES = 343_490_560L
        const val MODEL_SIZE_LABEL = "328 MiB"

        private const val MODEL_FILENAME = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        private const val MODEL_URL =
            "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/2670e142a0d16a1b685be6604e5b4f2b31a826d7/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        private const val MODEL_SHA256 = "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0"
        private const val MODEL_SIZE_BYTES = MODEL_DOWNLOAD_BYTES
        private const val REQUIRED_FREE_SPACE_BYTES = 64L * 1024 * 1024
        private const val PROGRESS_INTERVAL_BYTES = 512L * 1024
    }
}

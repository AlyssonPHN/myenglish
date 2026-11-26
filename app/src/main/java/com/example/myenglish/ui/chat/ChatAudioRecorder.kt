package com.example.myenglish.ui.chat

import android.content.Context
import android.media.MediaRecorder
import java.io.File

internal class ChatAudioRecorder(private val context: Context) {
    private val cacheDir = context.cacheDir
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun start() {
        check(recorder == null) { "Já existe uma gravação em andamento." }
        val file = File.createTempFile("chat-audio-", ".ogg", cacheDir)
        val activeRecorder = MediaRecorder(context)
        try {
            activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
            activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
            activeRecorder.setAudioSamplingRate(16_000)
            activeRecorder.setAudioEncodingBitRate(32_000)
            activeRecorder.setOutputFile(file.absolutePath)
            activeRecorder.prepare()
            activeRecorder.start()
            outputFile = file
            recorder = activeRecorder
        } catch (e: Exception) {
            activeRecorder.release()
            file.delete()
            throw e
        }
    }

    fun stop(): ByteArray {
        val activeRecorder = checkNotNull(recorder) { "Não há gravação em andamento." }
        val file = checkNotNull(outputFile)
        recorder = null
        outputFile = null
        try {
            activeRecorder.stop()
            return file.readBytes()
        } finally {
            activeRecorder.release()
            file.delete()
        }
    }

    fun cancel() {
        recorder?.release()
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

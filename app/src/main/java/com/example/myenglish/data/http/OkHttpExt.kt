package com.example.myenglish.data.http

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class HttpResult(val code: Int, val body: String)

class HttpBytesResult(val code: Int, val bytes: ByteArray)

/** Executes the request asynchronously; cancelling the coroutine cancels the HTTP call. */
suspend fun OkHttpClient.call(request: Request): HttpResult =
    execute(request) { HttpResult(it.code, it.body?.string().orEmpty()) }

/** Like [call], but returns the raw body bytes (used for file downloads). */
suspend fun OkHttpClient.callBytes(request: Request): HttpBytesResult =
    execute(request) { HttpBytesResult(it.code, it.body?.bytes() ?: ByteArray(0)) }

private suspend fun <T> OkHttpClient.execute(request: Request, read: (Response) -> T): T =
    suspendCancellableCoroutine { cont ->
        val call = newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use(read)
                } catch (e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                    return
                }
                if (cont.isActive) cont.resume(result)
            }
        })
    }

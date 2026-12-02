package com.stastyle.chatgptwatch

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Outcome of one webhook call, already reduced to what the screen has to say about it. */
sealed interface WebhookResult {
    /** The phone answered 2xx: the Touchless automation ran. */
    data object Ok : WebhookResult

    /** The phone answered, but not with 2xx (e.g. it refused the call as a possible loop). */
    data class Rejected(val code: Int) : WebhookResult

    /** Timeout, no route, DNS or TLS failure: the phone was not reached. */
    data class Unreachable(val cause: IOException) : WebhookResult

    /** The build carries no usable webhook URL (BuildConfig.WEBHOOK_URL empty or malformed). */
    data object NotConfigured : WebhookResult
}

/**
 * Posts `{"action":"<action>"}` to the Touchless webhook.
 *
 * Fire-and-forget by design: the relay answers only when the phone automation has finished (12 s
 * was measured on the first run), so the caller is told twice: [Listener.onSent] as soon as the
 * request body has left the watch (the automation is now running on the phone), then
 * [Listener.onResult] when the relay answers or the call fails. Reaching the phone has a 5 s
 * budget; the answer may take up to [RESPONSE_SECONDS].
 *
 * One shared [OkHttpClient]; no interceptors and no logging, because the URL carries a secret.
 * Callbacks arrive on OkHttp's threads.
 */
object WebhookClient {
    const val ACTION_START = "start"
    const val ACTION_STOP = "stop"

    private const val CONNECT_SECONDS = 5L
    private const val RESPONSE_SECONDS = 30L
    private val JSON = "application/json; charset=utf-8".toMediaType()

    interface Listener {
        fun onSent()
        fun onResult(result: WebhookResult)
    }

    /** Request tag: the [EventListener] below finds the listener of a call through it. */
    private class Tag(val listener: Listener)

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(RESPONSE_SECONDS, TimeUnit.SECONDS)
            .callTimeout(RESPONSE_SECONDS + CONNECT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .eventListenerFactory { call ->
                object : EventListener() {
                    override fun requestBodyEnd(call: Call, byteCount: Long) {
                        call.request().tag(Tag::class.java)?.listener?.onSent()
                    }
                }
            }
            .build()
    }

    /** Returns the in-flight call (cancel it to stop caring), or null when nothing was sent. */
    fun send(action: String, listener: Listener, url: String = BuildConfig.WEBHOOK_URL): Call? {
        if (url.isBlank()) {
            listener.onResult(WebhookResult.NotConfigured)
            return null
        }
        val request = try {
            Request.Builder()
                .url(url)
                .post("""{"action":"$action"}""".toRequestBody(JSON))
                .header("Content-Type", "application/json")
                .tag(Tag::class.java, Tag(listener))
                .build()
        } catch (e: IllegalArgumentException) {
            listener.onResult(WebhookResult.NotConfigured)
            return null
        }
        val call = client.newCall(request)
        call.enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    listener.onResult(if (it.isSuccessful) WebhookResult.Ok else WebhookResult.Rejected(it.code))
                }
            }

            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) listener.onResult(WebhookResult.Unreachable(e))
            }
        })
        return call
    }
}

package com.stastyle.chatgptwatch

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Outcome of one webhook call, already reduced to what the screen has to say about it. */
sealed interface WebhookResult {
    /** The phone answered 2xx: the Touchless automation is running. */
    data object Ok : WebhookResult

    /** The phone answered, but not with 2xx. */
    data class Rejected(val code: Int) : WebhookResult

    /** Timeout, no route, DNS or TLS failure: the phone was not reached within the budget. */
    data class Unreachable(val cause: IOException) : WebhookResult

    /** The build carries no usable webhook URL (BuildConfig.WEBHOOK_URL empty or malformed). */
    data object NotConfigured : WebhookResult
}

/**
 * Posts `{"action":"<action>"}` to the Touchless webhook.
 *
 * One shared [OkHttpClient]; no interceptors and no logging, because the URL carries a secret.
 * The whole call has a 5-second budget: a watch that cannot reach the phone must say so fast,
 * not hang on the wrist.
 */
object WebhookClient {
    const val ACTION_START = "start"
    const val ACTION_STOP = "stop"

    private const val TIMEOUT_SECONDS = 5L
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun send(action: String, url: String = BuildConfig.WEBHOOK_URL): WebhookResult =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) return@withContext WebhookResult.NotConfigured
            val request = try {
                Request.Builder()
                    .url(url)
                    .post("""{"action":"$action"}""".toRequestBody(JSON))
                    .header("Content-Type", "application/json")
                    .build()
            } catch (e: IllegalArgumentException) {
                return@withContext WebhookResult.NotConfigured
            }
            try {
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) WebhookResult.Ok else WebhookResult.Rejected(response.code)
                }
            } catch (e: IOException) {
                WebhookResult.Unreachable(e)
            }
        }
}

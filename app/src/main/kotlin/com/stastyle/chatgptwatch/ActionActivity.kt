package com.stastyle.chatgptwatch

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.stastyle.chatgptwatch.ui.ActionScreen
import com.stastyle.chatgptwatch.ui.ActionState
import com.stastyle.chatgptwatch.ui.ChatGptWatchTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Call

/**
 * The whole app: open, buzz, post one action to the webhook, show the outcome, close.
 *
 * The relay answers only once the phone automation has finished (measured: ~12 s), so the screen
 * does not wait for it:
 * - request sent (the phone is running the automation): two ticks, "ChatGPT מקשיב", and the
 *   activity finishes itself after [CLOSE_DELAY_MS];
 * - a quick refusal or a transport failure before that: one long buzz, the reason in Hebrew
 *   and a "נסה שוב" chip; a refusal that arrives after the screen closed is only logged;
 * - a long press anywhere posts `stop` (the same thing [StopActivity] does from the launcher).
 *
 * State lives in the activity on purpose: there is nothing to survive, and a ViewModel would be
 * more code than the app.
 */
abstract class ActionActivity(private val initialAction: String) : ComponentActivity() {

    private lateinit var haptics: Haptics
    private var state by mutableStateOf<ActionState>(ActionState.Sending(initialAction))
    private var call: Call? = null
    private var closeJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        haptics = Haptics(this)
        setContent {
            ChatGptWatchTheme {
                ActionScreen(
                    state = state,
                    onRetry = { send(state.action) },
                    onLongPress = { send(WebhookClient.ACTION_STOP) },
                )
            }
        }
        // Only the first creation fires the action; a recreated activity must not post twice.
        if (savedInstanceState == null) send(resolve(initialAction))
    }

    /**
     * The one launcher entry is a toggle: a press while a session started by this watch is open
     * (less than [SESSION_MS] ago and not stopped since) sends `stop`; otherwise `start`. A second
     * press within [DEBOUNCE_MS] of a start is a double-press that registered twice: the phone
     * refuses it as a loop, so it is not sent at all. `stop` is always `stop`.
     */
    private fun resolve(action: String): String {
        if (action != WebhookClient.ACTION_START) return action
        val since = System.currentTimeMillis() - session.getLong(KEY_LAST_START, 0L)
        return when {
            since in 0 until DEBOUNCE_MS -> ACTION_DEBOUNCED
            since in DEBOUNCE_MS until SESSION_MS && session.getBoolean(KEY_ACTIVE, false) -> WebhookClient.ACTION_STOP
            else -> WebhookClient.ACTION_START
        }
    }

    private val session get() = getSharedPreferences(PREFS, MODE_PRIVATE)

    private fun send(action: String) {
        call?.cancel()
        closeJob?.cancel()
        haptics.tap()
        if (action == ACTION_DEBOUNCED) {
            Log.i(TAG, "start -> debounced (previous start < ${DEBOUNCE_MS / 1000} s ago)")
            haptics.success()
            state = ActionState.Done(WebhookClient.ACTION_START)
            closeJob = lifecycleScope.launch {
                delay(CLOSE_DELAY_MS)
                finishAndRemoveTask()
            }
            return
        }
        state = ActionState.Sending(action)
        val started = SystemClock.elapsedRealtime()
        // Session state is written when the request is attempted, not when it is answered: the
        // next press has to know what this one meant even if the relay never answers.
        session.edit().apply {
            if (action == WebhookClient.ACTION_START) putLong(KEY_LAST_START, System.currentTimeMillis())
            putBoolean(KEY_ACTIVE, action == WebhookClient.ACTION_START)
        }.apply()
        call = WebhookClient.send(action, object : WebhookClient.Listener {
            override fun onSent() {
                runOnUiThread {
                    if (state != ActionState.Sending(action)) return@runOnUiThread
                    Log.i(TAG, "$action -> sent in ${SystemClock.elapsedRealtime() - started} ms")
                    haptics.success()
                    state = ActionState.Done(action)
                    closeJob = lifecycleScope.launch {
                        delay(CLOSE_DELAY_MS)
                        finishAndRemoveTask()
                    }
                }
            }

            override fun onResult(result: WebhookResult) {
                runOnUiThread {
                    // Diagnostics for `adb logcat -s ChatGptWatch`; never the URL or its token.
                    Log.i(TAG, "$action -> ${summarize(result)} in ${SystemClock.elapsedRealtime() - started} ms")
                    if (result == WebhookResult.Ok || isFinishing || state.action != action) return@runOnUiThread
                    closeJob?.cancel()
                    haptics.failure()
                    state = ActionState.Failed(action, describe(result))
                }
            }
        })
    }

    private fun describe(result: WebhookResult): String = when (result) {
        is WebhookResult.Rejected -> getString(R.string.error_rejected, result.code)
        is WebhookResult.Unreachable -> getString(R.string.error_unreachable, result.cause.javaClass.simpleName)
        WebhookResult.NotConfigured -> getString(R.string.error_not_configured)
        WebhookResult.Ok -> ""
    }

    private fun summarize(result: WebhookResult): String = when (result) {
        WebhookResult.Ok -> "ok"
        is WebhookResult.Rejected -> "rejected, http ${result.code}"
        is WebhookResult.Unreachable -> "unreachable, ${result.cause.javaClass.simpleName}: ${result.cause.message}"
        WebhookResult.NotConfigured -> "not configured"
    }

    private companion object {
        const val TAG = "ChatGptWatch"
        const val CLOSE_DELAY_MS = 1_500L
        const val DEBOUNCE_MS = 5_000L
        const val SESSION_MS = 5 * 60_000L
        const val ACTION_DEBOUNCED = "debounced"
        const val PREFS = "chatgpt_watch"
        const val KEY_LAST_START = "last_start_ms"
        const val KEY_ACTIVE = "session_active"
    }
}

/** Launcher entry "ChatGPT מהשעון": toggles `start` / `stop` (see [resolve]). Map it to the Home double-press. */
class StartActivity : ActionActivity(WebhookClient.ACTION_START)

/** Launcher entry "סיום ChatGPT": posts `stop`. */
class StopActivity : ActionActivity(WebhookClient.ACTION_STOP)

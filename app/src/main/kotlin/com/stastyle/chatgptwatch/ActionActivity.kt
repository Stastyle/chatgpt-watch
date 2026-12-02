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
        if (savedInstanceState == null) send(initialAction)
    }

    private fun send(action: String) {
        call?.cancel()
        closeJob?.cancel()
        haptics.tap()
        state = ActionState.Sending(action)
        val started = SystemClock.elapsedRealtime()
        if (action == WebhookClient.ACTION_START && isDebounced()) {
            // The phone refuses a second start while the first run is open; a double-press that
            // registered twice must not even try. Report the run that is already going.
            Log.i(TAG, "$action -> debounced (previous start < ${DEBOUNCE_MS / 1000} s ago)")
            haptics.success()
            state = ActionState.Done(action)
            closeJob = lifecycleScope.launch {
                delay(CLOSE_DELAY_MS)
                finishAndRemoveTask()
            }
            return
        }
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

    /** True when a start left this watch less than [DEBOUNCE_MS] ago; records this one otherwise. */
    private fun isDebounced(): Boolean {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_START, 0L)
        if (now - last in 0 until DEBOUNCE_MS) return true
        prefs.edit().putLong(KEY_LAST_START, now).apply()
        return false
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
        const val PREFS = "chatgpt_watch"
        const val KEY_LAST_START = "last_start_ms"
    }
}

/** Launcher entry "ChatGPT מהשעון": posts `start`. Map this one to the Home double-press. */
class StartActivity : ActionActivity(WebhookClient.ACTION_START)

/** Launcher entry "סיום ChatGPT": posts `stop`. */
class StopActivity : ActionActivity(WebhookClient.ACTION_STOP)

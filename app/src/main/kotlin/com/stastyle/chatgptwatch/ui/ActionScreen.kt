package com.stastyle.chatgptwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.stastyle.chatgptwatch.R
import com.stastyle.chatgptwatch.WebhookClient

/** What the one screen shows. [action] is the webhook action the state is about. */
sealed interface ActionState {
    val action: String

    data class Sending(override val action: String) : ActionState
    data class Done(override val action: String) : ActionState
    data class Failed(override val action: String, val message: String) : ActionState
}

/**
 * The single screen: a ring while the request is out, a check when the phone confirmed, the
 * reason and a retry chip when it did not. Everything is centred inside 80 % of the width so no
 * line meets the round bezel. A long press anywhere is "stop".
 */
@Composable
fun ActionScreen(
    state: ActionState,
    onRetry: () -> Unit,
    onLongPress: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Face)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onLongPress() }) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (state) {
                is ActionState.Sending -> Sending(state)
                is ActionState.Done -> Done(state)
                is ActionState.Failed -> Failed(state, onRetry)
            }
        }
    }
}

@Composable
private fun Sending(state: ActionState.Sending) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
        CircularProgressIndicator(
            modifier = Modifier.fillMaxSize(),
            indicatorColor = Palette.Mint,
            trackColor = Palette.Track,
            strokeWidth = 4.dp,
        )
        Icon(
            painter = painterResource(if (state.isStop) R.drawable.ic_stop else R.drawable.ic_mic),
            contentDescription = null,
            tint = Palette.Text,
            modifier = Modifier.size(26.dp),
        )
    }
    Spacer(Modifier.height(14.dp))
    Title(stringResource(if (state.isStop) R.string.status_stopping else R.string.status_connecting))
}

@Composable
private fun Done(state: ActionState.Done) {
    Icon(
        painter = painterResource(R.drawable.ic_check),
        contentDescription = null,
        tint = Palette.Mint,
        modifier = Modifier.size(64.dp),
    )
    Spacer(Modifier.height(10.dp))
    Title(stringResource(if (state.isStop) R.string.status_stopped else R.string.status_listening))
}

@Composable
private fun Failed(state: ActionState.Failed, onRetry: () -> Unit) {
    Icon(
        painter = painterResource(R.drawable.ic_error),
        contentDescription = null,
        tint = Palette.Coral,
        modifier = Modifier.size(40.dp),
    )
    Spacer(Modifier.height(6.dp))
    Title(stringResource(if (state.isStop) R.string.status_stop_failed else R.string.status_failed))
    Text(
        text = state.message,
        style = MaterialTheme.typography.caption1,
        color = Palette.TextMuted,
        textAlign = TextAlign.Center,
        maxLines = 2,
    )
    Spacer(Modifier.height(10.dp))
    Chip(
        onClick = onRetry,
        label = { Text(stringResource(R.string.action_retry)) },
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = null,
                modifier = Modifier.size(ChipDefaults.IconSize),
            )
        },
        colors = ChipDefaults.primaryChipColors(backgroundColor = Palette.Mint, contentColor = Palette.MintInk),
    )
    if (!state.isStop) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.hint_long_press_stop),
            style = MaterialTheme.typography.caption2,
            color = Palette.TextMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.title2,
        color = Palette.Text,
        textAlign = TextAlign.Center,
        maxLines = 2,
    )
}

private val ActionState.isStop: Boolean get() = action == WebhookClient.ACTION_STOP

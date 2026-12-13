package com.rtvance.commission.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.AppContainer
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.domain.SpeakItem
import com.rtvance.commission.media.SpeakState

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as CommissionApp).container

/** The signed-in user's server has a voice model (user.tts_available); Grandpa's name and photo only show then. */
@Composable
fun rememberTtsAvailable(): Boolean {
    val user by appContainer().session.user.collectAsStateWithLifecycle()
    return user?.ttsAvailable == true
}

/**
 * The PWA's .tts-btn: 🔊 to start, ⏳ while the clip is being fetched, ⏹ while it plays (tap to stop).
 * [key] ties the button to what it reads, so only the button you pressed shows busy.
 */
@Composable
fun SpeakButton(
    key: String,
    items: () -> List<SpeakItem>,
    modifier: Modifier = Modifier,
    label: String? = null,
    playingLabel: String? = label,
    size: TextUnit = 18.sp,
    idleIcon: String = "🔊",
) {
    val speaker = appContainer().speaker
    val now by speaker.now.collectAsStateWithLifecycle()
    val st = now.of(key)
    val icon = when (st) { SpeakState.LOADING -> "⏳"; SpeakState.PLAYING -> "⏹"; SpeakState.IDLE -> idleIcon }
    val text = icon + (if (st == SpeakState.PLAYING) playingLabel else label)?.let { " $it" }.orEmpty()
    Text(
        text, fontSize = size,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = st != SpeakState.LOADING) { speaker.toggle(key, items()) }.padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

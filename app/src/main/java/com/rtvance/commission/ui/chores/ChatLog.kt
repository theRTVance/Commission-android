package com.rtvance.commission.ui.chores

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.R
import com.rtvance.commission.domain.ChatEntry
import com.rtvance.commission.domain.SpeakItem
import com.rtvance.commission.ui.common.SpeakButton
import com.rtvance.commission.ui.common.appContainer
import com.rtvance.commission.ui.theme.CommissionColors

/** The three shipped characters, so their pictures show at once and offline; any other picture is fetched from the server. */
internal fun bundledPicture(path: String?): Int? = when (path?.substringAfterLast('/')) {
    "grandpa.jpg" -> R.drawable.char_grandpa
    "timber-lakes.jpg" -> R.drawable.char_timber_lakes
    "catcha.jpg" -> R.drawable.char_catcha
    else -> null
}

/**
 * A review as the server lists it: one card per entry (picture, name, words, play button), in order.
 * [allKey] is the key of the "play all" button, so the card being read in that run is highlighted too.
 */
@Composable
fun ChatLogCards(uid: String, allKey: String, entries: List<ChatEntry>) {
    val speaker = appContainer().speaker
    val now by speaker.now.collectAsStateWithLifecycle()
    val env = LocalChoreImages.current
    val host = env?.apiBase?.removeSuffix("/")?.removeSuffix("/api").orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEachIndexed { i, e ->
            val single = "chat-$uid-$i"
            val active = (now.key == allKey && now.index == i && now.state != com.rtvance.commission.media.SpeakState.IDLE) ||
                now.of(single) != com.rtvance.commission.media.SpeakState.IDLE
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (active) CommissionColors.Accent.copy(alpha = .22f) else MaterialTheme.colorScheme.surface.copy(alpha = .5f))
                    .padding(14.dp),
                verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val pic: Any? = bundledPicture(e.image) ?: e.image?.let { if (it.startsWith("http")) it else host + it }
                if (pic != null && env != null) coil3.compose.AsyncImage(
                    model = pic, imageLoader = env.loader, contentDescription = e.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 520) 140.dp else 72.dp).clip(CircleShape),
                )
                Column(Modifier.weight(1f)) {
                    e.name?.let { Text(it, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = CommissionColors.Accent) }
                    Text(e.text, fontSize = 20.sp)
                }
                SpeakButton(single, { listOf(SpeakItem(e.text, e.audioUrl)) }, size = 28.sp, idleIcon = "🎤")
            }
        }
    }
}

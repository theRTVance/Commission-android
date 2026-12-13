package com.rtvance.commission.ui.predefined

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.rtvance.commission.domain.serverOrigin
import com.rtvance.commission.ui.chores.LocalChoreImages

/**
 * EmojiOrIcon: a predefined chore's "emoji" is either a real emoji or a path like /icons/vacuum.png served by the
 * server; paths are drawn as images, anything else as text.
 */
@Composable
fun EmojiOrIcon(emoji: String?, size: TextUnit, modifier: Modifier = Modifier) {
    val env = LocalChoreImages.current
    if (emoji != null && emoji.startsWith("/") && env != null) {
        val px = with(LocalDensity.current) { size.toDp() }
        AsyncImage(
            model = serverOrigin(env.apiBase) + emoji, contentDescription = null, imageLoader = env.loader,
            modifier = modifier.size(px), contentScale = ContentScale.Fit,
        )
    } else {
        Text(emoji?.takeIf { it.isNotBlank() && !it.startsWith("/") } ?: "⭐", fontSize = size, modifier = modifier)
    }
}

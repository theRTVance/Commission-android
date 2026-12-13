package com.rtvance.commission.ui.chores

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.ChoreImage

/**
 * ImageViewer.jsx: a row of thumbnails; tapping one opens a full-screen lightbox with Prev/Next, a
 * "n / total · type" caption, and (for parents) a Markup Image button.
 */
@Composable
fun PhotoGrid(
    images: List<ChoreImage>, apiBase: String, imageLoader: ImageLoader,
    onMarkup: ((ChoreImage) -> Unit)? = null,
) {
    var open by remember { mutableStateOf<Int?>(null) }
    val slots = groupBulkPairs(images)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(slots.size, key = { slots[it].first().id }) { i ->
            val slot = slots[i]
            val shown = rememberShownIndex(slot)
            RotatingImage(
                slot, shown, apiBase, imageLoader,
                Modifier.height(180.dp).widthIn(min = 140.dp, max = 260.dp).clip(RoundedCornerShape(8.dp))
                    // Open the lightbox on the picture showing right now.
                    .clickable { open = images.indexOfFirst { it.id == slot[shown].id } },
            )
        }
    }
    open?.let { start ->
        Lightbox(images, start.coerceIn(0, images.lastIndex), apiBase, imageLoader, onMarkup, onClose = { open = null })
    }
}

@Composable
private fun Lightbox(
    images: List<ChoreImage>, start: Int, apiBase: String, imageLoader: ImageLoader,
    onMarkup: ((ChoreImage) -> Unit)?, onClose: () -> Unit,
) {
    var i by remember { mutableStateOf(start) }
    val img = images[i]
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).clickable(onClick = onClose).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            AsyncImage(
                model = choreImageUrl(apiBase, img), imageLoader = imageLoader, contentDescription = img.imageType,
                contentScale = ContentScale.Fit,
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = false) {},
            )
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { i = (i - 1).coerceAtLeast(0) }, enabled = i > 0) { Text("← Prev") }
                Text("${i + 1} / ${images.size} · ${img.imageType}", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                OutlinedButton(onClick = { i = (i + 1).coerceAtMost(images.lastIndex) }, enabled = i < images.lastIndex) { Text("Next →") }
            }
            if (onMarkup != null) Button(onClick = { onMarkup(img); onClose() }, modifier = Modifier.padding(top = 8.dp)) { Text("✏️ Markup Image") }
            TextButton(onClick = onClose) { Text("✕ Close", color = Color.White.copy(alpha = 0.8f)) }
        }
    }
}

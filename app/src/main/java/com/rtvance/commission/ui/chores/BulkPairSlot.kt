package com.rtvance.commission.ui.chores

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.ChoreImage
import kotlinx.coroutines.delay

/** Bulk-created chores keep a zoomed `bulk_crop*` and a whole-photo `bulk_full*` reference; the PWA shows them in one slot. */
private fun ChoreImage.isBulkCrop() = originalFilename?.startsWith("bulk_crop") == true
private fun ChoreImage.isBulkFull() = originalFilename?.startsWith("bulk_full") == true

const val PAIR_SWITCH_MS = 3000L

/**
 * Groups [imgs] into display slots, keeping their order. A crop and a full image of the same chore share one slot
 * (crop first); anything else, including a chore with only one of the two, is a slot of one.
 */
fun groupBulkPairs(imgs: List<ChoreImage>): List<List<ChoreImage>> {
    val crop = imgs.firstOrNull { it.isBulkCrop() }
    val full = imgs.firstOrNull { it.isBulkFull() }
    if (crop == null || full == null) return imgs.map { listOf(it) }
    return buildList {
        for (img in imgs) when {
            img === crop -> add(listOf(crop, full))
            img === full -> {}
            else -> add(listOf(img))
        }
    }
}

/** Index in the slot that is on screen, advancing every [PAIR_SWITCH_MS] when the slot holds more than one picture. */
@Composable
fun rememberShownIndex(slot: List<ChoreImage>): Int {
    var shown by remember(slot.map { it.id }) { mutableIntStateOf(0) }
    if (slot.size > 1) LaunchedEffect(slot.map { it.id }) {
        while (true) { delay(PAIR_SWITCH_MS); shown = (shown + 1) % slot.size }
    }
    return shown.coerceIn(0, slot.lastIndex)
}

/** One thumbnail slot that alternates its pictures; [onShown] reports which picture is on screen for tap handling. */
@Composable
fun RotatingImage(
    slot: List<ChoreImage>, shown: Int, apiBase: String, imageLoader: ImageLoader,
    modifier: Modifier, contentScale: ContentScale = ContentScale.Crop,
) {
    val img = slot[shown]
    AsyncImage(
        model = choreImageUrl(apiBase, img), imageLoader = imageLoader,
        contentDescription = img.imageType, contentScale = contentScale, modifier = modifier,
    )
}

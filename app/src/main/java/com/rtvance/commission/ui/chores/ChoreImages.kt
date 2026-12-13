package com.rtvance.commission.ui.chores

import androidx.compose.runtime.staticCompositionLocalOf
import coil3.ImageLoader

/** Server base url + authed image loader, provided once at the root so list cards can show photos. */
class ChoreImageEnv(val apiBase: String, val loader: ImageLoader)

val LocalChoreImages = staticCompositionLocalOf<ChoreImageEnv?> { null }

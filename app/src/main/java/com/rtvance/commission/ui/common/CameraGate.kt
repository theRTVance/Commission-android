package com.rtvance.commission.ui.common

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

fun hasCameraPermission(context: android.content.Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * Take a photo with the system camera. The QR scanner made CAMERA a declared permission, and Android then refuses to open
 * the system camera until it is granted, so ask first. [onResult] gets false when the picture was cancelled or refused.
 */
@Composable
fun rememberCameraLauncher(onResult: (Boolean) -> Unit): (Uri) -> Unit {
    val context = LocalContext.current
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), onResult)
    var pending by remember { mutableStateOf<Uri?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val uri = pending
        pending = null
        if (uri != null) { if (granted) take.launch(uri) else onResult(false) }
    }
    return { uri ->
        if (hasCameraPermission(context)) take.launch(uri) else { pending = uri; ask.launch(Manifest.permission.CAMERA) }
    }
}

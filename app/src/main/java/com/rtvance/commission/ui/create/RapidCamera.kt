package com.rtvance.commission.ui.create

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.rtvance.commission.ui.common.hasCameraPermission
import java.io.File

/**
 * Full-screen camera that keeps shooting: every tap on the shutter saves one photo straight away (no check mark to
 * accept, no reopening the camera) until [max] is reached or the parent taps Done. [taken] is how many photos the form
 * already holds. Each finished shot is handed to [onShot] as a file the caller must delete once it has read it.
 */
@Composable
fun RapidCameraDialog(taken: Int, max: Int, onShot: (File) -> Unit, onDone: () -> Unit, cooldownMs: Long = 0L) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; refused = !it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    val startedWith = remember { taken }
    var shots by remember { mutableIntStateOf(0) }
    val count = startedWith + shots
    val full = count >= max
    // Kids: the shutter rests between shots so one tap is one photo.
    var cooling by remember { mutableStateOf(false) }
    LaunchedEffect(shots) { if (cooldownMs > 0 && shots > 0) { cooling = true; kotlinx.coroutines.delay(cooldownMs); cooling = false } }
    val haptic = LocalHapticFeedback.current
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            // Capture ~5 MP so zoomed shots keep detail; the app then shrinks to the 1568 px the AI reviewer reads.
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(android.util.Size(2592, 1944), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build(),
            )
            .build()
    }
    val view = remember { PreviewView(context) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    fun setZoom(r: Float) {
        val cam = camera ?: return
        val range = cam.cameraInfo.zoomState.value ?: return
        zoom = r.coerceIn(range.minZoomRatio, range.maxZoomRatio)
        cam.cameraControl.setZoomRatio(zoom)
    }

    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize().pointerInput(camera) { detectTransformGestures { _, _, pinch, _ -> if (pinch != 1f) setZoom(zoom * pinch) } }) {
                if (granted) {
                    CameraBinding(view, capture) { camera = it }
                    AndroidView({ view }, Modifier.fillMaxSize())
                } else Text(
                    if (refused) "Camera access was refused. Allow it in the app settings." else "Waiting for camera permission…",
                    Modifier.align(Alignment.Center).padding(24.dp), color = Color.White, textAlign = TextAlign.Center,
                )
                Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                if (granted) camera?.cameraInfo?.zoomState?.value?.let { zs ->
                    if (zs.maxZoomRatio > zs.minZoomRatio) Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("%.1f×".format(zoom), color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(end = 12.dp))
                        Slider(value = zoom, onValueChange = ::setZoom, valueRange = zs.minZoomRatio..minOf(zs.maxZoomRatio, 10f), modifier = Modifier.weight(1f))
                    }
                }
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$count / $max", color = Color.White, fontSize = 20.sp, modifier = Modifier.padding(end = 24.dp))
                    Box(
                        Modifier.size(84.dp).clip(CircleShape).background(if (full || !granted || cooling) Color.Gray else Color.White)
                            .border(4.dp, Color(0xFF8888AA), CircleShape)
                            .clickable(enabled = granted && !full && !cooling) {
                                shots++
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "rapid-${System.nanoTime()}.jpg")
                                view.display?.rotation?.let { capture.targetRotation = it }
                                capture.takePicture(
                                    ImageCapture.OutputFileOptions.Builder(file).build(),
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(output: ImageCapture.OutputFileResults) = onShot(file)
                                        override fun onError(exception: ImageCaptureException) { shots--; file.delete() }
                                    },
                                )
                            },
                    )
                    Button(onClick = onDone, modifier = Modifier.padding(start = 24.dp)) { Text(if (full) "Done (full)" else "Done") }
                }
                }
            }
        }
    }
}

@Composable
private fun CameraBinding(view: PreviewView, capture: ImageCapture, onCamera: (Camera) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val p = future.get().also { provider = it }
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            runCatching {
                p.unbindAll()
                onCamera(p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture))
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { provider?.unbindAll() } }
    }
}

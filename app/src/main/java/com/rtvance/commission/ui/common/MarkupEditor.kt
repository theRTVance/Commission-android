package com.rtvance.commission.ui.common

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.domain.MARKUP_COLORS
import com.rtvance.commission.domain.MARKUP_FINAL_MIN_RADIUS
import com.rtvance.commission.domain.MARKUP_PREVIEW_MIN_RADIUS
import com.rtvance.commission.domain.MarkupEllipse
import com.rtvance.commission.domain.markupEllipse
import com.rtvance.commission.domain.markupStrokeWidth
import com.rtvance.commission.domain.markupToImage
import com.rtvance.commission.media.MarkupBitmaps
import com.rtvance.commission.ui.theme.CommissionColors
import kotlinx.coroutines.launch

private enum class Tool { FREEHAND, CIRCLE }

/**
 * MarkupCanvas.jsx: draw on a photo with a freehand marker or a circle tool, then Save.
 * [load] supplies an editable bitmap; [onSave] receives the merged picture as WebP bytes.
 * Like the PWA, "Undo All" clears every stroke (there is no per-stroke undo).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarkupEditor(load: suspend () -> Bitmap?, onSave: (ByteArray) -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var work by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var rev by remember { mutableIntStateOf(0) } // bumped whenever the bitmap is painted on
    var tool by remember { mutableStateOf(Tool.FREEHAND) }
    var color by remember { mutableStateOf(MARKUP_COLORS.first().second) }
    var preview by remember { mutableStateOf<MarkupEllipse?>(null) }
    var picking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val b = load()
        if (b == null) failed = true else { original = b; work = b.copy(Bitmap.Config.ARGB_8888, true) }
    }

    if (picking) CustomColorDialog(color, onDone = { color = it; picking = false }, onDismiss = { picking = false })

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolButton("✏️ Freehand", tool == Tool.FREEHAND) { tool = Tool.FREEHAND }
                ToolButton("⭕ Circle", tool == Tool.CIRCLE) { tool = Tool.CIRCLE }
                OutlinedButton(onClick = {
                    original?.let { work = it.copy(Bitmap.Config.ARGB_8888, true); preview = null; rev++ }
                }) { Text("↩ Undo All") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel, enabled = !saving) { Text("Cancel") }
            Box(Modifier.weight(1f))
            Button(
                onClick = {
                    val bmp = work ?: return@Button
                    saving = true
                    scope.launch { onSave(MarkupBitmaps.toWebp(bmp)) }
                },
                enabled = work != null && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
            ) { Text(if (saving) "Saving…" else "💾 Save") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Color:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            MARKUP_COLORS.forEach { (label, argb) ->
                val c = Color(argb)
                Swatch(c, selected = color == argb, description = label) { color = argb }
            }
            Box(
                Modifier.size(28.dp).clip(CircleShape).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable { picking = true },
                contentAlignment = Alignment.Center,
            ) { Text("🎨", fontSize = 14.sp) }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val bmp = work
            when {
                failed -> Text("Couldn't load that picture", color = MaterialTheme.colorScheme.error)
                bmp == null -> CircularProgressIndicator()
                else -> {
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    val painter = remember(bmp) { android.graphics.Canvas(bmp) }
                    val paint = remember(bmp) {
                        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            style = android.graphics.Paint.Style.STROKE
                            strokeCap = android.graphics.Paint.Cap.ROUND
                            strokeJoin = android.graphics.Paint.Join.ROUND
                            strokeWidth = markupStrokeWidth(bmp.width)
                        }
                    }
                    Canvas(
                        Modifier
                            .aspectRatio(bmp.width.toFloat() / bmp.height)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .pointerInput(bmp, tool, color) {
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    down.consume()
                                    fun at(o: Offset) = markupToImage(o.x, o.y, size.width.toFloat(), size.height.toFloat(), bmp.width, bmp.height)
                                    paint.color = Color(color).toArgb()
                                    val (sx, sy) = at(down.position)
                                    var lx = sx; var ly = sy
                                    var ex = sx; var ey = sy
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull() ?: break
                                        if (!ch.pressed) { ch.consume(); break }
                                        val (px, py) = at(ch.position)
                                        if (tool == Tool.FREEHAND) {
                                            painter.drawLine(lx, ly, px, py, paint)
                                            rev++
                                        } else {
                                            preview = markupEllipse(sx, sy, px, py, MARKUP_PREVIEW_MIN_RADIUS)
                                        }
                                        lx = px; ly = py; ex = px; ey = py
                                        ch.consume()
                                    }
                                    if (tool == Tool.CIRCLE) {
                                        val e = markupEllipse(sx, sy, ex, ey, MARKUP_FINAL_MIN_RADIUS)
                                        painter.drawOval(e.cx - e.rx, e.cy - e.ry, e.cx + e.rx, e.cy + e.ry, paint)
                                        preview = null
                                        rev++
                                    }
                                }
                            },
                    ) {
                        rev // redraw when the bitmap changes
                        drawImage(img, dstSize = IntSize(size.width.toInt(), size.height.toInt()), dstOffset = IntOffset.Zero)
                        preview?.let { e ->
                            val k = size.width / bmp.width
                            drawOval(
                                Color(color), topLeft = Offset((e.cx - e.rx) * k, (e.cy - e.ry) * k),
                                size = Size(e.rx * 2 * k, e.ry * 2 * k), style = Stroke(markupStrokeWidth(bmp.width) * k),
                            )
                        }
                    }
                }
            }
        }
        Text(
            if (tool == Tool.FREEHAND) "Draw freely with your finger" else "Drag to draw a circle",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ToolButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label) } else OutlinedButton(onClick = onClick) { Text(label) }
}

@Composable
private fun Swatch(c: Color, selected: Boolean, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(c)
            .border(if (selected) 3.dp else 2.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClickLabel = description, onClick = onClick),
    )
}

/** The PWA's `<input type="color">`: three sliders and a preview chip. */
@Composable
private fun CustomColorDialog(current: Long, onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    val c = Color(current)
    var r by remember { mutableStateOf(c.red) }
    var g by remember { mutableStateOf(c.green) }
    var b by remember { mutableStateOf(c.blue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().size(36.dp).clip(CircleShape).background(Color(r, g, b)))
                Slider(r, { r = it }, colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Color.Red, activeTrackColor = Color.Red))
                Slider(g, { g = it }, colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Color(0xFF22C55E), activeTrackColor = Color(0xFF22C55E)))
                Slider(b, { b = it }, colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Color(0xFF3B82F6), activeTrackColor = Color(0xFF3B82F6)))
            }
        },
        confirmButton = { TextButton(onClick = { onDone(Color(r, g, b).toArgb().toLong() and 0xFFFFFFFFL) }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

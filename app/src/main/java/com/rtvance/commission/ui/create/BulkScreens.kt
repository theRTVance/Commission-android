package com.rtvance.commission.ui.create

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.ManagedUser
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.domain.BBox
import com.rtvance.commission.domain.BULK_TIERS
import com.rtvance.commission.domain.BoxZone
import com.rtvance.commission.domain.BulkChoreParams
import com.rtvance.commission.domain.BulkItem
import com.rtvance.commission.domain.bboxDrag
import com.rtvance.commission.domain.bboxHitZone
import com.rtvance.commission.domain.bulkGroups
import com.rtvance.commission.media.MarkupBitmaps
import com.rtvance.commission.media.cropPreview
import com.rtvance.commission.ui.chores.LocalChoreImages
import com.rtvance.commission.ui.theme.CommissionColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Muted @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)

/** "Create multiple chores from images" switch, quality tier and credit hints (ChoreCreator bulk section). */
@Composable
fun BulkOptions(state: BulkState, on: Boolean, onToggle: (Boolean) -> Unit, flash: Boolean, onTier: (String) -> Unit) {
    val status = state.status ?: return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (flash) Text("Switched to AI Detection", fontSize = 12.sp, color = CommissionColors.Accent, fontWeight = FontWeight.SemiBold)
            Text("Create multiple chores from images", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            com.rtvance.commission.ui.common.ColorSwitch(on, onToggle)
        }
        if (status.balanceWarning) Text(
            "⚠️ ${status.usage} images processed — check your API balance at console.anthropic.com",
            color = CommissionColors.Overdue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(CommissionColors.Overdue.copy(alpha = 0.12f)).padding(8.dp),
        )
        if (on) {
            Text("Detection quality:", fontSize = 12.sp, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BULK_TIERS.forEach { (id, label, sub) ->
                    val selected = status.tier == id
                    val m = Modifier.weight(1f)
                    val content: @Composable () -> Unit = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, fontWeight = FontWeight.Bold)
                            Text(sub, fontSize = 10.sp, modifier = Modifier.alpha(0.7f))
                        }
                    }
                    if (selected) Button(onClick = {}, modifier = m, enabled = !state.tierSaving) { content() }
                    else OutlinedButton(onClick = { onTier(id) }, modifier = m, enabled = !state.tierSaving) { content() }
                }
            }
        }
        Text(
            "Circling items is optional — Claude will detect tasks automatically." +
                (if (status.usage > 0) " (${status.usage} images used)" else "") +
                "\nCheck API credits at console.anthropic.com/settings/billing",
            fontSize = 12.sp, color = Muted,
        )
    }
}

/** The two fields that replace Task Name / Notes in bulk mode. */
@Composable
fun BulkGuideFields(guide: String, onGuide: (String) -> Unit, notes: String, onNotes: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            guide, onGuide, label = { Text("What should Claude look for?") }, placeholder = { Text("Find all of the chores") },
            supportingText = { Text("Leave blank to find everything. Example: \"Stuffed Animal\" → only stuffed animals.") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            notes, onNotes, label = { Text("Notes for every task") }, placeholder = { Text("These notes will be included in every task.") },
            minLines = 2, modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val GroupColors = listOf(Color(0x99282832), Color(0x99372846))

/** BulkChoreResult: review what the AI found, tweak it, then create the accepted chores. */
@Composable
fun BulkReview(
    vm: BulkViewModel, state: BulkState, photos: List<PhotoFile>, users: List<ManagedUser>,
    params: BulkChoreParams, onDone: () -> Unit,
) {
    val env = LocalChoreImages.current
    val previews = remember { mutableStateMapOf<Int, Bitmap>() }
    // Held out here (before any early return below) so opening the crop screen doesn't throw away the scroll position.
    val listState = rememberLazyListState()
    fun serverImage(file: String) = env?.let { "${it.apiBase}chores/bulk-detect/image/${state.sessionKey}/$file" }
    val assignable = users.filter { it.role != "kiosk" }

    state.summary?.let { s ->
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Text("✅", fontSize = 40.sp)
            Text("Done!", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (s.created > 0) Text("${s.created} new chore${if (s.created != 1) "s" else ""} created")
            if (s.merged > 0) Text("${s.merged} image${if (s.merged != 1) "s" else ""} added to existing chore${if (s.merged != 1) "s" else ""}", color = CommissionColors.Accent)
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        }
        return
    }

    if (state.items.isEmpty()) {
        BackHandler(onBack = vm::closeReview)
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("No Tasks Detected", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Claude couldn't identify any distinct chores in the photo(s). Try taking clearer photos or circling specific items.", color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
            Button(onClick = vm::closeReview, modifier = Modifier.fillMaxWidth()) { Text("Back") }
        }
        return
    }

    state.adjustingKey?.let { key ->
        state.items.firstOrNull { it.key == key }?.let { item ->
            BackHandler { vm.adjust(null) }
            val ctx = LocalContext.current
            BboxAdjuster(
                item = item,
                load = {
                    // Photos taken here are still on the phone; saved ones are fetched from the server's detection session.
                    if (item.imageIndex < photos.size) MarkupBitmaps.fromBytes(photos[item.imageIndex].bytes)
                    else env?.let { MarkupBitmaps.fromUrl(ctx, it.loader, serverImage("${item.imageIndex}.webp")!!) }
                },
                onSave = { box, preview ->
                    vm.setBbox(key, box)
                    if (preview != null) previews[key] = preview
                    vm.adjust(null)
                },
                onCancel = { vm.adjust(null) },
            )
            return
        }
    }

    BackHandler(onBack = vm::closeReview)
    state.picker?.let { Picker(it, state.items, assignable, previews, ::serverImage, vm) }
    if (state.conflicts.isNotEmpty()) DuplicatesDialog(state, vm, params)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = vm::closeReview) { Text("✕") }
            Text("${state.items.size} Task${if (state.items.size != 1) "s" else ""} Found", fontSize = 18.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
            Button(
                onClick = { vm.confirm(params) }, enabled = !state.confirming && state.acceptedCount > 0,
                colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
            ) { Text(if (state.confirming) "⏳ Creating…" else "Create ${state.acceptedCount}") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        Text("Tap image to accept/decline · ✏️ edit · Crop adjust · › reassign or link angles", fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp))
        val groups = bulkGroups(state.items)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(groups.size, key = { groups[it][0].imageIndex }) { gi ->
                val group = groups[gi]
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(GroupColors[gi % 2]).padding(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val annotated = serverImage("${group[0].imageIndex}_annotated.webp")
                    if (annotated != null && env != null) AsyncImage(
                        model = annotated, contentDescription = "Photo ${gi + 1} — ${group.size} tasks detected", imageLoader = env.loader,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.FillWidth,
                    )
                    if (group.size > 1) Text("Photo ${gi + 1} — ${group.size} tasks detected", fontSize = 12.sp, color = Muted)
                    group.forEach { item ->
                        if (item.duplicateOf != null) {
                            AngleOfCard(item, state.items.firstOrNull { it.key == item.duplicateOf }?.taskName ?: "?", previews[item.key], serverImage("item_${item.key}.webp"), env?.loader) { vm.unlink(item.key) }
                        } else {
                            ProposalCard(
                                item, previews[item.key], serverImage("item_${item.key}.webp"), env?.loader, assignable,
                                onToggle = { vm.toggle(item.key) }, onName = { vm.rename(item.key, it) }, onNotes = { vm.setNotes(item.key, it) },
                                onCrop = { vm.adjust(item.key) },
                                onAssign = { vm.openPicker(PickerKind.USER, item.key) }, onLink = { vm.openPicker(PickerKind.DUPLICATE, item.key) },
                            )
                        }
                    }
                }
            }
            item { Box(Modifier.size(16.dp)) }
        }
    }
}

@Composable
private fun CardImage(preview: Bitmap?, url: String?, loader: coil3.ImageLoader?, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
    when {
        preview != null -> androidx.compose.foundation.Image(preview.asImageBitmap(), null, modifier, contentScale = scale)
        url != null && loader != null -> AsyncImage(model = url, contentDescription = null, modifier = modifier, imageLoader = loader, contentScale = scale)
        else -> Box(modifier)
    }
}

/** A card the parent linked as "another angle of" a different card: compact, with an unlink button. */
@Composable
private fun AngleOfCard(item: BulkItem, primaryName: String, preview: Bitmap?, url: String?, loader: coil3.ImageLoader?, onUnlink: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(0.75f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, Color(0xFF2A2A4A), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CardImage(preview, url, loader, Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)), ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text("📎 Angle of:", fontSize = 11.sp, color = Muted)
            Text(primaryName, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.taskName, fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onUnlink) { Text("✕") }
    }
}

@Composable
private fun ProposalCard(
    item: BulkItem, preview: Bitmap?, url: String?, loader: coil3.ImageLoader?, users: List<ManagedUser>,
    onToggle: () -> Unit, onName: (String) -> Unit, onNotes: (String) -> Unit, onCrop: () -> Unit,
    onAssign: () -> Unit, onLink: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val assignee = users.firstOrNull { it.id == item.assigneeId }
    Column(
        Modifier.fillMaxWidth().alpha(if (item.accepted) 1f else 0.4f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, if (item.accepted) CommissionColors.Money else Color(0xFF2A2A4A), RoundedCornerShape(12.dp)),
    ) {
        Box(Modifier.fillMaxWidth().background(Color(0xFF1A1A2E)).clickable(onClick = onToggle)) {
            CardImage(preview, url, loader, Modifier.fillMaxWidth().heightIn(max = 300.dp))
            Text(
                if (item.accepted) "✓" else "✕", color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape)
                    .background(if (item.accepted) CommissionColors.Money else CommissionColors.Overdue).padding(top = 4.dp),
            )
            if (item.altImageIndices.isNotEmpty()) Text(
                "📎 +${item.altImageIndices.size} angle${if (item.altImageIndices.size > 1) "s" else ""}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xD97C3AED)).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (editing) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(item.taskName, onName, label = { Text("Task name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(item.notes, onNotes, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { editing = false }) { Text("Done") }
                }
            } else {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(item.taskName, fontWeight = FontWeight.Bold)
                        if (item.notes.isNotBlank()) Text(item.notes, fontSize = 13.sp, color = Muted)
                        if (item.vague) Text(
                            "⚠️ Doesn't say what the thing is. Tap to name it.", fontSize = 12.sp, color = CommissionColors.Overdue,
                            modifier = Modifier.clickable { editing = true }.padding(top = 2.dp),
                        )
                    }
                    TextButton(onClick = onCrop) { Text("Crop") }
                    TextButton(onClick = { editing = true }) { Text("✏️") }
                }
                Text(
                    "${if (menu) "▼" else "›"} Duplicate or Assign", fontSize = 12.sp, color = Muted,
                    modifier = Modifier.padding(top = 4.dp).clickable { menu = !menu }.padding(vertical = 4.dp),
                )
                if (menu) Column(Modifier.padding(start = 10.dp)) {
                    Row(Modifier.clickable(onClick = onLink).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("∧", fontSize = 12.sp, color = Muted); Text("Duplicate:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp); Text("— select…", fontSize = 13.sp, color = Muted)
                    }
                    Row(Modifier.clickable(onClick = onAssign).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("↕", fontSize = 12.sp, color = Muted); Text("Assign to:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(assignee?.name?.substringBefore(' ') ?: "?", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = CommissionColors.Accent)
                    }
                }
            }
        }
    }
}

/** "Assign to…" / "Link as angle of…" list. */
@Composable
private fun Picker(
    p: BulkPicker, items: List<BulkItem>, users: List<ManagedUser>, previews: Map<Int, Bitmap>,
    serverImage: (String) -> String?, vm: BulkViewModel,
) {
    val current = items.firstOrNull { it.key == p.key } ?: return
    val env = LocalChoreImages.current
    AlertDialog(
        onDismissRequest = vm::closePicker,
        title = { Text(if (p.kind == PickerKind.USER) "Assign to…" else "Link as angle of…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (p.kind == PickerKind.USER) users.forEach { u ->
                    TextButton(onClick = { vm.assign(p.key, u.id); vm.closePicker() }, modifier = Modifier.fillMaxWidth()) {
                        Text("${u.name} (${u.role})", fontWeight = if (u.id == current.assigneeId) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        if (u.id == current.assigneeId) Text("✓")
                    }
                } else {
                    val others = items.filter { it.key != p.key && it.duplicateOf == null }
                    if (others.isEmpty()) Text("No other proposals to link to.", color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp))
                    others.forEach { o ->
                        Row(Modifier.fillMaxWidth().clickable { vm.linkAsAngleOf(p.key, o.key); vm.closePicker() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CardImage(previews[o.key], serverImage("item_${o.key}.webp"), env?.loader, Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)), ContentScale.Crop)
                            Text(o.taskName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = vm::closePicker) { Text("Cancel") } },
    )
}

/** BboxAdjuster: drag the crop box to move it, drag a corner to resize. */
@Composable
private fun BboxAdjuster(item: BulkItem, load: suspend () -> Bitmap?, onSave: (BBox, Bitmap?) -> Unit, onCancel: () -> Unit) {
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var box by remember { mutableStateOf(item.bbox) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { val b = load(); if (b == null) failed = true else bmp = b }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("✕") }
            Text("Adjust: ${item.taskName}", fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Button(
                onClick = {
                    val src = bmp
                    scope.launch {
                        val preview = src?.let { withContext(Dispatchers.Default) { cropPreview(it, box, item.key) } }
                        onSave(box, preview)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CommissionColors.Money, contentColor = Color.White),
            ) { Text("Save") }
        }
        Text("Drag box to move. Drag corners to resize.", fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(4.dp))
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF111111)), contentAlignment = Alignment.Center) {
            val b = bmp
            when {
                failed -> Text("Couldn't load that picture", color = MaterialTheme.colorScheme.error)
                b == null -> CircularProgressIndicator()
                else -> {
                    val img = remember(b) { b.asImageBitmap() }
                    Canvas(
                        Modifier.fillMaxSize().pointerInput(b) {
                            awaitEachGesture {
                                val cw = size.width.toFloat(); val ch = size.height.toFloat()
                                val ar = b.width.toFloat() / b.height
                                val dw = if (ar > cw / ch) cw else ch * ar
                                val dh = if (ar > cw / ch) cw / ar else ch
                                val ox = (cw - dw) / 2; val oy = (ch - dh) / 2
                                fun frac(o: Offset) = Pair((o.x - ox) / dw, (o.y - oy) / dh)
                                val down = awaitFirstDown()
                                val (sx, sy) = frac(down.position)
                                val zone = bboxHitZone(box, sx, sy) ?: return@awaitEachGesture
                                down.consume()
                                val start = box
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull() ?: break
                                    if (!c.pressed) { c.consume(); break }
                                    val (fx, fy) = frac(c.position)
                                    box = bboxDrag(zone, start, fx - sx, fy - sy)
                                    c.consume()
                                }
                            }
                        },
                    ) {
                        val cw = size.width; val ch = size.height
                        val ar = b.width.toFloat() / b.height
                        val dw = if (ar > cw / ch) cw else ch * ar
                        val dh = if (ar > cw / ch) cw / ar else ch
                        val ox = (cw - dw) / 2; val oy = (ch - dh) / 2
                        drawImage(img, dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                        drawRect(Color.Black.copy(alpha = 0.4f), Offset(ox, oy), Size(dw, dh))
                        val bx = ox + box.x * dw; val by = oy + box.y * dh; val bw = box.w * dw; val bh = box.h * dh
                        val shade = Color.Black.copy(alpha = 0.5f)
                        drawRect(shade, Offset(ox, oy), Size(dw, by - oy))
                        drawRect(shade, Offset(ox, by + bh), Size(dw, oy + dh - (by + bh)))
                        drawRect(shade, Offset(ox, by), Size(bx - ox, bh))
                        drawRect(shade, Offset(bx + bw, by), Size(ox + dw - (bx + bw), bh))
                        drawRect(Color.White, Offset(bx, by), Size(bw, bh), style = Stroke(2.dp.toPx()))
                        val hs = 24.dp.toPx()
                        listOf(bx to by, bx + bw to by, bx to by + bh, bx + bw to by + bh).forEach { (hx, hy) ->
                            drawRect(CommissionColors.Accent, Offset(hx - hs / 2, hy - hs / 2), Size(hs, hs))
                            drawRect(Color.White, Offset(hx - hs / 2, hy - hs / 2), Size(hs, hs), style = Stroke(2.dp.toPx()))
                        }
                    }
                }
            }
        }
    }
}

/** The server found open chores that look like some of these cards; nothing is written until the parent chooses. */
@Composable
private fun DuplicatesDialog(state: BulkState, vm: BulkViewModel, params: BulkChoreParams) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = vm::cancelConflicts,
        title = { Text("Some of these may already exist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                state.conflicts.forEach { c ->
                    val choice = state.matchChoices[c.index] ?: "create"
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(c.taskName, fontWeight = FontWeight.Bold)
                        Text("Looks like: ${c.existing.taskName}" + if (c.level == "exact") " (same name)" else "", fontSize = 12.sp, color = Muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val m = Modifier.weight(1f)
                            if (choice == "create") Button(onClick = {}, modifier = m) { Text("Make a new chore", fontSize = 12.sp) }
                            else OutlinedButton(onClick = { vm.chooseMatch(c.index, "create") }, modifier = m) { Text("Make a new chore", fontSize = 12.sp) }
                            if (choice == "merge") Button(onClick = {}, modifier = m) { Text("Add to the old one", fontSize = 12.sp) }
                            else OutlinedButton(onClick = { vm.chooseMatch(c.index, "merge") }, modifier = m) { Text("Add to the old one", fontSize = 12.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.resolveConflicts(params) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = vm::cancelConflicts) { Text("Cancel") } },
    )
}

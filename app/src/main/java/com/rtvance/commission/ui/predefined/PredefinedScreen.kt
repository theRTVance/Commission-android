package com.rtvance.commission.ui.predefined

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.rtvance.commission.domain.notesSnippet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.PredefinedChore
import com.rtvance.commission.domain.adjustedAmount
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.domain.parseMoney
import com.rtvance.commission.domain.unitsText
import com.rtvance.commission.media.ImageDownscaler
import com.rtvance.commission.ui.theme.CommissionColors
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.launch

private fun glyph(p: PredefinedChore) = p.emoji?.takeIf { it.isNotBlank() && !it.startsWith("/") } ?: "⭐"

@Composable
fun PredefinedScreen(
    viewModel: PredefinedViewModel,
    /** Parents/admins: use the task as a template for a chore they assign to a child (null for children, who add extra work). */
    onUseTemplate: ((PredefinedChore) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val open = remember { mutableStateMapOf<String, Boolean>() }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = { if (s.selected != null && !s.submitted) viewModel.select(null) else onBack() }) { Text("← Back") }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when {
                s.submitted -> Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("✅ Sent for approval", fontSize = 22.sp, color = CommissionColors.Money)
                    Button(onClick = onBack) { Text("Done") }
                }
                s.loading -> CircularProgressIndicator(Modifier.padding(32.dp))
                s.selected != null -> if (onUseTemplate != null) TemplateDetail(s.selected!!, onUseTemplate) else Detail(s, viewModel)
                s.error != null -> Column(Modifier.padding(24.dp)) {
                    Text(s.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    Button(onClick = viewModel::load) { Text("Retry") }
                }
                s.grouped.isEmpty() -> Text("Nothing on the list yet.", Modifier.padding(24.dp))
                else -> LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp)) {
                    s.grouped.forEach { (room, items) ->
                        val isOpen = open[room] == true
                        item(key = "r-$room") {
                            Row(Modifier.fillMaxWidth().clickable { open[room] = !isOpen }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(room, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                                Text("${if (isOpen) "▼" else "▶"} ${items.size}", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                            }
                        }
                        if (isOpen) items.forEach { p ->
                            item(key = "p-${p.id}") {
                                Row(
                                    Modifier.fillMaxWidth().clickable { viewModel.select(p) }.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    EmojiOrIcon(p.emoji, 21.sp)
                                    Column(Modifier.weight(1f)) {
                                        Text(p.taskName, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                        notesSnippet(p.defaultNotes)?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)) }
                                    }
                                    Text("${formatMoney(parseMoney(p.ratePerUnit))}${if (p.advancedPay) "/unit" else ""}", color = CommissionColors.Money, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(s: PredefinedState, vm: PredefinedViewModel) {
    val item = s.selected!!
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingShot by rememberSaveable { mutableStateOf<String?>(null) }

    val one = remember { (context.applicationContext as com.rtvance.commission.CommissionApp).container.prefs.onePhoto }
    fun ingest(uri: Uri) {
        scope.launch { ImageDownscaler.load(context, uri, "proof-${System.currentTimeMillis()}.jpg", com.rtvance.commission.domain.PROOF_MAX_EDGE)?.let { if (one) vm.setPhoto(it) else vm.addPhoto(it) } }
    }
    val camera = com.rtvance.commission.ui.common.rememberCameraLauncher { ok ->
        pendingShot?.let { if (ok) ingest(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(it))) }
        pendingShot = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { it.forEach(::ingest) }
    val galleryOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::ingest) }

    Column(Modifier.widthIn(max = 720.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EmojiOrIcon(item.emoji, 26.sp)
            Text(item.taskName, fontSize = 24.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        item.defaultNotes?.takeIf { it.isNotBlank() }?.let {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp)) {
                Text("INSTRUCTIONS", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(it, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
        val rate = parseMoney(item.ratePerUnit)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Rate:")
            Text("${formatMoney(rate)}/unit", fontWeight = FontWeight.Bold, color = CommissionColors.Money)
        }
        if (item.advancedPay) {
            var typed by rememberSaveable(item.id) { mutableStateOf(unitsText(s.units)) }
            OutlinedTextField(
                typed, { v -> typed = v; v.toBigDecimalOrNull()?.let(vm::setUnits) },
                label = { Text("Units (adjustable)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.width(160.dp),
            )
            Text("Estimated: ${formatMoney(adjustedAmount(s.units, rate))}", fontSize = 14.sp, color = CommissionColors.Money)
        }
        Text(
            "📷 Proof Photo" + if (s.photos.isEmpty()) " — required" else " (${s.photos.size})", fontWeight = FontWeight.SemiBold,
            color = if (s.photos.isEmpty()) CommissionColors.Overdue else CommissionColors.Money,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                val f = File(dir, "shot-${System.currentTimeMillis()}.jpg")
                pendingShot = f.absolutePath
                camera(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
            }) { Text("📷 Take Photo") }
            OutlinedButton(onClick = { (if (one) galleryOne else gallery).launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("🖼️ Gallery") }
        }
        if (s.photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(s.photos) { i, p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(p.bytes, "photo ${i + 1}", Modifier.size(96.dp), contentScale = ContentScale.Crop)
                        TextButton(onClick = { vm.removePhoto(i) }) { Text("Remove") }
                    }
                }
            }
        }
        s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = vm::submit,
            enabled = s.photos.isNotEmpty() && !s.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("predefined_submit"),
        ) { Text(if (s.busy) "Sending…" else if (s.photos.isEmpty()) "📷 Add a photo first" else "📤 Submit for Approval") }
    }
}

@Composable
private fun TemplateDetail(item: PredefinedChore, onUse: (PredefinedChore) -> Unit) {
    Column(Modifier.widthIn(max = 720.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EmojiOrIcon(item.emoji, 26.sp)
            Text(item.taskName, fontSize = 24.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        item.defaultNotes?.takeIf { it.isNotBlank() }?.let {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp)) {
                Text("INSTRUCTIONS", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(it, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Rate:")
            Text("${formatMoney(parseMoney(item.ratePerUnit))}${if (item.advancedPay) "/unit" else ""}", fontWeight = FontWeight.Bold, color = CommissionColors.Money)
        }
        Text("Opens the new-chore form with these details so you can choose who it is for.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
        Button(onClick = { onUse(item) }, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("predefined_use_template")) { Text("➕ Assign to a child") }
    }
}

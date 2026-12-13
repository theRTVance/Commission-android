package com.rtvance.commission.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.rtvance.commission.data.model.Chore
import com.rtvance.commission.data.model.ChoreImage
import com.rtvance.commission.data.model.parseInstant
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.data.repo.ChoreSource
import com.rtvance.commission.domain.ChoreStatus
import com.rtvance.commission.domain.choreAmount
import com.rtvance.commission.domain.formatMoney
import com.rtvance.commission.ui.chores.LocalChoreImages
import com.rtvance.commission.ui.chores.choreImageUrl
import com.rtvance.commission.ui.common.CenteredMessage
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private val dayFmt = DateTimeFormatter.ofPattern("M/d/yyyy", Locale.US)
private val histFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)

/** CompleteHistory.jsx: every chore ever, expandable, with an optional "Deleted only" filter. */
@Composable
fun CompleteHistoryScreen(source: ChoreSource, onClose: () -> Unit) {
    var chores by remember { mutableStateOf<List<Chore>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var deletedOnly by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<Int?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val zone = remember { ZoneId.systemDefault() }

    LaunchedEffect(attempt) {
        error = null
        when (val r = source.chores("")) {
            is ApiResult.Ok -> chores = r.value
            is ApiResult.Failure -> error = r.error.error
            ApiResult.Unreachable -> error = "Can't reach server"
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose) { Text("✕") }
            Text("📜 Complete History", fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !deletedOnly, onClick = { deletedOnly = false }, label = { Text("All Chores") })
            FilterChip(selected = deletedOnly, onClick = { deletedOnly = true }, label = { Text("🗑️ Deleted Only") })
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val list = chores
            when {
                list == null && error == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                list == null -> CenteredMessage("Couldn't load history", error.orEmpty()) { Button(onClick = { attempt++ }) { Text("Retry") } }
                else -> {
                    val shown = if (deletedOnly) list.filter { it.status == "deleted" } else list
                    if (shown.isEmpty()) CenteredMessage(
                        if (deletedOnly) "🗑️ No deleted chores" else "📋 No chores recorded yet", "",
                    ) else LazyColumn(
                        Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shown, key = { it.id }) { c -> HistoryCard(c, expanded == c.id, zone) { expanded = if (expanded == c.id) null else c.id } }
                        item { Box(Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(c: Chore, open: Boolean, zone: ZoneId, onToggle: () -> Unit) {
    val deleted = c.status == "deleted"
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f)
    val red = CommissionColors.Overdue
    val border = if (deleted) red else Color(0xFF2A2A4A)
    val deleteNote = c.notes.orEmpty().firstOrNull { it.noteType == "delete_reason" }
    val images = c.images.orEmpty()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (deleted) red.copy(alpha = .05f) else MaterialTheme.colorScheme.surface)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(c.taskName, fontWeight = FontWeight.Bold, color = if (deleted) red else MaterialTheme.colorScheme.onSurface)
                Text("${c.assignedUserName.orEmpty()} · " + if (c.isPaidChore) formatMoney(choreAmount(c)) else "Unpaid", fontSize = 13.sp, color = dim)
                val date = if (deleted) parseInstant(c.deletedAt)?.atZone(zone)?.format(dayFmt)?.let { " · Deleted $it" }
                else parseInstant(c.createdAt)?.atZone(zone)?.format(dayFmt)?.let { " · Created $it" }
                Text(ChoreStatus.fromWire(c.status).label + date.orEmpty(), fontSize = 12.sp, color = if (deleted) red else dim)
            }
            Text(if (open) "▲" else "▼", color = dim, modifier = Modifier.padding(start = 8.dp))
        }
        if (open) {
            deleteNote?.let { Section("Delete Reason") { Text(it.noteText, color = red) } }
            images.filter { it.imageType == "reference" }.takeIf { it.isNotEmpty() }?.let { Section("Reference Images") { Photos(it) } }
            images.filter { it.imageType == "proof" }.takeIf { it.isNotEmpty() }?.let { Section("Proof of Work") { Photos(it) } }
            val history = c.history.orEmpty().sortedByDescending { it["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            if (history.isNotEmpty()) Section("History") {
                history.forEach { h ->
                    Column(Modifier.padding(vertical = 3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(parseInstant(h["created_at"]?.jsonPrimitive?.contentOrNull)?.atZone(zone)?.format(histFmt).orEmpty(), fontSize = 12.sp, color = dim)
                            Text(h["user_name"]?.jsonPrimitive?.contentOrNull.orEmpty(), fontSize = 12.sp, color = CommissionColors.Accent)
                        }
                        Text(h["description"]?.jsonPrimitive?.contentOrNull.orEmpty(), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
        content()
    }
}

@Composable
private fun Photos(images: List<ChoreImage>) {
    val env = LocalChoreImages.current ?: return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(images, key = { it.id }) { img ->
            AsyncImage(
                model = choreImageUrl(env.apiBase, img), imageLoader = env.loader, contentDescription = "${img.imageType} photo",
                contentScale = ContentScale.Crop, modifier = Modifier.height(120.dp).widthIn(min = 100.dp, max = 200.dp).clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}

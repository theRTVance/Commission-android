package com.rtvance.commission.ui.chores

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.data.model.ChoreNote
import com.rtvance.commission.domain.SpeakItem
import com.rtvance.commission.domain.parseCharacterComment
import com.rtvance.commission.ui.common.SpeakButton
import com.rtvance.commission.ui.theme.CommissionColors

/** A character's picture: one of the three shipped ones at once, any other fetched from the server. Nothing when there is none. */
@Composable
fun CharacterPicture(imagePath: String?, name: String?, size: Dp) {
    if (imagePath == null) return
    val shape = RoundedCornerShape(8.dp)
    val bundled = bundledPicture(imagePath)
    if (bundled != null) {
        Image(painterResource(bundled), name, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
        return
    }
    val env = LocalChoreImages.current ?: return
    val host = env.apiBase.removeSuffix("/").removeSuffix("/api")
    coil3.compose.AsyncImage(
        model = if (imagePath.startsWith("http")) imagePath else host + imagePath, imageLoader = env.loader,
        contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(shape),
    )
}

/**
 * One line of the comment thread: "<Writer>: <text>", a play button, and under it "Read aloud by <name>" for the
 * character that reads it. Rejections are red with "Rejected:" first. A Catcha comment (character_comment) shows his
 * picture and plays his own clip, so it has no "read aloud by" line.
 */
@Composable
fun CommentItem(n: ChoreNote, writer: String?, ttsAvailable: Boolean, whenLabel: String, dimColor: Color) {
    val catcha = remember(n.id, n.noteText) { if (n.noteType == "character_comment") parseCharacterComment(n) else null }
    if (n.noteType == "character_comment" && catcha == null) return // never show the raw JSON
    val rejected = n.noteType == "rejection"
    val readBy = if (catcha == null && ttsAvailable) n.readBy else null
    val reader = readBy?.speaker
    val readerName = readBy?.name
    val readerPicture = readBy?.image
    val shownWriter = catcha?.name ?: writer
    val text = catcha?.text ?: n.noteText
    val pictureSize = if (LocalConfiguration.current.screenWidthDp >= 520) 96.dp else 56.dp
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (catcha != null) CharacterPicture(catcha.image, catcha.name, pictureSize)
            else if (readBy != null) CharacterPicture(readerPicture, readerName, pictureSize)
            Text(
                buildAnnotatedString {
                    shownWriter?.takeIf { it.isNotBlank() }?.let { withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = CommissionColors.Accent)) { append("$it: ") } }
                    if (rejected) append("🚫 Rejected: ")
                    append(text)
                },
                fontSize = 14.sp, color = if (rejected) CommissionColors.Overdue else Color.Unspecified, modifier = Modifier.weight(1f),
            )
            SpeakButton("comment-${n.id}", { listOf(SpeakItem(text, catcha?.audioUrl ?: n.audioUrl, speaker = reader)) }, size = 22.sp, idleIcon = "🎤")
        }
        if (readBy != null && readerName != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Read aloud by", fontSize = 16.sp, color = dimColor)
            Text(readerName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = dimColor)
        }
        Text(whenLabel, fontSize = 12.sp, color = dimColor)
    }
}

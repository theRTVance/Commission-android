package com.rtvance.commission.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.AppContainer
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.Tone
import com.rtvance.commission.ui.theme.CommissionColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Composable
internal fun container(): AppContainer = (LocalContext.current.applicationContext as CommissionApp).container

@Composable
internal fun dim() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)

internal fun JsonObject.str(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
internal fun JsonObject.int(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
internal fun JsonObject.long(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.longOrNull
internal fun JsonObject.bool(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
internal fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
internal fun JsonObject.arr(k: String): List<JsonObject> = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
internal fun JsonArray.objects(): List<JsonObject> = mapNotNull { it as? JsonObject }

internal fun <T> ApiResult<T>.errText(): String? = when (this) {
    is ApiResult.Ok -> null
    is ApiResult.Failure -> error.error
    ApiResult.Unreachable -> "Can't reach server"
}

internal fun parseInstant(s: String?): Instant? = s?.let { runCatching { Instant.parse(it) }.getOrNull() }

internal fun fmt(i: Instant?, pattern: String): String =
    i?.atZone(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())) ?: "—"

@Composable
internal fun toneColor(t: Tone): Color = when (t) {
    Tone.DANGER -> MaterialTheme.colorScheme.error
    Tone.WARNING -> CommissionColors.Pending
    Tone.SUCCESS -> CommissionColors.Money
}

@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    container: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = container), border = border) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
internal fun PanelTitle(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp)

@Composable
internal fun Msg(text: String?, ok: Boolean) {
    if (text != null) Text(text, fontSize = 13.sp, color = if (ok) CommissionColors.Money else MaterialTheme.colorScheme.error)
}

@Composable
internal fun Pill(text: String, color: Color) {
    Text(
        text, fontSize = 12.sp, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

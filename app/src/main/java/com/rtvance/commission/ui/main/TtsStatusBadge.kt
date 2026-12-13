package com.rtvance.commission.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.domain.ttsBadgeLabel
import com.rtvance.commission.ui.common.appContainer
import com.rtvance.commission.ui.theme.CommissionColors
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** TtsStatusBadge.jsx: shows while the voice server is warming up or has clips queued; polls every 15 s (5 s while starting). */
@Composable
fun TtsStatusBadge() {
    val tts = appContainer().tts
    var status by remember { mutableStateOf<JsonObject?>(null) }
    com.rtvance.commission.ui.common.WhileStarted(Unit) {
        while (true) {
            status = tts.status()
            val starting = status?.get("starting")?.jsonPrimitive?.booleanOrNull == true
            delay(if (starting) 5_000 else 15_000)
        }
    }
    val s = status ?: return
    fun bool(k: String) = s[k]?.jsonPrimitive?.booleanOrNull == true
    fun int(k: String) = s[k]?.jsonPrimitive?.intOrNull ?: 0
    val label = ttsBadgeLabel(bool("available"), bool("starting"), bool("busy"), int("queue_depth"), int("pct")) ?: return
    val starting = bool("starting") && !bool("busy")
    val tint = if (starting) Color(0xFFA16207) else CommissionColors.Accent
    Text(
        (if (starting) "⏳ " else "🎙️ ") + label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tint,
        modifier = Modifier.background(tint.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

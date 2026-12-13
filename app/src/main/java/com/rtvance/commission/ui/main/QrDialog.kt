package com.rtvance.commission.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rtvance.commission.domain.qrModules
import com.rtvance.commission.domain.serverOrigin
import com.rtvance.commission.ui.common.appContainer

/** QRModal.jsx: "Join Commission" — a QR code for the server's address, light on dark like the PWA. */
@Composable
fun QrDialog(onClose: () -> Unit) {
    val url = serverOrigin(appContainer().settings.baseUrl)
    val modules = remember(url) { if (url.isBlank()) emptyList() else qrModules(url) }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("📲 Join Commission", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                if (modules.isNotEmpty()) Canvas(Modifier.size(240.dp).clip(RoundedCornerShape(8.dp))) {
                    val cell = size.width / modules.size
                    drawRect(Color(0xFF1E1B2E), size = size)
                    modules.forEachIndexed { y, row ->
                        row.forEachIndexed { x, dark ->
                            if (dark) drawRect(Color.White, topLeft = Offset(x * cell, y * cell), size = Size(cell + 0.5f, cell + 0.5f))
                        }
                    }
                }
                Text(url, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                Text("Scan with a phone or tablet on the same WiFi", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), textAlign = TextAlign.Center)
                OutlinedButton(onClick = onClose, Modifier.fillMaxWidth()) { Text("Close") }
            }
        }
    }
}

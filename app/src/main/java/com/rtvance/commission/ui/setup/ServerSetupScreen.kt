package com.rtvance.commission.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.data.settings.ServerSettings

/** First run (or "Change server address"): the address is runtime config, never hardcoded. */
@Composable
fun ServerSetupScreen(settings: ServerSettings, onSaved: () -> Unit) {
    var text by remember { mutableStateOf(settings.baseHttpUrl?.let { "${it.scheme}://${it.host}:${it.port}" } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    if (scanning) QrScanDialog(
        onScanned = { scanned ->
            scanning = false
            if (ServerSettings.normalize(scanned) != null) { text = scanned.trim(); error = null } else error = "That QR code isn't a server address"
        },
        onDismiss = { scanning = false },
    )

    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Commission", fontSize = 28.sp, color = MaterialTheme.colorScheme.primary)
            Text("Enter your server address, for example 192.168.1.10:3001 or https://your.domain")
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                label = { Text("Server address") },
                singleLine = true,
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { scanning = true }, modifier = Modifier.fillMaxWidth()) { Text("📷 Scan QR code") }
            Button(
                onClick = { if (settings.setBaseUrlFromInput(text)) onSaved() else error = "That doesn't look like an address" },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Continue") }
        }
    }
}

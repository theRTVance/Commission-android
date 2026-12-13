package com.rtvance.commission.ui.device

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.deviceFingerprint
import com.rtvance.commission.ui.theme.CommissionColors
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Suppress("DEPRECATION")
private fun fingerprintOf(context: Context): String {
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
    return deviceFingerprint(
        "Commission-Android/${Build.MANUFACTURER} ${Build.MODEL}/${Build.VERSION.SDK_INT}", dm.widthPixels, dm.heightPixels,
        Locale.getDefault().toLanguageTag(), Runtime.getRuntime().availableProcessors(), TimeZone.getDefault().id,
    )
}

private enum class Mode { MAIN, REQUEST, ENTER_KEY, DONE }

/**
 * DeviceExpiredOverlay.jsx. Used when the server answers DEVICE_REQUIRED (this device's access key is missing or expired).
 * The PWA's primary route is a passkey; the app doesn't do passkeys yet, so it offers the PWA's fallbacks:
 * ask an admin to approve this device (and wait for it) or paste a key the admin gave you.
 */
@Composable
fun DeviceExpiredScreen(onActivated: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = (context.applicationContext as CommissionApp).container
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(Mode.MAIN) }
    var nickname by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pollToken by remember { mutableStateOf<String?>(null) }

    // After a request is sent: check every 5 s whether an admin approved it, and adopt the key that comes back.
    LaunchedEffect(mode, pollToken) {
        val token = pollToken ?: return@LaunchedEffect
        if (mode != Mode.DONE) return@LaunchedEffect
        while (true) {
            val r = c.admin.pollDevice(token)
            if (r is ApiResult.Ok && r.value["status"]?.jsonPrimitive?.contentOrNull == "approved") {
                r.value["key"]?.jsonPrimitive?.contentOrNull?.let { c.settings.deviceKey = it; onActivated(); return@LaunchedEffect }
            }
            delay(5000)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text("🔒", fontSize = 48.sp)
        Text("Access Expired", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        val narrow = Modifier.widthIn(max = 340.dp).fillMaxWidth()
        val dim = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        when (mode) {
            Mode.MAIN -> {
                Text("This device needs approval before it can use Commission.", color = dim, textAlign = TextAlign.Center, modifier = narrow)
                Button(onClick = { mode = Mode.REQUEST; error = null }, modifier = narrow) { Text("Request Access") }
                OutlinedButton(onClick = { mode = Mode.ENTER_KEY; error = null }, modifier = narrow) { Text("Enter a Key") }
                Text("Passkey sign-in isn't available in the app yet.", fontSize = 12.sp, color = dim, textAlign = TextAlign.Center, modifier = narrow)
            }
            Mode.REQUEST -> {
                Text("Your admin will approve it and send you a key.", color = dim, textAlign = TextAlign.Center, modifier = narrow)
                OutlinedTextField(nickname, { nickname = it }, singleLine = true, placeholder = { Text("Device nickname (e.g. My Phone)") }, modifier = narrow)
                Button(enabled = !busy, modifier = narrow, onClick = {
                    busy = true; error = null
                    scope.launch {
                        val r = c.admin.requestDevice(fingerprintOf(context), nickname.trim().ifEmpty { "My Device" })
                        if (r is ApiResult.Ok) { pollToken = r.value["poll_token"]?.jsonPrimitive?.contentOrNull; mode = Mode.DONE }
                        else error = when (r) { is ApiResult.Failure -> r.error.error; else -> "Can't reach server" }
                        busy = false
                    }
                }) { Text(if (busy) "⏳ Sending…" else "Request Access") }
                TextButton(onClick = { mode = Mode.MAIN; error = null }) { Text("Back") }
            }
            Mode.ENTER_KEY -> {
                Text("Paste the device key your admin gave you.", color = dim, textAlign = TextAlign.Center, modifier = narrow)
                OutlinedTextField(key, { key = it }, singleLine = true, placeholder = { Text("Paste device key here") }, textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp), modifier = narrow)
                Button(enabled = key.isNotBlank(), modifier = narrow, onClick = { c.settings.deviceKey = key.trim(); onActivated() }) { Text("Activate Key") }
                TextButton(onClick = { mode = Mode.MAIN }) { Text("Back") }
            }
            Mode.DONE -> {
                CircularProgressIndicator(Modifier.padding(4.dp))
                Text("Request sent!", color = CommissionColors.Money, fontWeight = FontWeight.SemiBold)
                Text("Waiting for approval… the app will continue on its own once an admin approves it.", color = dim, textAlign = TextAlign.Center, modifier = narrow)
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, textAlign = TextAlign.Center) }
    }
}

package com.rtvance.commission.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.rtvance.commission.data.session.SessionUser
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.data.model.PublicUser

fun parseAvatarColor(hex: String?): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF7C3AED))

fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
        .ifEmpty { "?" }

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onSignedIn: (SessionUser) -> Unit,
    onChangeServer: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { (state as? LoginUiState.SignedIn)?.let { onSignedIn(it.user) } }

    val pin = state as? LoginUiState.Pin
    if (pin != null) { PinEntry(pin, viewModel); return }
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val s = state) {
                LoginUiState.Loading, is LoginUiState.SignedIn -> {
                    Text("Commission", fontSize = 32.sp, color = MaterialTheme.colorScheme.primary)
                    CircularProgressIndicator()
                }
                LoginUiState.Unreachable -> {
                    Text("Can't reach server", fontSize = 22.sp)
                    Text(
                        "Check your Wi-Fi or network, then try again.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = viewModel::retry) { Text("Retry") }
                    TextButton(onClick = onChangeServer) { Text("Change server address") }
                }
                is LoginUiState.Profiles -> ProfileGrid(s.users, viewModel::selectUser, onChangeServer)
                is LoginUiState.Pin -> Unit
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ProfileGrid(users: List<PublicUser>, onPick: (PublicUser) -> Unit, onChangeServer: () -> Unit) {
    Text("Commission", fontSize = 28.sp, color = MaterialTheme.colorScheme.primary)
    Text("Who's earning today?", fontSize = 18.sp)
    if (users.isEmpty()) {
        Text("No users yet — ask your admin", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(130.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            items(users, key = { it.id }) { u ->
                Column(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onPick(u) }.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Avatar(u, 64)
                    Text(u.name.substringBefore(' '), fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                    Text(u.role, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
    }
    TextButton(onClick = onChangeServer) { Text("Change server address") }
}

@Composable
private fun Avatar(user: PublicUser, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(parseAvatarColor(user.avatarColor)),
        contentAlignment = Alignment.Center,
    ) { Text(initials(user.name), fontSize = (size / 2.5).sp, color = Color.White) }
}

@Composable
private fun PinInfo(s: LoginUiState.Pin) {
    Avatar(s.user, 72)
    Text(s.user.name, fontSize = 22.sp)
    Text(s.user.role, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
    PinDots(s.digits.length)
    Text(
        s.error ?: " ",
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

/** Tall screens stack everything; a short, wide one (a tablet with its taskbar) puts the pad beside the name so no key is cut off. */
@Composable
private fun PinEntry(s: LoginUiState.Pin, vm: LoginViewModel) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        if (maxWidth > maxHeight && maxHeight < 640.dp) {
            androidx.compose.foundation.layout.Row(
                horizontalArrangement = Arrangement.spacedBy(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PinInfo(s)
                    TextButton(onClick = vm::back, enabled = !s.busy) { Text("← Back") }
                }
                PinPad(digits = s.digits, enabled = !s.busy, onDigit = vm::pressDigit, onBackspace = vm::backspace)
            }
        } else {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PinInfo(s)
                PinPad(digits = s.digits, enabled = !s.busy, onDigit = vm::pressDigit, onBackspace = vm::backspace)
                TextButton(onClick = vm::back, enabled = !s.busy) { Text("← Back") }
            }
        }
    }
}

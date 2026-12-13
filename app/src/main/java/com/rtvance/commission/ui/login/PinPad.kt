package com.rtvance.commission.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 4 dots showing how many digits are entered. */
@Composable
fun PinDots(filled: Int, total: Int = LoginViewModel.PIN_LENGTH) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(total) { i ->
            Box(
                Modifier.size(16.dp).clip(CircleShape).background(
                    if (i < filled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                ),
            )
        }
    }
}

/**
 * 3x3 grid, 0 bottom-middle, backspace bottom-right, blank bottom-left
 * (a 2026-07-26 PWA bug had the 0 missing).
 */
@Composable
fun PinPad(
    digits: String,
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "⌫"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (label in row) {
                    when (label) {
                        "" -> Spacer(Modifier.size(KEY_SIZE))
                        "⌫" -> Key("⌫", "key_back", enabled && digits.isNotEmpty(), onBackspace)
                        else -> Key(label, "key_$label", enabled) { onDigit(label[0]) }
                    }
                }
            }
        }
    }
}

private val KEY_SIZE = 76.dp

@Composable
private fun Key(label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(KEY_SIZE)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .alpha(if (enabled) 1f else 0.4f)
            .testTag(tag)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 28.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

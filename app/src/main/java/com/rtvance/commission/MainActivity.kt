package com.rtvance.commission

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rtvance.commission.ui.nav.AppNav
import com.rtvance.commission.ui.theme.CommissionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CommissionApp).container
        rememberChoreFrom(intent)
        setContent {
            val font by container.prefs.fontStyle.collectAsStateWithLifecycle()
            CommissionTheme(font) {
                // Surface supplies the content color, so un-styled Text is readable on the dark background.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val env = androidx.compose.runtime.remember { com.rtvance.commission.ui.chores.ChoreImageEnv(container.settings.baseUrl.orEmpty(), container.imageLoader) }
                    androidx.compose.runtime.CompositionLocalProvider(com.rtvance.commission.ui.chores.LocalChoreImages provides env) {
                        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.tappableElement))) { AppNav(container) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        rememberChoreFrom(intent)
    }

    /** A tapped notification carries the chore to open; AppNav picks it up once someone is signed in. */
    private fun rememberChoreFrom(intent: android.content.Intent?) {
        val id = intent?.getIntExtra(com.rtvance.commission.media.Alerts.EXTRA_CHORE_ID, -1) ?: -1
        if (id > 0) (application as CommissionApp).container.openChore.value = id
    }
}

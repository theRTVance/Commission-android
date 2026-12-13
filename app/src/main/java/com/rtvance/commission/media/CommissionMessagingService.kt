package com.rtvance.commission.media

import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.alertFromPush
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Firebase push. The server sends data-only messages; we draw the notification ourselves.
 * Registration with the server (POST /notifications/device-token) only succeeds once the server supports it;
 * until then the call fails quietly and the polling Background Alerts keep working.
 */
class CommissionMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val c = (application as CommissionApp).container
        c.prefs.pushToken = token
        scope.launch { Push.register(c, token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val container = (application as CommissionApp).container
        if (!container.prefs.bgAlerts.value) return
        val a = alertFromPush(message.data) ?: return
        // Held for school hours means silent too: the clip would play into a classroom.
        val speak = a.audioUrl != null && !Alerts.inSchoolNow(container.prefs)
        scope.launch {
            Alerts.deliver(container, listOf(a), refresh = false)
            if (speak) {
                // Plays on the alarm stream so it sounds even when the ringer is on vibrate; the player is kept in the companion so it survives this call.
                player = AudioPlayer(container.appContext, container.admin).also { p ->
                    kotlinx.coroutines.withTimeoutOrNull(8_000) { p.play(a.audioUrl!!, android.media.AudioAttributes.USAGE_ALARM) {} }
                }
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile var player: AudioPlayer? = null
    }
}

object Push {
    /** Fetch this install's token and tell the server about it. Safe to call after every sign-in. */
    suspend fun registerCurrent(container: com.rtvance.commission.AppContainer) {
        val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull() ?: return
        container.prefs.pushToken = token
        register(container, token)
    }

    suspend fun register(container: com.rtvance.commission.AppContainer, token: String) {
        val ok = container.admin.registerDeviceToken(token, android.os.Build.MODEL ?: "Android") is ApiResult.Ok
        // Once the server accepts the token it will push, so the 15-minute polling would only duplicate alerts.
        container.prefs.pushRegistered = ok
    }

    /** Sign-out: stop the server sending this device someone else's notifications. */
    suspend fun unregister(container: com.rtvance.commission.AppContainer) {
        container.prefs.pushToken?.let { container.admin.unregisterDeviceToken(it) }
        container.prefs.pushRegistered = false
    }
}

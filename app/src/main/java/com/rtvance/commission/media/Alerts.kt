package com.rtvance.commission.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rtvance.commission.CommissionApp
import com.rtvance.commission.MainActivity
import com.rtvance.commission.R
import com.rtvance.commission.data.repo.ApiResult
import com.rtvance.commission.domain.Alert
import com.rtvance.commission.domain.AlertCounts
import com.rtvance.commission.domain.alertsFor
import com.rtvance.commission.domain.decodeHeld
import com.rtvance.commission.domain.encodeHeld
import com.rtvance.commission.domain.schoolEnd
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * Local "push" without a push service: every ~15 minutes (Android's minimum) ask the server for the same counts the
 * in-app bell shows and post a notification when one went up. Not instant, and Android may delay it further in battery
 * saver or Doze. The server's real push is web-push only, so this is the client-side stand-in.
 */
object Alerts {
    private const val WORK = "commission-alerts"
    private const val CHANNEL = "chores"
    private const val NAG_CHANNEL = "nag"
    private const val RELEASE_WORK = "commission-alerts-release"
    private val gate = kotlinx.coroutines.sync.Mutex()
    const val EXTRA_CHORE_ID = "choreId"

    /** Starts (or stops) the periodic check. Safe to call on every launch. */
    fun sync(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) { wm.cancelUniqueWork(WORK); return }
        val request = PeriodicWorkRequestBuilder<AlertWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** True while the signed-in user is inside a school window (from the settings saved at sign-in). */
    fun inSchoolNow(prefs: com.rtvance.commission.data.settings.Preferences): Boolean {
        val o = prefs.schoolSettings?.takeIf { it.isNotBlank() }
            ?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) as? kotlinx.serialization.json.JsonObject }.getOrNull() }
        return com.rtvance.commission.domain.isSchoolTime(o, java.time.ZonedDateTime.now())
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * Shows [alerts] unless the signed-in user is in school hours; then they are held and shown by the first delivery after
     * school ends. [refresh] re-reads the school settings from the server first (falls back to the last copy when offline).
     */
    suspend fun deliver(container: com.rtvance.commission.AppContainer, alerts: List<Alert>, refresh: Boolean = true) = gate.withLock {
        val prefs = container.prefs
        if (refresh) {
            val me = (container.auth.currentUser() as? ApiResult.Ok)?.value
            if (me != null) prefs.schoolSettings = me.notificationSettings?.toString() ?: ""
        }
        val settings = prefs.schoolSettings?.takeIf { it.isNotBlank() }
            ?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it) as? kotlinx.serialization.json.JsonObject }.getOrNull() }
        val pending = (decodeHeld(prefs.heldAlerts).filter { h -> alerts.none { it.id == h.id } }) + alerts
        val now = java.time.ZonedDateTime.now()
        val ends = schoolEnd(settings, now)
        if (ends != null) {
            prefs.heldAlerts = encodeHeld(pending)
            // Show them the minute school ends rather than waiting for the next 15-minute check.
            val delay = java.time.Duration.between(now, ends).toMillis() + 5_000
            WorkManager.getInstance(container.appContext).enqueueUniqueWork(
                RELEASE_WORK, androidx.work.ExistingWorkPolicy.REPLACE,
                androidx.work.OneTimeWorkRequestBuilder<ReleaseWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
            )
            return@withLock
        }
        prefs.heldAlerts = null
        notify(container.appContext, pending)
    }

    @android.annotation.SuppressLint("MissingPermission") // guarded by canNotify() just below
    fun notify(context: Context, alerts: List<Alert>) {
        if (alerts.isEmpty() || !canNotify(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Chores", NotificationManager.IMPORTANCE_DEFAULT))
            // Nags are meant to be noticed: high importance and the PWA's nag sound.
            nm.createNotificationChannel(NotificationChannel(NAG_CHANNEL, "Nags", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(
                    android.net.Uri.parse("android.resource://${context.packageName}/${R.raw.nag}"),
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build(),
                )
            })
        }
        val largeIcon = BitmapFactory.decodeResource(context.resources, R.drawable.ic_notify_large)
        alerts.forEach { a ->
            val tap = Intent(context, MainActivity::class.java).apply { a.choreId?.let { putExtra(EXTRA_CHORE_ID, it) } }
            val open = PendingIntent.getActivity(context, a.id, tap, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(context, if (a.type == "nag") NAG_CHANNEL else CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_notify).setLargeIcon(largeIcon).setColor(0xFF2563EB.toInt()).setContentTitle(a.title).setContentText(a.text)
                .setContentIntent(open).setAutoCancel(true).build()
            runCatching { NotificationManagerCompat.from(context).notify(a.id, n) }
        }
    }
}

class AlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as CommissionApp).container
        if (!container.prefs.bgAlerts.value) return Result.success()
        if (container.prefs.pushRegistered) { // the server pushes now; polling would double up, but alerts held for school go out here
            Alerts.deliver(container, emptyList()) // also keeps the school-hours settings fresh
            return Result.success()
        }
        // Offline, off the home network, or signed out: nothing to say; the next period tries again.
        Alerts.deliver(container, emptyList()) // refreshes the school settings and releases anything held
        val summary = (container.admin.notificationSummary() as? ApiResult.Ok)?.value ?: return Result.success()
        val now = AlertCounts.from(summary)
        val prev = AlertCounts.decode(container.prefs.alertBaseline)
        container.prefs.alertBaseline = now.encode()
        Alerts.deliver(container, alertsFor(prev, now), refresh = false)
        return Result.success()
    }
}

/** Fires when school ends to show what was held back. */
class ReleaseWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Alerts.deliver((applicationContext as CommissionApp).container, emptyList())
        return Result.success()
    }
}

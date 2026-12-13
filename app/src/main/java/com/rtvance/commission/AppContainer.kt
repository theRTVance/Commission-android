package com.rtvance.commission

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.rtvance.commission.data.api.buildApi
import com.rtvance.commission.data.net.AdminLog
import com.rtvance.commission.data.net.AuthEvents
import com.rtvance.commission.data.net.PersistentCookieJar
import com.rtvance.commission.data.net.buildHttpClient
import com.rtvance.commission.data.repo.AuthRepository
import com.rtvance.commission.data.repo.AdminRepository
import com.rtvance.commission.data.repo.BankRepository
import com.rtvance.commission.data.repo.ChoreRepository
import com.rtvance.commission.data.session.ChoreChanges
import com.rtvance.commission.data.session.UserSession
import com.rtvance.commission.data.settings.EncryptedKeyValueStore
import com.rtvance.commission.data.settings.Preferences
import com.rtvance.commission.data.settings.ServerSettings

/** Manual DI (ruling: no Hilt; AGP 9 annotation-processing risk). One instance per process. */
class AppContainer(context: Context) {
    val appContext = context.applicationContext

    init { com.rtvance.commission.media.MarkupBitmaps.configure(appContext) }
    private val secureStore = EncryptedKeyValueStore(appContext)
    val settings = ServerSettings(secureStore)
    val prefs = Preferences(secureStore)
    val events = AuthEvents()
    val session = UserSession()
    /** A chore to open (from tapping a notification); AppNav opens it once someone is signed in, then clears it. */
    val openChore = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
    /** Set by Quick Reject: the chore detail with this id opens its rejection reason box focused, then clears it. */
    val rejectOnOpen = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
    /** A predefined task a parent picked; the Create Chore form consumes it once and pre-fills from it. */
    @Volatile var pendingTemplate: com.rtvance.commission.data.model.PredefinedChore? = null
    val changes = ChoreChanges()
    val cookieJar = PersistentCookieJar(secureStore)
    val log = AdminLog(enabled = { prefs.devMode.value })
    val httpClient = buildHttpClient(settings, events, cookieJar, log)
    private val api = buildApi(httpClient)
    val auth = AuthRepository(api, cookieJar)
    val chores = ChoreRepository(api)
    val bank = BankRepository(api)
    val predefined = com.rtvance.commission.data.repo.PredefinedRepository(api)
    val bulk = com.rtvance.commission.data.repo.BulkRepository(api)
    val bulkDraft = com.rtvance.commission.data.repo.BulkDraftStore(java.io.File(appContext.cacheDir, "bulk/draft.json"))
    val admin = AdminRepository(api)
    val sync = com.rtvance.commission.data.repo.SyncRepository(api)
    val tts = com.rtvance.commission.data.repo.TtsRepository(api)
    val speaker by lazy { com.rtvance.commission.media.Speaker(appContext, tts) { prefs.grandpaVoice.value } }
    val audio by lazy { com.rtvance.commission.media.AudioPlayer(appContext, admin) }

    /** Coil must use the same OkHttp client so image requests carry the session cookie. */
    private val imageLoaderHolder = lazy {
        ImageLoader.Builder(appContext)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { httpClient })) }
            // Smaller picture cache on weak tablets (heap class under 192 MB): they are the ones that run out of memory.
            .memoryCache {
                val am = appContext.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                coil3.memory.MemoryCache.Builder().maxSizePercent(appContext, if (am.memoryClass < 192) 0.10 else 0.25).build()
            }
            .build()
    }
    val imageLoader: ImageLoader get() = imageLoaderHolder.value

    /** Android asks apps to give memory back (for example while the camera app is open): drop the cached pictures. */
    fun trimImageMemory() {
        if (imageLoaderHolder.isInitialized()) runCatching { imageLoaderHolder.value.memoryCache?.clear() }
    }

    /** Sign-out: delete the private files (statements, exports, camera shots, voice clips) and cached photos. */
    suspend fun wipePrivateCache() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        listOf("statements", "exports", "camera", "audio", "bulk").forEach { java.io.File(appContext.cacheDir, it).deleteRecursively() }
        runCatching { imageLoader.diskCache?.clear(); imageLoader.memoryCache?.clear() }
        Unit
    }
}

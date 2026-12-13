package com.rtvance.commission.data.net

import com.rtvance.commission.data.settings.ServerSettings
import java.io.IOException
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

/** Points every request at the configured server, so the first-run setting can change at runtime. */
class HostInterceptor(private val settings: ServerSettings) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val base = settings.baseHttpUrl ?: throw IOException("Server address not set")
        val url = chain.request().url.newBuilder()
            .scheme(base.scheme).host(base.host).port(base.port).build()
        return chain.proceed(chain.request().newBuilder().url(url).build())
    }
}

class DeviceKeyInterceptor(private val settings: ServerSettings) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val key = settings.deviceKey ?: return chain.proceed(chain.request())
        return chain.proceed(chain.request().newBuilder().header("X-Device-Key", key).build())
    }
}

class AuthEventInterceptor(private val events: AuthEvents) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.code == 401) {
            val err = parseApiError(401, response.peekBody(4096).string())
            when {
                err.code == "DEVICE_REQUIRED" -> events.emit(AuthEvent.DeviceRequired)
                err.error == "Session expired" -> events.emit(AuthEvent.SessionExpired)
            }
        }
        return response
    }
}

fun buildHttpClient(settings: ServerSettings, events: AuthEvents, jar: CookieJar, log: AdminLog? = null): OkHttpClient =
    OkHttpClient.Builder()
        .cookieJar(jar)
        .addInterceptor(TimeoutInterceptor())
        .addInterceptor(HostInterceptor(settings))
        .addInterceptor(DeviceKeyInterceptor(settings))
        .addInterceptor(AuthEventInterceptor(events))
        .apply { if (log != null) addInterceptor(LogInterceptor(log)) }
        .build()

package eu.kanade.tachiyomi.network

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.CookieJar
import java.io.File
import java.util.concurrent.TimeUnit

class NetworkHelper(
    context: Context?,
    private val preferences: NetworkPreferences,
) {
    val cookieJar: CookieJar = CookieJar.NO_COOKIES

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val nonCloudflareClient: OkHttpClient = client

    @Deprecated("The regular client handles Cloudflare by default")
    val cloudflareClient: OkHttpClient = client

    fun defaultUserAgentProvider(): String {
        return preferences.defaultUserAgent().get()
    }
}

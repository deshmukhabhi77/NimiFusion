// NimiFusion: adapted from reviewed Nimivue donor; flush persistent WebView cookies.
package eu.kanade.tachiyomi.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class AndroidCookieJar : CookieJar {
    private val manager = CookieManager.getInstance()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { manager.setCookie(url.toString(), it.toString()) }
        manager.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = get(url)

    fun get(url: HttpUrl): List<Cookie> = manager.getCookie(url.toString())
        ?.split(';')?.mapNotNull { Cookie.parse(url, it.trim()) }.orEmpty()

    fun remove(url: HttpUrl, cookieNames: List<String>? = null, maxAge: Int = -1): Int {
        val names = manager.getCookie(url.toString())?.split(';')
            ?.map { it.substringBefore('=').trim() }
            ?.filter { cookieNames == null || it in cookieNames }.orEmpty()
        names.forEach { manager.setCookie(url.toString(), "$it=;Max-Age=$maxAge") }
        manager.flush()
        return names.size
    }

    fun removeAll() {
        manager.removeAllCookies { manager.flush() }
    }
}

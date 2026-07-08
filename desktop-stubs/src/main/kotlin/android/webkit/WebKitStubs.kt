package android.webkit

import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Message
import android.view.View

open class WebView(context: Context) : View(context) {
    val settings: WebSettings = WebSettings()
    var webViewClient: WebViewClient = WebViewClient()
    var webChromeClient: WebChromeClient? = null

    fun loadUrl(url: String) = Unit
    fun loadUrl(url: String, additionalHttpHeaders: Map<String, String>) = Unit
    fun loadData(data: String, mimeType: String?, encoding: String?) = Unit
    fun loadDataWithBaseURL(
        baseUrl: String?,
        data: String,
        mimeType: String?,
        encoding: String?,
        historyUrl: String?,
    ) = Unit
    fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
        resultCallback?.onReceiveValue(null)
    }
    fun addJavascriptInterface(obj: Any, interfaceName: String) = Unit
    fun removeJavascriptInterface(name: String) = Unit
    fun stopLoading() = Unit
    fun reload() = Unit
    fun clearCache(includeDiskFiles: Boolean) = Unit
    fun clearHistory() = Unit
    fun destroy() = Unit
    fun canGoBack(): Boolean = false
    fun goBack() = Unit
    fun getUrl(): String? = null

    companion object {
        fun setWebContentsDebuggingEnabled(enabled: Boolean) = Unit
    }
}

open class WebViewClient {
    open fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = false
    open fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
    open fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) = Unit
    open fun onPageFinished(view: WebView?, url: String?) = Unit
    open fun onLoadResource(view: WebView?, url: String?) = Unit
    open fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) = Unit
    open fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) = Unit
    open fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?,
    ) = Unit
    open fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
        handler?.cancel()
    }
}

open class WebChromeClient {
    open fun onProgressChanged(view: WebView?, newProgress: Int) = Unit
    open fun onReceivedTitle(view: WebView?, title: String?) = Unit
    open fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?,
    ): Boolean = false
}

class WebSettings {
    var javaScriptEnabled: Boolean = false
    var domStorageEnabled: Boolean = false
    var databaseEnabled: Boolean = false
    var useWideViewPort: Boolean = false
    var loadWithOverviewMode: Boolean = false
    var userAgentString: String? = null
    var cacheMode: Int = LOAD_DEFAULT
    var mixedContentMode: Int = MIXED_CONTENT_NEVER_ALLOW

    companion object {
        const val LOAD_DEFAULT = -1
        const val LOAD_NO_CACHE = 2
        const val MIXED_CONTENT_ALWAYS_ALLOW = 0
        const val MIXED_CONTENT_NEVER_ALLOW = 1

        fun getDefaultUserAgent(context: Context): String {
            return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) KitsuXDesktop/1.0 Safari/537.36"
        }
    }
}

class CookieManager private constructor() {
    private val cookies = mutableMapOf<String, String>()

    fun setAcceptCookie(accept: Boolean) = Unit
    fun acceptCookie(): Boolean = true
    fun setAcceptThirdPartyCookies(webview: WebView?, accept: Boolean) = Unit
    fun acceptThirdPartyCookies(webview: WebView?): Boolean = true
    fun setCookie(url: String?, value: String?) {
        if (!url.isNullOrBlank() && !value.isNullOrBlank()) cookies[url] = value
    }
    fun getCookie(url: String?): String? = cookies[url]
    fun removeAllCookies(callback: ValueCallback<Boolean>?) {
        cookies.clear()
        callback?.onReceiveValue(true)
    }
    fun removeSessionCookies(callback: ValueCallback<Boolean>?) {
        callback?.onReceiveValue(true)
    }
    fun flush() = Unit

    companion object {
        private val instance = CookieManager()
        fun getInstance(): CookieManager = instance
    }
}

interface WebResourceRequest {
    fun getUrl(): android.net.Uri?
    fun isForMainFrame(): Boolean = true
    fun isRedirect(): Boolean = false
    fun hasGesture(): Boolean = false
    fun getMethod(): String = "GET"
    fun getRequestHeaders(): Map<String, String> = emptyMap()
}

open class WebResourceError {
    open fun getErrorCode(): Int = 0
    open fun getDescription(): CharSequence = ""
}

open class WebResourceResponse(
    val mimeType: String?,
    val encoding: String?,
    val statusCode: Int = 200,
    val reasonPhrase: String? = "OK",
    val responseHeaders: Map<String, String>? = emptyMap(),
    val data: java.io.InputStream? = null,
)

open class SslErrorHandler {
    open fun proceed() = Unit
    open fun cancel() = Unit
}

fun interface ValueCallback<T> {
    fun onReceiveValue(value: T?)
}

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class JavascriptInterface

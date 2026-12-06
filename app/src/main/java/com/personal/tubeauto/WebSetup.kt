package com.personal.tubeauto

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URLEncoder

/** ตั้งค่า WebView ที่ใช้ร่วมกันทั้งหน้าจอโทรศัพท์และหน้าจอรถ (cookie ล็อกอินใช้ร่วมกัน) */
object WebSetup {
    const val HOME = "https://m.youtube.com/"

    /** URL ล่าสุดที่เปิด ใช้เปิดต่อเมื่อจอรถถูกสร้างใหม่ */
    @Volatile
    var lastUrl: String = HOME

    fun searchUrl(query: String): String =
        HOME + "results?search_query=" + URLEncoder.encode(query, "UTF-8")

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(webView: WebView) {
        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        // ตัดเครื่องหมายที่บอกว่าเป็น WebView ออก เพื่อให้หน้าล็อกอิน Google ยอมรับมากขึ้น
        s.userAgentString = s.userAgentString
            .replace("; wv", "")
            .replace(Regex("Version/\\d+(\\.\\d+)* "), "")

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)
    }

    fun client(onLoaded: (WebView) -> Unit = {}): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // ไม่ให้เด้งไปเปิดแอปอื่น (intent://, vnd.youtube:// ฯลฯ) อยู่ในหน้าเว็บอย่างเดียว
            val scheme = request.url.scheme ?: return true
            return scheme != "http" && scheme != "https"
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (url != null && url.startsWith("http")) lastUrl = url
        }

        override fun onPageFinished(view: WebView, url: String?) {
            CookieManager.getInstance().flush()
            onLoaded(view)
        }
    }
}

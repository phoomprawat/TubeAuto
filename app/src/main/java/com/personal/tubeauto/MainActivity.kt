package com.personal.tubeauto

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * หน้าจอบนโทรศัพท์: ใช้ล็อกอินบัญชี YouTube Premium และขอสิทธิ์ตำแหน่ง
 * (cookie ล็อกอินจะถูกใช้ต่อบนจอรถ)
 */
class MainActivity : Activity() {

    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (12 * resources.displayMetrics.density).toInt()

        val info = TextView(this).apply {
            text = "1) ล็อกอินบัญชี YouTube Premium ในหน้าเว็บด้านล่าง (กดรูปโปรไฟล์ > ลงชื่อเข้าใช้)\n" +
                "2) กดอนุญาตตำแหน่ง (ใช้ตรวจว่ารถจอดอยู่)\n" +
                "3) เปิด Android Auto ในรถ แล้วเลือกแอป TubeAuto"
            setPadding(pad, pad, pad, pad / 2)
        }
        val perm = Button(this).apply {
            text = "อนุญาตตำแหน่ง"
            setOnClickListener { askLocation() }
        }

        web = WebView(this)
        WebSetup.configure(web)
        web.webViewClient = WebSetup.client()
        web.webChromeClient = WebChromeClient()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(info)
            addView(perm)
            addView(
                web,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            )
        }
        setContentView(column)

        web.loadUrl(WebSetup.lastUrl)
        askLocation()
    }

    private fun askLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                1
            )
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onPause() {
        web.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}

package com.personal.tubeauto

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.car.app.SurfaceContainer

/**
 * วาด WebView (m.youtube.com) ลงบน Surface ที่ Android Auto ให้มา
 * วิธีการ: Surface -> VirtualDisplay -> Presentation -> FrameLayout[WebView, ป้ายล็อก]
 * ทุกเมธอดต้องเรียกบน main thread
 */
class CarWebSurface(private val context: Context) {

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var root: FrameLayout? = null
    private var webView: WebView? = null
    private var lockView: TextView? = null
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var density = 1f
    private var locked = true
    private var lockReason = ""

    private fun match() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )

    fun attach(container: SurfaceContainer) {
        val surface = container.surface ?: return
        if (container.width <= 0 || container.height <= 0) return
        release()

        surfaceWidth = container.width
        surfaceHeight = container.height
        density = (container.dpi / 160f).coerceAtLeast(0.5f)

        try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val vd = dm.createVirtualDisplay(
                "TubeAuto", container.width, container.height, container.dpi, surface, 0
            )
            virtualDisplay = vd

            val p = Presentation(context, vd.display)
            val ctx = p.context

            val frame = FrameLayout(ctx)
            frame.setBackgroundColor(Color.BLACK)

            val wv = WebView(ctx)
            WebSetup.configure(wv)
            wv.webViewClient = WebSetup.client()
            wv.webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                    showCustom(view, callback)
                }

                override fun onHideCustomView() {
                    hideCustom()
                }
            }
            frame.addView(wv, match())

            val lv = TextView(ctx)
            lv.setBackgroundColor(Color.BLACK)
            lv.setTextColor(Color.WHITE)
            lv.textSize = 24f
            lv.gravity = Gravity.CENTER
            val pad = (32 * density).toInt()
            lv.setPadding(pad, pad, pad, pad)
            frame.addView(lv, match())

            p.setContentView(frame)
            p.show()

            presentation = p
            root = frame
            webView = wv
            lockView = lv

            wv.loadUrl(WebSetup.lastUrl)
            applyLock()
        } catch (e: Exception) {
            Log.e(TAG, "attach failed", e)
            release()
        }
    }

    fun release() {
        hideCustom()
        try {
            presentation?.dismiss()
        } catch (e: Exception) {
            Log.w(TAG, "dismiss failed", e)
        }
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.destroy()
        }
        virtualDisplay?.release()
        presentation = null
        virtualDisplay = null
        root = null
        webView = null
        lockView = null
    }

    /** พื้นที่ที่ไม่โดนปุ่มของ Android Auto บัง */
    fun setVisibleArea(area: Rect) {
        val r = root ?: return
        if (area.isEmpty) return
        r.setPadding(
            area.left.coerceAtLeast(0),
            area.top.coerceAtLeast(0),
            (surfaceWidth - area.right).coerceAtLeast(0),
            (surfaceHeight - area.bottom).coerceAtLeast(0)
        )
    }

    // ---------- การสัมผัสจากจอรถ ----------

    fun tap(x: Float, y: Float) {
        if (locked) return
        val r = root ?: return
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        r.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0)
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        r.dispatchTouchEvent(up)
        up.recycle()
    }

    fun scroll(distanceX: Float, distanceY: Float) {
        if (locked || customView != null) return
        js("window.scrollBy(${distanceX / density}, ${distanceY / density});")
    }

    fun fling(velocityX: Float, velocityY: Float) {
        if (locked || customView != null) return
        val dx = -velocityX * 0.3f / density
        val dy = -velocityY * 0.3f / density
        js("window.scrollBy({left: $dx, top: $dy, behavior: 'smooth'});")
    }

    // ---------- ปุ่มบนจอรถ ----------

    fun back() {
        if (customView != null) {
            hideCustom()
            return
        }
        webView?.let { if (it.canGoBack()) it.goBack() }
    }

    fun load(url: String) {
        WebSetup.lastUrl = url
        webView?.loadUrl(url)
    }

    // ---------- ล็อกเมื่อรถเคลื่อนที่ ----------

    /**
     * เรียกทุก 1 วินาที
     * ขณะรถวิ่ง: ซ่อนภาพด้วยจอดำและไม่รับการแตะ แต่ "เสียงเล่นต่อ" (โหมดฟังอย่างเดียว)
     */
    fun setLocked(lock: Boolean, reason: String) {
        if (lock == locked && reason == lockReason) return
        locked = lock
        lockReason = reason
        applyLock()
    }

    private fun applyLock() {
        lockView?.let {
            it.text = "ซ่อนภาพขณะรถวิ่ง เสียงยังเล่นต่อ\n" +
                "ใช้ปุ่ม เล่น/หยุด ด้านขวาได้\n" +
                "จอดรถแล้วภาพจะกลับมาเอง\n\n($lockReason)"
            it.visibility = if (locked) View.VISIBLE else View.GONE
        }
    }

    /** เล่น/หยุด ใช้ได้ทั้งตอนจอดและตอนรถวิ่ง */
    fun togglePlay() {
        js(
            "(function(){var v=document.querySelector('video');" +
                "if(v){if(v.paused){v.play();}else{v.pause();}}})();"
        )
    }

    // ---------- วิดีโอเต็มจอ ----------

    private fun showCustom(view: View, callback: WebChromeClient.CustomViewCallback) {
        val r = root
        if (r == null || locked) {
            callback.onCustomViewHidden()
            return
        }
        hideCustom()
        customView = view
        customCallback = callback
        r.addView(view, 1, match()) // อยู่เหนือ WebView แต่ใต้ป้ายล็อก
        webView?.visibility = View.INVISIBLE
    }

    private fun hideCustom() {
        val v = customView ?: return
        root?.removeView(v)
        customView = null
        webView?.visibility = View.VISIBLE
        val cb = customCallback
        customCallback = null
        cb?.onCustomViewHidden()
    }

    private fun js(code: String) {
        webView?.evaluateJavascript(code, null)
    }

    companion object {
        private const val TAG = "TubeAuto"
    }
}

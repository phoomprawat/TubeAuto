package com.personal.tubeauto

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarInfo
import androidx.car.app.hardware.info.Speed
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.core.graphics.drawable.IconCompat
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/** หน้าจอหลักบนรถ: วาดเว็บ YouTube เต็มจอ + ปุ่ม ค้นหา / ย้อนกลับ / หน้าแรก */
class TubeScreen(carContext: CarContext) : Screen(carContext) {

    private val main = Handler(Looper.getMainLooper())
    private val web = CarWebSurface(carContext)

    private var carInfo: CarInfo? = null
    private var locationManager: LocationManager? = null

    private val speedListener = OnCarDataAvailableListener<Speed> { speed ->
        val cv = speed.rawSpeedMetersPerSecond
        val v = cv.value
        if (cv.status == CarValue.STATUS_SUCCESS && v != null) {
            ParkingState.onCarSpeed(v)
        } else {
            ParkingState.carNote = "รถไม่ส่งข้อมูลความเร็ว"
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.hasSpeed()) ParkingState.onGpsSpeed(location.speed)
        }

        // ต้อง override ไว้สำหรับ Android 10 ลงไป
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {
            ParkingState.gpsNote = "GPS ปิดอยู่"
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            web.setLocked(!ParkingState.isParked(), ParkingState.describe())
            main.postDelayed(this, 1000L)
        }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            onMain { web.attach(surfaceContainer) }
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            onMain { web.release() }
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            val copy = Rect(visibleArea)
            onMain { web.setVisibleArea(copy) }
        }

        override fun onClick(x: Float, y: Float) {
            onMain { web.tap(x, y) }
        }

        override fun onScroll(distanceX: Float, distanceY: Float) {
            onMain { web.scroll(distanceX, distanceY) }
        }

        override fun onFling(velocityX: Float, velocityY: Float) {
            onMain { web.fling(velocityX, velocityY) }
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) = start()
            override fun onDestroy(owner: LifecycleOwner) = stop()
        })
    }

    private fun start() {
        ParkingState.reset()
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
        startCarSpeed()
        startGps()
        main.post(tick)
    }

    private fun stop() {
        main.removeCallbacks(tick)
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
        } catch (e: Exception) {
            Log.w(TAG, "clear surface callback failed", e)
        }
        try {
            carInfo?.removeSpeedListener(speedListener)
        } catch (e: Exception) {
            Log.w(TAG, "remove speed listener failed", e)
        }
        locationManager?.removeUpdates(locationListener)
        carInfo = null
        locationManager = null
        web.release()
    }

    private fun startCarSpeed() {
        try {
            val info = carContext.getCarService(CarHardwareManager::class.java).carInfo
            info.addSpeedListener(ContextCompat.getMainExecutor(carContext), speedListener)
            carInfo = info
        } catch (e: Exception) {
            Log.w(TAG, "car speed unavailable", e)
            ParkingState.carNote = "รถไม่ส่งข้อมูลความเร็ว"
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        val granted = ContextCompat.checkSelfPermission(
            carContext, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            ParkingState.gpsNote = "ยังไม่ได้อนุญาตตำแหน่งในแอปบนโทรศัพท์"
            return
        }
        try {
            val lm = carContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper()
            )
            locationManager = lm
        } catch (e: Exception) {
            Log.w(TAG, "gps unavailable", e)
            ParkingState.gpsNote = "ใช้ GPS ไม่ได้"
        }
    }

    private fun icon(resId: Int): CarIcon =
        CarIcon.Builder(IconCompat.createWithResource(carContext, resId)).build()

    override fun onGetTemplate(): Template {
        val search = Action.Builder()
            .setIcon(icon(R.drawable.ic_search))
            .setOnClickListener {
                screenManager.push(SearchScreen(carContext) { q -> web.load(WebSetup.searchUrl(q)) })
            }
            .build()
        val back = Action.Builder()
            .setIcon(icon(R.drawable.ic_back))
            .setOnClickListener { web.back() }
            .build()
        val home = Action.Builder()
            .setIcon(icon(R.drawable.ic_home))
            .setOnClickListener { web.load(WebSetup.HOME) }
            .build()
        val playPause = Action.Builder()
            .setIcon(icon(R.drawable.ic_play_pause))
            .setOnClickListener { web.togglePlay() }
            .build()

        return NavigationTemplate.Builder()
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(playPause)
                    .addAction(search)
                    .addAction(back)
                    .addAction(home)
                    .build()
            )
            .setMapActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.PAN) // เปิดโหมดเลื่อนหน้าจอ (scroll)
                    .build()
            )
            .build()
    }

    companion object {
        private const val TAG = "TubeAuto"
    }
}

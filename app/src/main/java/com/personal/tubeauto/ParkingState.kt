package com.personal.tubeauto

import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ตัดสินว่ารถจอดอยู่หรือไม่
 * 1) ใช้ความเร็วจากรถ (Android Auto ส่งมาเมื่อค่าเปลี่ยน) เป็นหลัก
 * 2) ถ้ารถไม่ส่งความเร็ว ใช้ความเร็วจาก GPS ของโทรศัพท์
 * 3) ถ้าไม่มีข้อมูลเลย = ถือว่ากำลังวิ่ง (ล็อกไว้ก่อน เพื่อความปลอดภัย)
 */
object ParkingState {
    private const val CAR_PARKED_MPS = 0.3f   // ~1 กม./ชม.
    private const val GPS_PARKED_MPS = 1.4f   // ~5 กม./ชม. (GPS มีค่าคลาดเคลื่อนตอนจอด)
    private const val GPS_FRESH_MS = 5_000L

    @Volatile private var carSpeed = 0f
    @Volatile private var hasCarSpeed = false
    @Volatile private var gpsSpeed = 0f
    @Volatile private var gpsTime = 0L

    @Volatile var carNote = "ยังไม่ได้รับความเร็วจากรถ"
    @Volatile var gpsNote = "ยังไม่มีสัญญาณ GPS"

    fun onCarSpeed(metersPerSecond: Float) {
        carSpeed = abs(metersPerSecond)
        hasCarSpeed = true
    }

    fun onGpsSpeed(metersPerSecond: Float) {
        gpsSpeed = abs(metersPerSecond)
        gpsTime = SystemClock.elapsedRealtime()
    }

    fun reset() {
        hasCarSpeed = false
        gpsTime = 0L
        carNote = "ยังไม่ได้รับความเร็วจากรถ"
        gpsNote = "ยังไม่มีสัญญาณ GPS"
    }

    private fun gpsFresh(): Boolean =
        gpsTime != 0L && SystemClock.elapsedRealtime() - gpsTime < GPS_FRESH_MS

    fun isParked(): Boolean {
        if (hasCarSpeed) return carSpeed < CAR_PARKED_MPS
        if (gpsFresh()) return gpsSpeed < GPS_PARKED_MPS
        return false
    }

    private fun kmh(mps: Float) = (mps * 3.6f).roundToInt()

    fun describe(): String {
        val car = if (hasCarSpeed) "ความเร็วจากรถ ${kmh(carSpeed)} กม./ชม." else carNote
        val gps = if (gpsFresh()) "GPS ${kmh(gpsSpeed)} กม./ชม." else gpsNote
        return "$car · $gps"
    }
}

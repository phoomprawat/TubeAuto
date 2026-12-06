package com.personal.tubeauto

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/** จุดเริ่มของแอปบน Android Auto */
class TubeCarAppService : CarAppService() {

    // ติดตั้งใช้เองส่วนตัว จึงยอมรับทุก host (ต้องเปิด Unknown sources ใน Android Auto)
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = TubeSession()
}

class TubeSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen = TubeScreen(carContext)
}

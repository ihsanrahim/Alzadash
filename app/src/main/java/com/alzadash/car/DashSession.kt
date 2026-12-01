package com.alzadash.car

import android.content.Intent
import android.content.pm.PackageManager
import androidx.car.app.versioning.CarAppApiLevels
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.Speed
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.alzadash.core.Chime
import com.alzadash.core.Prefs
import com.alzadash.core.TripTracker

class DashSession : Session() {
    private var surface: CarSurface? = null
    private var speedListener: OnCarDataAvailableListener<Speed>? = null
    private var askedSpeed = false

    override fun onCreateScreen(intent: Intent): Screen {
        val s = CarSurface(carContext)
        surface = s
        TripTracker.start(carContext)
        attachCarSpeed()
        // 4.20: chime or own sound, travel dua (shown on the car screen), spoken greeting.
        com.alzadash.core.Welcome.run(carContext, showText = { t -> DashboardView.showBanner(t) })

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                detachCarSpeed()
                // 4.19: Android Auto disconnected, so the car has probably been parked.
                try { com.alzadash.core.Parking.onCarDisconnected(carContext) } catch (_: Exception) {}
                surface?.release()
                surface = null
                TripTracker.stop()
            }
        })
        return DashScreen(carContext, s)
    }

    /** Uses the car's own speed sensor when Android Auto shares it; GPS is the fallback. */
    private fun attachCarSpeed() {
        val perm = "com.google.android.gms.permission.CAR_SPEED"
        if (ContextCompat.checkSelfPermission(carContext, perm) != PackageManager.PERMISSION_GRANTED && !askedSpeed) {
            askedSpeed = true
            // Shows Android's "allow car speed" question on the phone; listens once it's allowed.
            try {
                carContext.requestPermissions(listOf(perm)) { granted, _ ->
                    if (perm in granted) { detachCarSpeed(); attachCarSpeed() }
                }
            } catch (_: Exception) {
            }
        }
        try {
            if (carContext.carAppApiLevel < CarAppApiLevels.LEVEL_3) return
            val info = carContext.getCarService(CarHardwareManager::class.java).carInfo
            val listener = OnCarDataAvailableListener<Speed> { speed ->
                val v = speed.displaySpeedMetersPerSecond
                if (v.status == CarValue.STATUS_SUCCESS) v.value?.let { TripTracker.onCarSpeed(it) }
            }
            info.addSpeedListener(ContextCompat.getMainExecutor(carContext), listener)
            speedListener = listener
        } catch (_: Exception) {
        }
    }

    private fun detachCarSpeed() {
        val listener = speedListener ?: return
        try {
            carContext.getCarService(CarHardwareManager::class.java).carInfo.removeSpeedListener(listener)
        } catch (_: Exception) {
        }
        speedListener = null
    }
}

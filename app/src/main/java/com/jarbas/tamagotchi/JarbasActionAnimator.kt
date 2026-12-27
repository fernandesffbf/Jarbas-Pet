package com.jarbas.tamagotchi

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

enum class BodyState {
    IDLE,
    WALKING,
    EATING,
    DRINKING,
    SLEEPING,
    VOMITING,
    THROWING,
    CLEANING
}

class JarbasActionAnimator {

    var bodyState: BodyState = BodyState.IDLE
        private set

    var animProgress: Float = 0f
        private set

    private var actionElapsedMs = 0L
    private var actionDurationMs = 1200L

    fun trigger(state: BodyState, durationMs: Long = 1200L) {
        bodyState = state
        actionDurationMs = durationMs.coerceAtLeast(300L)
        actionElapsedMs = 0L
        animProgress = 0f
    }

    fun advance(deltaMs: Long) {
        if (bodyState == BodyState.IDLE || bodyState == BodyState.SLEEPING) {
            animProgress = ((animProgress + deltaMs / 1800f) % 1f)
            return
        }
        actionElapsedMs += deltaMs
        animProgress = (actionElapsedMs.toFloat() / actionDurationMs.toFloat()).coerceIn(0f, 1f)
        if (actionElapsedMs >= actionDurationMs) {
            bodyState = BodyState.IDLE
            animProgress = 0f
        }
    }

    fun scaleFactor(): Pair<Float, Float> = when (bodyState) {
        BodyState.EATING, BodyState.DRINKING -> {
            val pulse = kotlin.math.sin(animProgress * Math.PI * 4.0).toFloat() * 0.08f
            (1f + pulse) to (1f - pulse)
        }
        BodyState.THROWING -> {
            val kick = kotlin.math.sin(animProgress * Math.PI).toFloat() * 0.16f
            (1f + kick) to (1f - kick * 0.6f)
        }
        BodyState.SLEEPING -> 1.04f to 0.94f
        else -> 1f to 1f
    }
}

class ShakeDetector(
    private val cooldownMs: Long = 1400L,
    private val thresholdG: Float = 2.6f,
    private val onShake: () -> Unit
) : SensorEventListener {

    private var lastShakeAtMs = 0L
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val alpha = 0.8f
        gravityX = alpha * gravityX + (1f - alpha) * event.values[0]
        gravityY = alpha * gravityY + (1f - alpha) * event.values[1]
        gravityZ = alpha * gravityZ + (1f - alpha) * event.values[2]

        val lx = event.values[0] - gravityX
        val ly = event.values[1] - gravityY
        val lz = event.values[2] - gravityZ
        val gForce = sqrt(lx * lx + ly * ly + lz * lz) / SensorManager.GRAVITY_EARTH

        val now = System.currentTimeMillis()
        if (gForce >= thresholdG && now - lastShakeAtMs >= cooldownMs) {
            lastShakeAtMs = now
            onShake()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

package com.jarbas.tamagotchi

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import java.util.concurrent.Executors

class OverlayService : Service() {

    private val io = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var wm: WindowManager
    private lateinit var bridge: OverlayControllerBridge
    private lateinit var engine: JarbasAutonomousEngine
    private lateinit var voice: JarbasVoiceSession
    private lateinit var sensorManager: SensorManager
    private lateinit var shakeDetector: ShakeDetector

    private var bubbleView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var initX = 0
    private var initY = 0

    private val tickRunnable = object : Runnable {
        override fun run() {
            io.execute {
                val (state, ev) = bridge.onTick()
                if (ev.triggeredVomitFromPee) engine.animator.trigger(BodyState.VOMITING, 1300L)
                if (ev.triggeredScreenThrowFromPoop) engine.animator.trigger(BodyState.THROWING, 1300L)
                mainHandler.post {
                    (bubbleView as? JarbasRigView)?.applyExternalState(state, ev.expression, bridge.isSleeping)
                }
            }
            mainHandler.postDelayed(this, 15_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        bridge = OverlayControllerBridge(this)
        engine = JarbasAutonomousEngine(this)
        voice = JarbasVoiceSession(this, bridge.store)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        shakeDetector = ShakeDetector {
            val gen = bridge.onBargeIn()
            voice.bargeIn(gen)
            engine.animator.trigger(BodyState.THROWING, 900L)
            val line = engine.tamagotchi.offlineLine(bridge.store.loadState().activeCharacterId, "neglect")
            voice.speak(line, gen)
        }
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(shakeDetector, it, SensorManager.SENSOR_DELAY_UI)
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 260
        }

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        view.setOnTouchListener { v, event ->
            val p = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    initX = p.x
                    initY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (engine.bubbleMenu.isDragGesture(dx, dy)) {
                        p.x = (initX + dx.toInt()).coerceAtLeast(0)
                        p.y = (initY + dy.toInt()).coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(v, p) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!engine.bubbleMenu.isDragGesture(dx, dy)) {
                        handleBubbleAction(BubbleAction.SPEAK)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        runCatching { wm.addView(view, params) }
        mainHandler.post(tickRunnable)
    }

    fun setPanelOpen(open: Boolean) {
        bridge.onPanelVisibilityChanged(open)
        val p = params ?: return
        p.x = if (open) 0 else 40
        runCatching { bubbleView?.let { wm.updateViewLayout(it, p) } }
    }

    fun handleBubbleAction(action: BubbleAction) {
        io.execute {
            when (action) {
                BubbleAction.FOOD -> {
                    engine.tamagotchi.feed(1)
                    engine.animator.trigger(BodyState.EATING, 1100L)
                }
                BubbleAction.WATER -> {
                    engine.tamagotchi.hydrate(1)
                    engine.animator.trigger(BodyState.DRINKING, 1100L)
                }
                BubbleAction.SLEEP_WAKE -> {
                    bridge.isSleeping = !bridge.isSleeping
                    engine.animator.trigger(if (bridge.isSleeping) BodyState.SLEEPING else BodyState.IDLE, 900L)
                }
                BubbleAction.CLEAN -> {
                    engine.tamagotchi.cleanPass()
                    engine.animator.trigger(BodyState.CLEANING, 900L)
                }
                BubbleAction.REPULSOR -> engine.animator.trigger(BodyState.THROWING, 800L)
                BubbleAction.DOCK_EDGE -> setPanelOpen(true)
                BubbleAction.SPEAK -> {
                    val gen = bridge.onBargeIn()
                    voice.bargeIn(gen)
                    val reply = engine.converseTurn("Oi", emptyList(), isVisiting = bridge.isVisiting, generationId = gen)
                    mainHandler.post { voice.speak(reply.text, gen) }
                }
            }
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(tickRunnable)
        if (::sensorManager.isInitialized && ::shakeDetector.isInitialized) {
            sensorManager.unregisterListener(shakeDetector)
        }
        if (::voice.isInitialized) {
            voice.shutdown()
        }
        runCatching { bubbleView?.let { wm.removeView(it) } }
        io.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

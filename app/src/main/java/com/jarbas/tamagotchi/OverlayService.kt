package com.jarbas.tamagotchi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

class OverlayService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private var bubbleView: View? = null
    private var effectView: View? = null
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null

    private val handler = Handler(Looper.getMainLooper())
    private var running = true
    private var screenOn = true

    private var mood = "NEUTRO"
    private var lastInteractionMs = System.currentTimeMillis()
    private var lastTapMs = 0L
    private var anger = 0
    private var vx = 6
    private var vy = 4

    private val apps = mapOf(
        "whatsapp" to "com.whatsapp",
        "youtube" to "com.google.android.youtube",
        "instagram" to "com.instagram.android",
        "spotify" to "com.spotify.music",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "mapa" to "com.google.android.apps.maps"
    )

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    recognizer?.stopListening()
                    updateMood("TEDIO", "Apagou a tela e me deixou no escuro...")
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    val idleSec = (System.currentTimeMillis() - lastInteractionMs) / 1000
                    if (idleSec > 180) {
                        updateMood("PUTO", "Voltou agora? Toma isso.")
                        animateCharacter("PUTO")
                        triggerChaosMode()
                    } else {
                        updateMood("NEUTRO", "Tô de volta.")
                        animateCharacter("NEUTRO")
                    }
                    scheduleRestart(800)
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    val pct = if (scale > 0) (level * 100) / scale else -1
                    if (pct in 1..15) {
                        updateMood("TRISTE", "Bateria em $pct%. Vai me matar?")
                    }
                }
            }
        }
    }

    private val walkRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            if (screenOn && bubbleView != null) {
                stepWalk()
                checkBoredomAndMood()
            }
            handler.postDelayed(this, 60)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(1, buildNotification())
        tts = TextToSpeech(this, this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(stateReceiver, filter)
        }

        addBubble()
        handler.post(walkRunnable)
        scheduleRestart(1200)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
        }
    }

    private fun buildNotification(): Notification {
        val channelId = "jarbas_overlay"
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        mgr.createNotificationChannel(
            NotificationChannel(channelId, "J.A.R.B.A.S. Tamagotchi", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, channelId)
            .setContentTitle("J.A.R.B.A.S.")
            .setContentText("Vivo em segundo plano")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
    }

    private fun addBubble() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 60
            y = 320
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastInteractionMs = System.currentTimeMillis()
                    startX = bubbleParams.x
                    startY = bubbleParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    bubbleParams.x = startX + dx
                    bubbleParams.y = startY + dy
                    windowManager.updateViewLayout(view, bubbleParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val now = System.currentTimeMillis()
                    val isSpam = (now - lastTapMs) < 900
                    lastTapMs = now

                    if (!moved) {
                        anger = if (isSpam) anger + 2 else (anger - 1).coerceAtLeast(0)
                        if (anger >= 5) {
                            anger = 0
                            updateMood("PUTO", "Chega de cutucar! Toma isso.")
                            animateCharacter("PUTO")
                            fireRepulsorMagic()
                            speak("Ei, pegou pesado!")
                        } else {
                            updateMood("FELIZ", if (isSpam) "Opa, calma aí!" else "Opa, lembrou de mim!")
                            animateCharacter("FELIZ")
                            speak("Sim, senhor? O que manda?")
                        }
                    } else {
                        anger += 1
                        updateMood("TEDIO", "Ei, me solta direito!")
                        animateCharacter("TEDIO")
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        windowManager.addView(view, bubbleParams)
        updateMood("NEUTRO", null)
        animateCharacter("NEUTRO")
    }

    private fun stepWalk() {
        val metrics = resources.displayMetrics
        val maxX = (metrics.widthPixels - 260).coerceAtLeast(80)
        val maxY = (metrics.heightPixels - 360).coerceAtLeast(160)

        val speedMult = when (mood) {
            "PUTO" -> 3
            "TEDIO" -> 1
            else -> 2
        }

        bubbleParams.x += vx * speedMult
        bubbleParams.y += vy * speedMult

        if (bubbleParams.x <= 0 || bubbleParams.x >= maxX) {
            vx = -vx
            bubbleParams.x = bubbleParams.x.coerceIn(0, maxX)
        }
        if (bubbleParams.y <= 40 || bubbleParams.y >= maxY) {
            vy = -vy
            bubbleParams.y = bubbleParams.y.coerceIn(40, maxY)
        }

        if (Random.nextInt(100) < 2) {
            vx = Random.nextInt(-6, 7).let { if (it == 0) 4 else it }
            vy = Random.nextInt(-5, 6).let { if (it == 0) -3 else it }
        }

        try {
            windowManager.updateViewLayout(bubbleView, bubbleParams)
        } catch (_: Exception) {
        }
    }

    private fun checkBoredomAndMood() {
        val idleSec = (System.currentTimeMillis() - lastInteractionMs) / 1000
        if (idleSec > 300 && mood != "PUTO") {
            updateMood("PUTO", "Cansei de esperar. Vou zoar sua tela.")
            animateCharacter("PUTO")
            triggerChaosMode()
            lastInteractionMs = System.currentTimeMillis()
        } else if (idleSec > 120 && mood == "NEUTRO") {
            updateMood("TEDIO", "Tá parado aí por quê?")
            animateCharacter("TEDIO")
        }
    }

    private fun triggerChaosMode() {
        fireRepulsorMagic()
        speak("Se você não me dá atenção, eu faço bagunça.")
        val metrics = resources.displayMetrics
        repeat(6) { idx ->
            handler.postDelayed({
                if (!running || bubbleView == null) return@postDelayed
                bubbleParams.x = Random.nextInt(0, (metrics.widthPixels - 240).coerceAtLeast(1))
                bubbleParams.y = Random.nextInt(80, (metrics.heightPixels - 320).coerceAtLeast(100))
                try {
                    windowManager.updateViewLayout(bubbleView, bubbleParams)
                } catch (_: Exception) {
                }
            }, idx * 140L)
        }
        if (Random.nextBoolean()) {
            val pkg = apps.values.random()
            packageManager.getLaunchIntentForPackage(pkg)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        }
    }

    private fun animateCharacter(targetMood: String) {
        val avatar = bubbleView?.findViewById<ImageView>(R.id.bubbleAvatar) ?: return
        avatar.animate().cancel()

        when (targetMood) {
            "FELIZ" -> {
                avatar.clearColorFilter()
                avatar.animate()
                    .translationY(-18f)
                    .rotation(-8f)
                    .scaleX(1.12f)
                    .scaleY(1.12f)
                    .setDuration(180)
                    .withEndAction {
                        avatar.animate()
                            .translationY(0f)
                            .rotation(8f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(180)
                            .withEndAction { avatar.rotation = 0f }
                            .start()
                    }.start()
            }
            "PUTO" -> {
                avatar.setColorFilter(Color.parseColor("#66FF2A44"), PorterDuff.Mode.SRC_ATOP)
                repeat(6) { i ->
                    handler.postDelayed({
                        avatar.translationX = if (i % 2 == 0) -12f else 12f
                        avatar.rotation = if (i % 2 == 0) -6f else 6f
                    }, i * 55L)
                }
                handler.postDelayed({
                    avatar.translationX = 0f
                    avatar.rotation = 0f
                    avatar.clearColorFilter()
                }, 420)
            }
            else -> {
                avatar.clearColorFilter()
                avatar.animate().rotation(10f).setDuration(250).withEndAction {
                    avatar.animate().rotation(0f).setDuration(250).start()
                }.start()
            }
        }
    }

    private fun fireRepulsorMagic() {
        vibrateMs(300)
        if (effectView != null) return

        val v = object : View(this) {
            private var radius = 20f
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
                color = Color.parseColor("#00E5FF")
            }
            private val animRunnable = object : Runnable {
                override fun run() {
                    radius += 34f
                    paint.alpha = (255 - (radius * 0.45f).toInt()).coerceAtLeast(0)
                    invalidate()
                    if (paint.alpha > 0) {
                        handler.postDelayed(this, 24)
                    } else {
                        removeEffectLayer()
                    }
                }
            }
            init { handler.post(animRunnable) }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val cx = (bubbleParams.x + 60f).coerceAtMost(width - 40f)
                val cy = (bubbleParams.y + 80f).coerceAtMost(height - 40f)
                canvas.drawCircle(cx, cy, radius, paint)
                canvas.drawLine(cx, cy, (cx + 260f).coerceAtMost(width.toFloat()), cy, paint)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        effectView = v
        try {
            windowManager.addView(v, params)
        } catch (_: Exception) {
            effectView = null
        }
    }

    private fun removeEffectLayer() {
        effectView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        effectView = null
    }

    private fun updateMood(newMood: String, speech: String?) {
        mood = newMood
        val label = bubbleView?.findViewById<TextView>(R.id.bubbleText)
        val bubbleSpeech = bubbleView?.findViewById<TextView>(R.id.bubbleSpeech)
        val color = when (newMood) {
            "FELIZ" -> Color.parseColor("#00FF9D")
            "PUTO" -> Color.parseColor("#FF4558")
            "TEDIO" -> Color.parseColor("#FFB800")
            "TRISTE" -> Color.parseColor("#5E8BFF")
            else -> Color.parseColor("#00E5FF")
        }
        label?.setTextColor(color)
        label?.text = "J.A. $newMood"

        if (!speech.isNullOrBlank()) {
            bubbleSpeech?.text = speech
            bubbleSpeech?.visibility = View.VISIBLE
            handler.removeCallbacks(hideSpeechRunnable)
            handler.postDelayed(hideSpeechRunnable, 4000)
        }
    }

    private val hideSpeechRunnable = Runnable {
        bubbleView?.findViewById<TextView>(R.id.bubbleSpeech)?.visibility = View.GONE
    }

    private fun vibrateMs(ms: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            val v = getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
            @Suppress("DEPRECATION")
            v.vibrate(ms)
        }
    }

    private fun startWakeLoop() {
        if (!running || !screenOn || !SpeechRecognizer.isRecognitionAvailable(this)) return
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.lowercase(Locale("pt", "BR")).orEmpty()
                    if (text.contains("jarbas") || text.contains("jarvis")) {
                        lastInteractionMs = System.currentTimeMillis()
                        handleCommand(text)
                    }
                    scheduleRestart(900)
                }
                override fun onError(error: Int) { scheduleRestart(1600) }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            }
            startListening(intent)
        }
    }

    private fun handleCommand(cmd: String) {
        for ((name, pkg) in apps) {
            if (cmd.contains(name)) {
                val launch = packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launch)
                    updateMood("FELIZ", "Abrindo $name")
                    animateCharacter("FELIZ")
                    speak("Abrindo $name, senhor.")
                    return
                }
            }
        }
        updateMood("FELIZ", "Presente!")
        animateCharacter("FELIZ")
        speak("Estou aqui, senhor.")
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarbas_utt")
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!running || !screenOn) return
        handler.removeCallbacks(restartRecRunnable)
        handler.postDelayed(restartRecRunnable, delayMs)
    }

    private val restartRecRunnable = Runnable { startWakeLoop() }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(stateReceiver)
        recognizer?.destroy()
        tts?.shutdown()
        removeEffectLayer()
        bubbleView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null}

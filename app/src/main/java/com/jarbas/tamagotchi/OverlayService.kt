package com.jarbas.tamagotchi

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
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
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class OverlayService : Service(), TextToSpeech.OnInitListener {

    private enum class AiState { ROAM, SPRINT, HIDE_EDGE, PEEK_EDGE, IDLE, SLEEPING }

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var memory: JarbasMemory

    private var bubbleView: View? = null
    private var effectView: View? = null
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null

    private val handler = Handler(Looper.getMainLooper())
    private var running = true
    private var screenOn = true
    private var speakingNow = false

    private var mood = "NEUTRO"
    private var aiState = AiState.ROAM
    private var stateUntilMs = 0L
    private var attackPoseUntilMs = 0L
    private var dramaUntilMs = 0L
    private var alertCooldownMs = 0L
    private var hideSide = -1

    private var lastInteractionMs = System.currentTimeMillis()
    private var lastTapMs = 0L
    private var tapBurst = 0

    private var vx = 4f
    private var vy = 0f
    private var targetVx = 4f
    private var targetVy = 0f
    private var stepPhase = 0f
    private var blinkTimer = 0
    private var cameraIdWithTorch: String? = null
    private var torchRunning = false

    private val apps = mapOf(
        "whatsapp" to "com.whatsapp",
        "youtube" to "com.google.android.youtube",
        "instagram" to "com.instagram.android",
        "spotify" to "com.spotify.music",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps"
    )

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    stopListeningSafe()
                    aiState = AiState.SLEEPING
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    pickNextBehavior()
                    scheduleRestart(700)
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    val pct = if (scale > 0) (level * 100) / scale else -1
                    if (pct in 1..15) triggerUrgentAlert("Bateria em $pct%, to fraco!")
                }
            }
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            if (screenOn && bubbleView != null) {
                updateBrain()
                stepPhysicsAndRig()
            }
            handler.postDelayed(this, 33)
        }
    }

    override fun onCreate() {
        super.onCreate()
        memory = JarbasMemory(this)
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

        memory.finishVisitIfExpired()?.let { msg -> speak(msg) }
        addBubble()
        pickNextBehavior()
        handler.post(tickRunnable)
        scheduleRestart(1200)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    speakingNow = true
                    handler.post { stopListeningSafe() }
                }
                override fun onDone(utteranceId: String?) {
                    speakingNow = false
                    handler.post { scheduleRestart(500) }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    speakingNow = false
                    handler.post { scheduleRestart(800) }
                }
            })
        }
    }

    private fun buildNotification(): Notification {
        val channelId = "jarbas_overlay"
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        mgr.createNotificationChannel(
            NotificationChannel(channelId, "J.A.R.B.A.S. Tamagotchi", NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, channelId)
            .setContentTitle("${memory.petName} (Nv.${memory.level})")
            .setContentText("Ativo na tela")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
    }

    private fun addBubble() {
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
            y = 460
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var lastMoveX = 0f
        var lastMoveY = 0f
        var lastMoveMs = 0L
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastInteractionMs = System.currentTimeMillis()
                    memory.loneliness = (memory.loneliness - 10).coerceAtLeast(0)
                    startX = bubbleParams.x
                    startY = bubbleParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    lastMoveX = event.rawX
                    lastMoveY = event.rawY
                    lastMoveMs = System.currentTimeMillis()
                    moved = false
                    targetVx = 0f
                    targetVy = 0f
                    aiState = AiState.IDLE
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 14 || abs(dy) > 14) moved = true
                    bubbleParams.x = startX + dx
                    bubbleParams.y = startY + dy
                    val now = System.currentTimeMillis()
                    val dt = (now - lastMoveMs).coerceAtLeast(1L)
                    vx = ((event.rawX - lastMoveX) / dt * 18f).coerceIn(-38f, 38f)
                    vy = ((event.rawY - lastMoveY) / dt * 18f).coerceIn(-38f, 38f)
                    lastMoveX = event.rawX
                    lastMoveY = event.rawY
                    lastMoveMs = now
                    try { windowManager.updateViewLayout(view, bubbleParams) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val now = System.currentTimeMillis()
                    val dtTap = now - lastTapMs
                    lastTapMs = now
                    if (!moved) {
                        if (dtTap < 420) {
                            reactWithBrain("Toque duplo.", -3, "ATTACK", true)
                            return@setOnTouchListener true
                        }
                        tapBurst = if (dtTap < 1100) tapBurst + 1 else 1
                        if (tapBurst >= 4) {
                            tapBurst = 0
                            reactWithBrain("Spam de toques.", -5, "ATTACK", true)
                        } else {
                            reactWithBrain("Carinho no personagem.", +2, "NONE", false)
                        }
                    } else if (abs(vx) + abs(vy) > 20f) {
                        reactWithBrain("Arremessado na tela.", -4, "SPRINT", true)
                    } else {
                        reactWithBrain("Movido de lugar.", 0, "HIDE", false)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        windowManager.addView(view, bubbleParams)
        updateMood("NEUTRO", null)
    }

    private fun reactWithBrain(eventDesc: String, bondDelta: Int, forceAction: String, drama: Boolean) {
        memory.totalInteractions += 1
        memory.xp += 3
        memory.bond += bondDelta
        memory.syncWeaponLevelFromProgress()
        memory.appendEvent("EVENTO", eventDesc)

        JarbasBrain.ask(memory, mood, eventDesc) { decision ->
            handler.post {
                memory.appendEvent("JARBAS", decision.reply)
                if (drama || decision.dramaScale) dramaUntilMs = System.currentTimeMillis() + 2600L
                updateMood(decision.mood, decision.reply)

                val act = if (forceAction != "NONE") forceAction else decision.action
                when (act) {
                    "ATTACK" -> {
                        aiState = AiState.SPRINT
                        stateUntilMs = System.currentTimeMillis() + 2800
                        fireRepulsorMagic()
                    }
                    "HIDE" -> {
                        aiState = AiState.HIDE_EDGE
                        hideSide = if (bubbleParams.x < resources.displayMetrics.widthPixels / 2) -1 else 1
                        stateUntilMs = System.currentTimeMillis() + 4000
                    }
                    "SLEEP" -> {
                        aiState = AiState.SLEEPING
                        stateUntilMs = System.currentTimeMillis() + 10000
                    }
                    "WAKE" -> pickNextBehavior()
                    "SPRINT" -> {
                        aiState = AiState.SPRINT
                        stateUntilMs = System.currentTimeMillis() + 2400
                    }
                    "OPEN_APP" -> openAppByName(decision.appTarget)
                }
                speak(decision.reply)
            }
        }
    }

    private fun pickNextBehavior() {
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour in 0..5 && Random.nextInt(100) < 30) {
            aiState = AiState.SLEEPING
            stateUntilMs = now + 9000
            return
        }
        val width = resources.displayMetrics.widthPixels
        when (Random.nextInt(100)) {
            in 0..22 -> {
                aiState = AiState.HIDE_EDGE
                hideSide = if (bubbleParams.x < width / 2) -1 else 1
                stateUntilMs = now + Random.nextLong(2600, 4800)
            }
            in 23..40 -> {
                aiState = AiState.PEEK_EDGE
                hideSide = if (bubbleParams.x < width / 2) -1 else 1
                stateUntilMs = now + Random.nextLong(1600, 3000)
            }
            in 41..75 -> {
                aiState = AiState.SPRINT
                stateUntilMs = now + Random.nextLong(2200, 3800)
                val dir = if (Random.nextBoolean()) 1f else -1f
                targetVx = dir * (Random.nextFloat() * 12f + 9f)
                targetVy = Random.nextFloat() * 9f - 4.5f
            }
            else -> {
                aiState = AiState.ROAM
                stateUntilMs = now + Random.nextLong(3000, 6000)
                val dir = if (Random.nextBoolean()) 1f else -1f
                targetVx = dir * (Random.nextFloat() * 5f + 3f)
                targetVy = Random.nextFloat() * 4f - 2f
            }
        }
    }

    private fun updateBrain() {
        val now = System.currentTimeMillis()
        if (now >= stateUntilMs) pickNextBehavior()
        memory.tickNeeds()

        val state = memory.computeEmotionalState()
        if (state == "FOME_CRISE" || state == "GRITANDO") {
            triggerUrgentAlert("${memory.petName} precisa de atencao!")
        } else if (state == "CHORANDO") {
            mood = "CHORANDO"
        }

        val idleSec = (now - lastInteractionMs) / 1000
        if (idleSec > 300) {
            lastInteractionMs = now
            triggerUrgentAlert("${memory.petName} sumiu por muito tempo!")
        }
    }

    private fun triggerUrgentAlert(reason: String) {
        val now = System.currentTimeMillis()
        if (now < alertCooldownMs) return
        alertCooldownMs = now + 25_000L
        dramaUntilMs = now + 2600L

        unmuteIfSilent()
        vibrateUrgentPattern()
        blinkTorch(3, 140L, 140L)
        updateMood("GRITANDO", reason)
        speak(reason)
    }

    private fun unmuteIfSilent() {
        try {
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT || audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !nm.isNotificationPolicyAccessGranted) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                }
                audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
            }
        } catch (_: Exception) {}
    }

    private fun vibrateUrgentPattern() {
        val timings = longArrayOf(0, 180, 120, 180, 120, 320)
        val amplitudes = intArrayOf(0, 220, 0, 255, 0, 255)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(VIBRATOR_SERVICE) as android.os.Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            }
        } catch (_: Exception) {}
    }

    private fun blinkTorch(times: Int, onMs: Long, offMs: Long) {
        if (torchRunning) return
        torchRunning = true
        Thread {
            try {
                val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cameraIdWithTorch ?: cm.cameraIdList.firstOrNull { camId ->
                    val c = cm.getCameraCharacteristics(camId)
                    (c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) &&
                        (c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK)
                }?.also { cameraIdWithTorch = it }
                if (id != null) {
                    repeat(times) { i ->
                        if (!running) return@repeat
                        cm.setTorchMode(id, true)
                        Thread.sleep(onMs)
                        cm.setTorchMode(id, false)
                        if (i < times - 1) Thread.sleep(offMs)
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { cameraIdWithTorch?.let { (getSystemService(Context.CAMERA_SERVICE) as CameraManager).setTorchMode(it, false) } } catch (_: Exception) {}
                torchRunning = false
            }
        }.start()
    }

    private fun stepPhysicsAndRig() {
        val metrics = resources.displayMetrics
        val viewW = bubbleView?.width?.takeIf { it > 0 } ?: 260
        val viewH = bubbleView?.height?.takeIf { it > 0 } ?: 340
        val maxX = (metrics.widthPixels - viewW).coerceAtLeast(40)
        val maxY = (metrics.heightPixels - viewH - 140).coerceAtLeast(160)
        val speedFactor = if (memory.isSick) 0.45f else 1f

        when (aiState) {
            AiState.HIDE_EDGE -> {
                val goalX = if (hideSide < 0) -(viewW * 0.62f).toInt() else (metrics.widthPixels - viewW * 0.38f).toInt()
                bubbleParams.x += ((goalX - bubbleParams.x) * 0.14f).toInt()
                stepPhase += 0.12f
            }
            AiState.PEEK_EDGE -> {
                val goalX = if (hideSide < 0) -(viewW * 0.25f).toInt() else (metrics.widthPixels - viewW * 0.75f).toInt()
                bubbleParams.x += ((goalX - bubbleParams.x) * 0.18f).toInt()
                stepPhase += 0.22f
            }
            AiState.SPRINT -> {
                vx += (targetVx * speedFactor - vx) * 0.18f
                vy += (targetVy * speedFactor - vy) * 0.16f
                bubbleParams.x = (bubbleParams.x + vx).toInt()
                bubbleParams.y = (bubbleParams.y + vy).toInt()
                stepPhase += 0.85f * speedFactor
            }
            AiState.ROAM -> {
                vx += (targetVx * speedFactor - vx) * 0.1f
                vy += (targetVy * speedFactor - vy) * 0.1f
                bubbleParams.x = (bubbleParams.x + vx).toInt()
                bubbleParams.y = (bubbleParams.y + vy).toInt()
                stepPhase += 0.42f * speedFactor
            }
            AiState.IDLE, AiState.SLEEPING -> {
                vx *= 0.84f
                vy *= 0.84f
                stepPhase += 0.08f
            }
        }

        if (aiState != AiState.HIDE_EDGE && aiState != AiState.PEEK_EDGE) {
            if (bubbleParams.x <= 0) { bubbleParams.x = 0; vx = abs(vx).coerceAtLeast(4f); targetVx = abs(targetVx).coerceAtLeast(4f) }
            else if (bubbleParams.x >= maxX) { bubbleParams.x = maxX; vx = -abs(vx).coerceAtLeast(4f); targetVx = -abs(targetVx).coerceAtLeast(4f) }
        }
        bubbleParams.y = bubbleParams.y.coerceIn(70, maxY)
        try { windowManager.updateViewLayout(bubbleView, bubbleParams) } catch (_: Exception) {}

        val rig = bubbleView?.findViewById<JarbasRigView>(R.id.jarbasRig) ?: return
        blinkTimer++
        val blink = if (blinkTimer % 110 in 106..109) 0.12f else 1f
        val targetScale = if (System.currentTimeMillis() < dramaUntilMs) 2.2f else 1f

        rig.animate().scaleX(targetScale).scaleY(targetScale).setDuration(220).start()
        rig.facing = if (vx < -0.4f) -1f else 1f
        rig.mood = mood
        rig.stepPhase = stepPhase
        rig.isMoving = aiState == AiState.ROAM || aiState == AiState.SPRINT
        rig.isSleeping = aiState == AiState.SLEEPING
        rig.isCrying = mood == "CHORANDO" || mood == "TRISTE"
        rig.isSick = memory.isSick
        rig.attackPose = System.currentTimeMillis() < attackPoseUntilMs
        rig.hopOffset = if (rig.isMoving) -abs(sin(stepPhase)) * 14f else sin(stepPhase) * 2f
        rig.blinkFactor = blink
        rig.invalidate()
    }

    private fun fireRepulsorMagic() {
        attackPoseUntilMs = System.currentTimeMillis() + 1000
        if (effectView != null) return
        val dir = if (vx < 0f) -1f else 1f
        val v = object : View(this) {
            private var radius = 24f
            private var beamLen = 40f
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 12f
                color = Color.parseColor("#00E5FF")
            }
            private val animRunnable = object : Runnable {
                override fun run() {
                    radius += 36f
                    beamLen += 65f
                    paint.alpha = (255 - (radius * 0.42f).toInt()).coerceAtLeast(0)
                    invalidate()
                    if (paint.alpha > 0) handler.postDelayed(this, 24) else removeEffectLayer()
                }
            }
            init { handler.post(animRunnable) }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val cx = (bubbleParams.x + 70f).coerceIn(40f, width - 40f)
                val cy = (bubbleParams.y + 110f).coerceIn(40f, height - 40f)
                canvas.drawCircle(cx, cy, radius, paint)
                canvas.drawLine(cx, cy, (cx + dir * beamLen).coerceIn(0f, width.toFloat()), cy, paint)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        effectView = v
        try { windowManager.addView(v, params) } catch (_: Exception) { effectView = null }
    }

    private fun removeEffectLayer() {
        effectView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        effectView = null
    }

    private fun updateMood(newMood: String, speech: String?) {
        mood = newMood
        val label = bubbleView?.findViewById<TextView>(R.id.bubbleText)
        val bubbleSpeech = bubbleView?.findViewById<TextView>(R.id.bubbleSpeech)
        label?.text = "${memory.petName.take(6)} $newMood • Nv.${memory.level}"
        if (!speech.isNullOrBlank()) {
            bubbleSpeech?.text = speech
            bubbleSpeech?.visibility = View.VISIBLE
            handler.removeCallbacks(hideSpeechRunnable)
            handler.postDelayed(hideSpeechRunnable, 4200)
        }
    }

    private val hideSpeechRunnable = Runnable {
        bubbleView?.findViewById<TextView>(R.id.bubbleSpeech)?.visibility = View.GONE
    }

    private fun stopListeningSafe() {
        handler.removeCallbacks(restartRecRunnable)
        try { recognizer?.stopListening(); recognizer?.cancel() } catch (_: Exception) {}
    }

    private fun startWakeLoop() {
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            updateMood(mood, "Sem permissao de mic")
            return
        }
        if (!running || !screenOn || speakingNow) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateMood(mood, "Voz indisponivel no aparelho")
            return
        }

        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    updateMood(mood, "Ouvindo...")
                }
                override fun onBeginningOfSpeech() {
                    updateMood(mood, "Captando voz...")
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotBlank()) {
                        lastInteractionMs = System.currentTimeMillis()
                        val lower = text.lowercase(Locale("pt", "BR"))
                        memory.learnFromUserSpeech(text)
                        memory.appendEvent("USUARIO", text)
                        val matchedApp = apps.keys.firstOrNull { lower.contains(it) }
                        when {
                            lower.contains("abrir ") && matchedApp != null -> { openAppByName(matchedApp); speak("Abrindo $matchedApp.") }
                            lower.contains("comer") || lower.contains("comida") -> { memory.feed(); speak("Valeu pela comida!") }
                            lower.contains("agua") || lower.contains("água") -> { memory.hydrate(); speak("Agua na area!") }
                            lower.contains("remedio") || lower.contains("remédio") -> speak(memory.useMedicine())
                            lower.contains("status") -> speak(memory.statusSummary())
                            lower.startsWith("corrige ") -> { memory.registerCorrection("anterior", text); speak("Corrigido e aprendido.") }
                            lower.startsWith("ensina ") || lower.startsWith("estudar ") -> { memory.registerStudySession(text); reactWithBrain("ESTUDO: $text", +2, "NONE", false) }
                            else -> reactWithBrain("Usuario disse: \"$text\"", +1, "NONE", false)
                        }
                    }
                    scheduleRestart(900)
                }
                override fun onError(error: Int) {
                    val reason = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Erro mic (audio)"
                        SpeechRecognizer.ERROR_CLIENT -> "Erro mic (cliente)"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Sem perm. mic"
                        SpeechRecognizer.ERROR_NETWORK -> "Sem rede p/ voz"
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Timeout voz"
                        SpeechRecognizer.ERROR_NO_MATCH -> "Nao entendi"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic ocupado"
                        SpeechRecognizer.ERROR_SERVER -> "Erro servidor voz"
                        else -> "Erro voz #$error"
                    }
                    updateMood(mood, reason)
                    scheduleRestart(1800)
                }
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
            try {
                startListening(intent)
            } catch (e: Exception) {
                updateMood(mood, "Falha mic: ${e.javaClass.simpleName}")
                scheduleRestart(1800)
            }
        }
    }

    private fun openAppByName(name: String) {
        val pkg = apps[name] ?: return
        packageManager.getLaunchIntentForPackage(pkg)?.let { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(it) }
    }

    private fun speak(text: String) {
        when (mood) {
            "CHORANDO", "TRISTE" -> { tts?.setPitch(0.82f); tts?.setSpeechRate(0.88f) }
            "GRITANDO" -> { tts?.setPitch(1.22f); tts?.setSpeechRate(1.18f) }
            else -> { tts?.setPitch(1.0f); tts?.setSpeechRate(1.0f) }
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarbas_utt")
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!running || !screenOn || speakingNow) return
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
        bubbleView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

package com.jarbas.tamagotchi

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var memory: JarbasMemory
    private lateinit var diagText: TextView

    private val micTestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val heard = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            diagText.text = "MIC OK: ouvi \"$heard\""
            memory.appendEvent("MIC_TEST", heard)
        } else {
            diagText.text = "MIC TEST cancelado/sem voz (codigo ${result.resultCode})"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        memory = JarbasMemory(this)
        memory.finishVisitIfExpired()?.let { msg ->
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }

        val title = TextView(this).apply {
            text = "J.A.R.B.A.S. — Painel de Vida"
            textSize = 20f
            setPadding(0, 0, 0, 12)
        }

        val apiInput = EditText(this).apply {
            hint = "Chave Gemini API (AIza...)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(memory.apiKey)
        }

        val saveApiBtn = Button(this).apply {
            text = "Salvar API"
            setOnClickListener {
                memory.apiKey = apiInput.text.toString().trim()
                Toast.makeText(this@MainActivity, "API salva no aparelho.", Toast.LENGTH_SHORT).show()
            }
        }

        val clearApiBtn = Button(this).apply {
            text = "Apagar API"
            setOnClickListener {
                memory.apiKey = ""
                apiInput.setText("")
                Toast.makeText(this@MainActivity, "API removida.", Toast.LENGTH_SHORT).show()
            }
        }

        diagText = TextView(this).apply {
            text = "Diagnostico: toque em Testar API ou Testar Mic"
            setPadding(0, 10, 0, 10)
        }

        val testApiBtn = Button(this).apply {
            text = "Testar API agora"
            setOnClickListener {
                val keyToTest = apiInput.text.toString().trim().ifEmpty { memory.apiKey }
                memory.apiKey = keyToTest
                diagText.text = "Testando API..."
                JarbasBrain.testApi(keyToTest) { ok, msg ->
                    runOnUiThread {
                        diagText.text = if (ok) "API ONLINE: $msg" else "API FALHOU: $msg"
                    }
                }
            }
        }

        val testMicBtn = Button(this).apply {
            text = "Testar Mic agora"
            setOnClickListener { runMicDiagnostics() }
        }

        val nameInput = EditText(this).apply {
            hint = "Nome do personagem"
            setText(memory.petName)
        }

        val saveNameBtn = Button(this).apply {
            text = "Salvar nome"
            setOnClickListener {
                memory.petName = nameInput.text.toString()
                Toast.makeText(this@MainActivity, "Nome: ${memory.petName}", Toast.LENGTH_SHORT).show()
            }
        }

        val statsText = TextView(this)
        val hungerBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val hydrationBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val healthBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }

        fun refreshStats() {
            memory.tickNeeds()
            hungerBar.progress = memory.hunger
            hydrationBar.progress = memory.hydration
            healthBar.progress = memory.health
            statsText.text =
                "${memory.petName} | Idade: ${memory.ageDays}d (${memory.stageName}) | Nv.${memory.level}\n" +
                "Fome: ${memory.hunger}% | Agua: ${memory.hydration}% | Saude: ${memory.health}%\n" +
                "INT: ${memory.intelligence}/100 | Arma: Nv.${memory.weaponLevel}/10 | Remedios: ${memory.medicineCount}\n" +
                "Amigos: ${memory.friendsCount()} | Familia: ${memory.familyCount()} | Itens: ${memory.collectiblesCount()}"
        }
        refreshStats()

        val feedBtn = Button(this).apply {
            text = "Dar comida"
            setOnClickListener { memory.feed(); refreshStats() }
        }
        val waterBtn = Button(this).apply {
            text = "Dar agua"
            setOnClickListener { memory.hydrate(); refreshStats() }
        }
        val medBtn = Button(this).apply {
            text = "Usar remedio"
            setOnClickListener {
                val msg = memory.useMedicine()
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                refreshStats()
            }
        }
        val gameBtn = Button(this).apply {
            text = "Mini-jogo (ganhar XP / remedio)"
            setOnClickListener {
                val msg = memory.rewardFromMiniGame((1..5).random())
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                refreshStats()
            }
        }
        val duelBtn = Button(this).apply {
            text = "Duelo contra rival"
            setOnClickListener {
                val msg = memory.runDuel("Rival #${(1..99).random()}", (memory.level - 1).coerceAtLeast(1))
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                refreshStats()
            }
        }

        val codeInput = EditText(this).apply { hint = "Cole codigo JSON do amigo aqui" }
        val copyCodeBtn = Button(this).apply {
            text = "Copiar meu codigo de visita"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("jarbas_code", memory.exportPassport()))
                Toast.makeText(this@MainActivity, "Codigo copiado!", Toast.LENGTH_SHORT).show()
            }
        }
        val addFriendBtn = Button(this).apply {
            text = "Adicionar amigo"
            setOnClickListener {
                val msg = memory.addFriendFromCode(codeInput.text.toString())
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                refreshStats()
            }
        }
        val visitBtn = Button(this).apply {
            text = "Receber visita (2 dias)"
            setOnClickListener {
                val host = codeInput.text.toString().ifBlank { "Amigo" }
                val msg = memory.startVisit(host, 2)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                refreshStats()
            }
        }
        val familyBtn = Button(this).apply {
            text = "Criar familia com codigo"
            setOnClickListener {
                val msg = memory.createFamilyWithFriend(codeInput.text.toString(), "")
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                refreshStats()
            }
        }

        val dndBtn = Button(this).apply {
            text = "Permitir sair do silencioso (Nao Perturbe)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        }

        val startBtn = Button(this).apply {
            text = "Ativar J.A.R.B.A.S. na tela"
            setOnClickListener { ensurePermissionsAndStart() }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 64, 40, 48)
            addView(title)
            addView(apiInput)
            addView(saveApiBtn)
            addView(clearApiBtn)
            addView(testApiBtn)
            addView(testMicBtn)
            addView(diagText)
            addView(nameInput)
            addView(saveNameBtn)
            addView(statsText)
            addView(TextView(this@MainActivity).apply { text = "Comida" })
            addView(hungerBar)
            addView(TextView(this@MainActivity).apply { text = "Agua" })
            addView(hydrationBar)
            addView(TextView(this@MainActivity).apply { text = "Saude" })
            addView(healthBar)
            addView(feedBtn)
            addView(waterBtn)
            addView(medBtn)
            addView(gameBtn)
            addView(duelBtn)
            addView(codeInput)
            addView(copyCodeBtn)
            addView(addFriendBtn)
            addView(visitBtn)
            addView(familyBtn)
            addView(dndBtn)
            addView(startBtn)
        }

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun runMicDiagnostics() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val available = SpeechRecognizer.isRecognitionAvailable(this)
        if (!granted) {
            diagText.text = "MIC: permissao negada, solicitando..."
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        if (!available) {
            diagText.text = "MIC FALHOU: motor de voz indisponivel no aparelho"
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("pt", "BR").toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale algo para testar o J.A.R.B.A.S.")
        }
        try {
            micTestLauncher.launch(intent)
        } catch (e: Exception) {
            diagText.text = "MIC FALHOU ao abrir: ${e.message}"
        }
    }

    private fun ensurePermissionsAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, OverlayService::class.java))
        finish()
    }
}

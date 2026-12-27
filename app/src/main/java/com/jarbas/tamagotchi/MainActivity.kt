package com.jarbas.tamagotchi

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val io = Executors.newSingleThreadExecutor()
    private var engine: JarbasAutonomousEngine? = null
    private var askedOverlayOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            setContentView(R.layout.panel_life_slots)
        } catch (ex: Throwable) {
            setContentView(TextView(this).apply {
                text = "Falha no layout: ${ex.javaClass.simpleName}: ${ex.message}"
                setPadding(32, 32, 32, 32)
            })
            return
        }

        val tvTitle = findViewById<TextView>(R.id.tv_panel_title)
        val btnTest = findViewById<Button>(R.id.btn_test_api)
        val btnClean = findViewById<Button>(R.id.btn_clean_pass)
        val btnGame = findViewById<Button>(R.id.btn_minigame)
        val lvSlots = findViewById<ListView>(R.id.lv_api_slots)

        try {
            engine = JarbasAutonomousEngine(this)
            refreshSlotsList(lvSlots)
        } catch (ex: Throwable) {
            tvTitle.text = "Erro ao iniciar motor: ${ex.javaClass.simpleName}: ${ex.message}"
            return
        }

        syncOverlayState(tvTitle)

        btnTest.setOnClickListener {
            val eng = engine ?: return@setOnClickListener
            btnTest.isEnabled = false
            io.execute {
                val msg = runCatching { eng.testApiSlotsNow() }
                    .getOrElse { "Falha API: ${it.message}" }
                runOnUiThread {
                    tvTitle.text = msg
                    btnTest.isEnabled = true
                    runCatching { refreshSlotsList(lvSlots) }
                }
            }
        }

        btnClean.setOnClickListener {
            val eng = engine ?: return@setOnClickListener
            io.execute {
                val txt = runCatching {
                    val s = eng.tamagotchi.cleanPass()
                    eng.animator.trigger(BodyState.CLEANING, 900L)
                    "Higiene ${s.hygiene.toInt()}% | Passadas: ${s.pendingCleanPasses}"
                }.getOrElse { "Falha ao limpar: ${it.message}" }
                runOnUiThread { tvTitle.text = txt }
            }
        }

        btnGame.setOnClickListener {
            val eng = engine ?: return@setOnClickListener
            io.execute {
                val res = runCatching { eng.runMiniGameMatch() }
                    .getOrElse { "Falha no jogo: ${it.message}" }
                runOnUiThread { tvTitle.text = res }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        findViewById<TextView?>(R.id.tv_panel_title)?.let { syncOverlayState(it) }
    }

    private fun syncOverlayState(tvTitle: TextView) {
        if (Settings.canDrawOverlays(this)) {
            runCatching { startService(Intent(this, OverlayService::class.java)) }
        } else {
            tvTitle.text = "Ative 'Aparecer sobre outros' nas configs do app"
            if (!askedOverlayOnce) {
                askedOverlayOnce = true
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        }
    }

    private fun refreshSlotsList(listView: ListView) {
        val eng = engine ?: return
        val slots = eng.shield.loadSlots()
        val labels = if (slots.isEmpty()) {
            listOf("Nenhum slot cadastrado (modo offline ativo)")
        } else {
            slots.map { slot ->
                val status = when {
                    !slot.enabled -> "PAUSADO"
                    System.currentTimeMillis() < slot.quarantineUntilMs -> "QUARENTENA"
                    else -> "OK"
                }
                "${slot.label} [${slot.dialect}] ${eng.shield.maskKey(slot.apiKey)} — $status"
            }
        }
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }
}

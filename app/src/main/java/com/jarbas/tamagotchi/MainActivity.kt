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
    private lateinit var engine: JarbasAutonomousEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.panel_life_slots)

        engine = JarbasAutonomousEngine(this)

        val tvTitle = findViewById<TextView>(R.id.tv_panel_title)
        val btnTest = findViewById<Button>(R.id.btn_test_api)
        val btnClean = findViewById<Button>(R.id.btn_clean_pass)
        val btnGame = findViewById<Button>(R.id.btn_minigame)
        val lvSlots = findViewById<ListView>(R.id.lv_api_slots)

        refreshSlotsList(lvSlots)

        if (Settings.canDrawOverlays(this)) {
            runCatching { startService(Intent(this, OverlayService::class.java)) }
        } else {
            tvTitle.text = "Ative 'Sobrepor a outros apps' para o overlay"
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        btnTest.setOnClickListener {
            btnTest.isEnabled = false
            io.execute {
                val msg = engine.testApiSlotsNow()
                runOnUiThread {
                    tvTitle.text = msg
                    btnTest.isEnabled = true
                    refreshSlotsList(lvSlots)
                }
            }
        }

        btnClean.setOnClickListener {
            io.execute {
                val s = engine.tamagotchi.cleanPass()
                engine.animator.trigger(BodyState.CLEANING, 900L)
                runOnUiThread {
                    tvTitle.text = "Higiene ${s.hygiene.toInt()}% | Passadas: ${s.pendingCleanPasses}"
                }
            }
        }

        btnGame.setOnClickListener {
            io.execute {
                val res = engine.runMiniGameMatch()
                runOnUiThread { tvTitle.text = res }
            }
        }
    }

    private fun refreshSlotsList(listView: ListView) {
        val slots = engine.shield.loadSlots()
        val labels = if (slots.isEmpty()) {
            listOf("Nenhum slot cadastrado (modo offline ativo)")
        } else {
            slots.map { slot ->
                val status = when {
                    !slot.enabled -> "PAUSADO"
                    System.currentTimeMillis() < slot.quarantineUntilMs -> "QUARENTENA"
                    else -> "OK"
                }
                "${slot.label} [${slot.dialect}] ${engine.shield.maskKey(slot.apiKey)} — $status"
            }
        }
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdown()
    }
}

package com.jarbas.tamagotchi

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

object JarbasSystemAccess {
    enum class Target { OVERLAY, APP_INFO, SOUND, DO_NOT_DISTURB, BATTERY, WIFI, BLUETOOTH, ACCESSIBILITY, DEVELOPER, TTS }

    fun open(context: Context, target: Target) {
        val intent = when (target) {
            Target.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            Target.APP_INFO -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            Target.SOUND -> Intent(Settings.ACTION_SOUND_SETTINGS)
            Target.DO_NOT_DISTURB -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            Target.BATTERY -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            Target.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
            Target.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            Target.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            Target.DEVELOPER -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            Target.TTS -> Intent("com.android.settings.TTS_SETTINGS")
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { runCatching { context.startActivity(fallback) } }
    }
}

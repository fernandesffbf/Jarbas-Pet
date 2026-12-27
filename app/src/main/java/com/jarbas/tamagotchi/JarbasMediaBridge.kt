package com.jarbas.tamagotchi

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore

class JarbasMediaBridge(private val context: Context) {
    private val prefs get() = context.getSharedPreferences("jarbas_media_cache", Context.MODE_PRIVATE)

    fun cacheMukaPackage(packageName: String) = prefs.edit().putString("muka_pkg", packageName).apply()

    fun resolveMukaPackage(): String? {
        val cached = prefs.getString("muka_pkg", null)
        if (!cached.isNullOrBlank() && isInstalled(cached)) return cached
        for (pkg in listOf("com.muka.player", "com.muka.music", "app.muka")) {
            if (isInstalled(pkg)) { cacheMukaPackage(pkg); return pkg }
        }
        return null
    }

    fun playQueryWithMukaFallback(query: String): Boolean {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            ?.setPrimaryClip(ClipData.newPlainText("jarbas_track", query))

        resolveMukaPackage()?.let { mukaPkg ->
            val intents = listOf(
                Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply { setPackage(mukaPkg); putExtra(SearchManager.QUERY, query) },
                Intent(Intent.ACTION_SEARCH).apply { setPackage(mukaPkg); putExtra(SearchManager.QUERY, query) },
                context.packageManager.getLaunchIntentForPackage(mukaPkg)
            )
            if (intents.any { it != null && tryStart(it) }) return true
        }
        return tryStart(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply { putExtra(SearchManager.QUERY, query) })
    }

    fun listMusicPackages(): List<String> = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), 0)
        .map { it.activityInfo.packageName }.distinct()

    private fun isInstalled(pkg: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
        else @Suppress("DEPRECATION") context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) { false }

    private fun tryStart(intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

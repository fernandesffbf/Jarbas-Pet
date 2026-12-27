package com.jarbas.tamagotchi

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService

class JarbasMediaSessionService : NotificationListenerService() {

    enum class TransportCmd { PLAY, PAUSE, NEXT, PREVIOUS, STOP }

    fun sendTransportCommand(cmd: TransportCmd): Boolean {
        val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return false
        val component = ComponentName(this, JarbasMediaSessionService::class.java)
        val controllers: List<MediaController> = runCatching {
            msm.getActiveSessions(component)
        }.getOrDefault(emptyList())

        val target = controllers.firstOrNull() ?: return false
        val controls = target.transportControls
        when (cmd) {
            TransportCmd.PLAY -> controls.play()
            TransportCmd.PAUSE -> controls.pause()
            TransportCmd.NEXT -> controls.skipToNext()
            TransportCmd.PREVIOUS -> controls.skipToPrevious()
            TransportCmd.STOP -> controls.stop()
        }
        return true
    }
}

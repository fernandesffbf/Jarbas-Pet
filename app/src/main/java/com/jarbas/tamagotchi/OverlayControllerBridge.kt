package com.jarbas.tamagotchi

import android.content.Context
import android.graphics.Canvas

class OverlayControllerBridge(private val context: Context) {
    val store = JarbasAtomicStore(context)
    val engine = JarbasClassicTamagotchiEngine(store)
    val networkShield = JarbasNetworkShield(context)
    val mediaBridge = JarbasMediaBridge(context)

    private val renderer = JarbasCanvasRenderer()

    var isPanelOpen: Boolean = false
    var isSleeping: Boolean = false
    var isVisiting: Boolean = false
    var generationId: Long = 0L

    fun onTick() = engine.tick()
    fun onPanelVisibilityChanged(open: Boolean) { isPanelOpen = open }
    fun onBargeIn(): Long = (++generationId)

    fun render(canvas: Canvas, width: Float, height: Float, expression: FaceExpression) {
        val effectiveWidth = if (isPanelOpen) width * 0.55f else width
        renderer.drawScene(canvas, effectiveWidth, height, store.loadState(), isSleeping, expression)
    }

    fun openSettings(target: JarbasSystemAccess.Target) = JarbasSystemAccess.open(context, target)
}

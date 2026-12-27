package com.jarbas.tamagotchi

import android.graphics.RectF

enum class BubbleAction {
    FOOD,
    WATER,
    SLEEP_WAKE,
    REPULSOR,
    SPEAK,
    CLEAN,
    DOCK_EDGE
}

data class BubbleNode(
    val action: BubbleAction,
    val label: String,
    val bounds: RectF
)

class JarbasBubbleMenu {

    fun buildNodes(
        anchorX: Float,
        anchorY: Float,
        screenWidth: Float,
        screenHeight: Float,
        isSleeping: Boolean
    ): List<BubbleNode> {
        val items = listOf(
            BubbleAction.FOOD to "Comida",
            BubbleAction.WATER to "Água",
            BubbleAction.SLEEP_WAKE to if (isSleeping) "Acordar" else "Dormir",
            BubbleAction.REPULSOR to "Repulsor",
            BubbleAction.SPEAK to "Falar",
            BubbleAction.CLEAN to "Limpar",
            BubbleAction.DOCK_EDGE to "Borda"
        )
        val radius = 148f
        val nodeSize = 86f
        val pad = 16f

        return items.mapIndexed { idx, (action, label) ->
            val angle = (2.0 * Math.PI * idx / items.size) - (Math.PI / 2.0)
            val rawLeft = (anchorX + Math.cos(angle) * radius - nodeSize / 2f)
                .toFloat().coerceIn(pad, (screenWidth - nodeSize - pad).coerceAtLeast(pad))
            val rawTop = (anchorY + Math.sin(angle) * radius - nodeSize / 2f)
                .toFloat().coerceIn(pad, (screenHeight - nodeSize - pad).coerceAtLeast(pad))
            BubbleNode(action, label, RectF(rawLeft, rawTop, rawLeft + nodeSize, rawTop + nodeSize))
        }
    }

    fun hitTest(nodes: List<BubbleNode>, x: Float, y: Float): BubbleAction? =
        nodes.firstOrNull { it.bounds.contains(x, y) }?.action

    fun isDragGesture(dx: Float, dy: Float, touchSlop: Float = 18f): Boolean =
        kotlin.math.hypot(dx, dy) > touchSlop || absDrag(dx, dy, touchSlop)

    private fun absDrag(dx: Float, dy: Float, slop: Float): Boolean =
        kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop
}

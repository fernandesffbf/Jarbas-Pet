package com.jarbas.tamagotchi

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

class JarbasCanvasRenderer {
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dirtPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 28f }

    fun drawScene(canvas: Canvas, width: Float, height: Float, state: JarbasVitalState, isSleeping: Boolean, expression: FaceExpression) {
        val persona = JarbasOfflinePersonaBank.byId(state.activeCharacterId)
        val primary = persona?.primaryColorHex?.toInt() ?: 0xFFB91C1C.toInt()
        val secondary = persona?.secondaryColorHex?.toInt() ?: 0xFFD97706.toInt()
        val accent = persona?.accentColorHex?.toInt() ?: 0xFF22D3EE.toInt()

        val cx = width * 0.5f
        val cy = height * 0.55f
        val radius = minOf(width, height) * 0.16f

        bodyPaint.color = if (state.lifeStage == LifeStage.DEAD) Color.DKGRAY else primary
        canvas.drawCircle(cx, cy, radius, bodyPaint)

        accentPaint.color = accent
        canvas.drawCircle(cx - radius * 0.32f, cy - radius * 0.12f, radius * 0.12f, accentPaint)
        canvas.drawCircle(cx + radius * 0.32f, cy - radius * 0.12f, radius * 0.12f, accentPaint)

        accentPaint.color = secondary
        canvas.drawRect(cx - radius * 0.5f, cy + radius * 0.35f, cx + radius * 0.5f, cy + radius * 0.52f, accentPaint)

        val mouthY = cy + radius * 0.22f
        when (expression) {
            FaceExpression.FELIZ -> canvas.drawArc(cx - 24f, mouthY - 12f, cx + 24f, mouthY + 14f, 0f, 180f, false, textPaint)
            FaceExpression.PUTO, FaceExpression.GRITANDO -> canvas.drawLine(cx - 24f, mouthY + 8f, cx + 24f, mouthY - 8f, textPaint)
            else -> canvas.drawLine(cx - 20f, mouthY, cx + 20f, mouthY, textPaint)
        }

        dirtPaint.color = 0xAA854D0E.toInt()
        repeat(state.poopCount.coerceAtMost(5)) { i -> canvas.drawCircle(width * (0.18f + i * 0.14f), height * 0.84f, 18f, dirtPaint) }
        dirtPaint.color = 0x99FACC15.toInt()
        repeat(state.peeCount.coerceAtMost(4)) { i -> canvas.drawOval(width * (0.22f + i * 0.16f), height * 0.88f, width * (0.32f + i * 0.16f), height * 0.93f, dirtPaint) }
        dirtPaint.color = 0xCC84CC16.toInt()
        repeat(state.vomitCount.coerceAtMost(3)) { i -> canvas.drawCircle(width * (0.3f + i * 0.2f), height * 0.78f, 24f, dirtPaint) }
        dirtPaint.color = 0xB35C3A21.toInt()
        repeat(state.screenSplatterCount.coerceAtMost(6)) { i ->
            canvas.drawCircle(((i * 173) % width.toInt()).toFloat(), ((i * 251) % (height * 0.7f).toInt()).toFloat(), 36f, dirtPaint)
        }
        if (isSleeping) canvas.drawText("Zzz", cx + radius * 0.8f, cy - radius * 0.9f, textPaint)
    }
}

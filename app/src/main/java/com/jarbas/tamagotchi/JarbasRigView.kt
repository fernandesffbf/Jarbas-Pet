package com.jarbas.tamagotchi

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View

class JarbasRigView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val renderer = JarbasCanvasRenderer()
    private val animator = JarbasActionAnimator()
    private var state: JarbasVitalState = JarbasVitalState()
    private var expression: FaceExpression = FaceExpression.NEUTRO
    private var sleeping: Boolean = false
    private var lastFrameMs: Long = System.currentTimeMillis()

    fun applyExternalState(newState: JarbasVitalState, newExpr: FaceExpression, isSleeping: Boolean) {
        state = newState
        expression = newExpr
        sleeping = isSleeping
        invalidate()
    }

    fun triggerAction(bodyState: BodyState, durationMs: Long = 1000L) {
        animator.trigger(bodyState, durationMs)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.currentTimeMillis()
        val dt = (now - lastFrameMs).coerceIn(0L, 100L)
        lastFrameMs = now

        animator.advance(dt)
        val (sx, sy) = animator.scaleFactor()

        canvas.save()
        canvas.scale(sx, sy, width * 0.5f, height * 0.55f)
        runCatching {
            renderer.drawScene(canvas, width.toFloat(), height.toFloat(), state, sleeping, expression)
        }
        canvas.restore()

        if (isAttachedToWindow) {
            postInvalidateOnAnimation()
        }
    }
}

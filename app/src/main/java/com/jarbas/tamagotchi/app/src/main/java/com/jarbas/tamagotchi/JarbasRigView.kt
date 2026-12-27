package com.jarbas.tamagotchi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class JarbasRigView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var facing: Float = 1f
    var stepPhase: Float = 0f
    var mood: String = "NEUTRO"
    var isMoving: Boolean = false
    var isSleeping: Boolean = false
    var isCrying: Boolean = false
    var isSick: Boolean = false
    var attackPose: Boolean = false
    var hopOffset: Float = 0f
    var blinkFactor: Float = 1f

    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        color = Color.parseColor("#11141C")
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val redArmor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#C92A2A")
    }

    private val darkArmor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#871919")
    }

    private val goldArmor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F5B700")
    }

    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#44FFFFFF")
    }

    private val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#00E5FF")
    }

    private val tearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#4FC3F7")
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#58000000")
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val baseY = height * 0.86f

        val energyColor = when {
            isSick -> Color.parseColor("#9CCC65")
            isCrying || mood == "TRISTE" -> Color.parseColor("#5E8BFF")
            mood == "PUTO" || mood == "GRITANDO" -> Color.parseColor("#FF3B5C")
            mood == "FELIZ" -> Color.parseColor("#00FF9D")
            mood == "TEDIO" -> Color.parseColor("#FFB800")
            else -> Color.parseColor("#00E5FF")
        }
        visorPaint.color = energyColor

        val shadowScale = (1f - abs(hopOffset) / 65f).coerceIn(0.45f, 1f)
        canvas.save()
        canvas.scale(shadowScale, shadowScale, cx, baseY + 14f)
        canvas.drawOval(cx - 58f, baseY + 3f, cx + 58f, baseY + 23f, shadowPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(cx, baseY + hopOffset)
        canvas.scale(facing, 1f)

        val strideAmp = when {
            isSick -> 10f
            isMoving -> 34f
            else -> 4f
        }
        val legAngle = sin(stepPhase) * strideAmp
        val armAngle = cos(stepPhase) * strideAmp

        drawLimb(canvas, -19f, -54f, -legAngle, 46f, 24f, darkArmor)
        drawLimb(canvas, 19f, -54f, legAngle, 48f, 26f, redArmor)
        drawLimb(canvas, -42f, -94f, armAngle * 0.85f, 44f, 20f, darkArmor)

        canvas.save()
        val lean = if (isMoving && !isSick) 10f else 0f
        canvas.rotate(if (isSleeping) 12f else lean, 0f, -54f)

        val torso = Path().apply {
            moveTo(-37f, -104f)
            quadTo(0f, -116f, 37f, -104f)
            lineTo(29f, -49f)
            quadTo(0f, -42f, -29f, -49f)
            close()
        }
        canvas.drawPath(torso, redArmor)
        canvas.drawPath(torso, outline)

        canvas.drawRoundRect(-33f, -98f, -19f, -56f, 5f, 5f, goldArmor)
        canvas.drawRoundRect(19f, -98f, 33f, -56f, 5f, 5f, goldArmor)

        val pulse = 11.5f + sin(stepPhase * 1.6f) * 2.4f
        val glow = RadialGradient(0f, -78f, pulse * 2.3f, energyColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = glow }
        canvas.drawCircle(0f, -78f, pulse * 2.3f, glowPaint)
        canvas.drawCircle(0f, -78f, pulse, visorPaint)
        canvas.drawCircle(0f, -78f, pulse, outline)

        val frontArmAngle = when {
            attackPose -> -86f
            isSleeping -> 26f
            else -> -armAngle * 0.85f
        }
        drawLimb(canvas, 42f, -94f, frontArmAngle, 46f, 22f, redArmor)

        canvas.save()
        canvas.translate(0f, -112f)
        val headTilt = when {
            isSleeping -> 24f
            isCrying -> 10f
            mood == "PUTO" || mood == "GRITANDO" -> -4f
            else -> sin(stepPhase * 0.55f) * 6f
        }
        canvas.rotate(headTilt)

        val head = Path().apply {
            moveTo(-55f, -28f)
            cubicTo(-55f, -80f, 55f, -80f, 55f, -28f)
            cubicTo(55f, 12f, 29f, 27f, 0f, 27f)
            cubicTo(-29f, 27f, -55f, 12f, -55f, -28f)
            close()
        }
        canvas.drawPath(head, redArmor)
        canvas.drawPath(head, outline)

        canvas.drawOval(-36f, -64f, -10f, -48f, highlightPaint)

        val faceplate = Path().apply {
            moveTo(-34f, -38f)
            lineTo(-8f, -38f)
            lineTo(0f, -22f)
            lineTo(8f, -38f)
            lineTo(34f, -38f)
            lineTo(28f, 6f)
            lineTo(0f, 20f)
            lineTo(-28f, 6f)
            close()
        }
        canvas.drawPath(faceplate, goldArmor)
        canvas.drawPath(faceplate, outline)

        val h = if (isSleeping) 2.5f else (when (mood) {
            "PUTO", "GRITANDO" -> 6.5f
            "FELIZ" -> 12f
            else -> 9.5f
        } * blinkFactor.coerceIn(0.1f, 1f))

        val browTilt = when (mood) {
            "PUTO", "GRITANDO" -> 4f
            "TRISTE", "CHORANDO" -> -4f
            else -> 0f
        }

        canvas.save()
        canvas.rotate(browTilt, -17f, -14f)
        canvas.drawRoundRect(-29f, -19f, -6f, -19f + h, 4f, 4f, visorPaint)
        canvas.restore()

        canvas.save()
        canvas.rotate(-browTilt, 17f, -14f)
        canvas.drawRoundRect(6f, -19f, 29f, -19f + h, 4f, 4f, visorPaint)
        canvas.restore()

        if (isCrying) {
            val dropY = (stepPhase * 12f) % 28f
            canvas.drawOval(-25f, -8f + dropY, -18f, 2f + dropY, tearPaint)
            canvas.drawOval(18f, -8f + dropY, 25f, 2f + dropY, tearPaint)
        }

        canvas.restore()
        canvas.restore()
        canvas.restore()
    }

    private fun drawLimb(
        canvas: Canvas,
        pivotX: Float,
        pivotY: Float,
        angleDeg: Float,
        length: Float,
        thickness: Float,
        paint: Paint
    ) {
        canvas.save()
        canvas.translate(pivotX, pivotY)
        canvas.rotate(angleDeg)
        canvas.drawRoundRect(-thickness / 2f, 0f, thickness / 2f, length, 10f, 10f, paint)
        canvas.drawRoundRect(-thickness / 2f, 0f, thickness / 2f, length, 10f, 10f, outline)
        canvas.drawRoundRect(
            -thickness / 2f - 1f, length - 13f,
            thickness / 2f + 1f, length + 4f,
            6f, 6f, goldArmor
        )
        canvas.restore()
    }
}

package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.sin
import kotlin.random.Random

class ConfettiOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Particle(
        val startX: Float,
        val startY: Float,
        val vx: Float,
        val vy: Float,
        val gravity: Float,
        val swayAmplitude: Float,
        val swayFrequency: Float,
        val swayPhase: Float,
        val startRotation: Float,
        val rotationSpeed: Float,
        val width: Float,
        val height: Float,
        val isCircle: Boolean,
        val color: Int
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val particles = mutableListOf<Particle>()
    private var animator: ValueAnimator? = null
    private var progress = 0f
    private var pendingBurst = false

    private val palette: IntArray by lazy {
        intArrayOf(
            ContextCompat.getColor(context, R.color.moskiller_gold),
            ContextCompat.getColor(context, R.color.jungle_lime),
            ContextCompat.getColor(context, R.color.jungle_sand),
            ContextCompat.getColor(context, R.color.jungle_river),
            ContextCompat.getColor(context, R.color.jungle_orange),
            ContextCompat.getColor(context, R.color.jungle_terracotta),
            ContextCompat.getColor(context, R.color.jungle_meadow),
            ContextCompat.getColor(context, R.color.moskiller_green)
        )
    }

    fun startBurst() {
        if (!PrefsHelper.isEfectosActivos(context)) {
            stopAndClear()
            return
        }

        animator?.removeAllUpdateListeners()
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null

        if (width <= 0 || height <= 0) {
            pendingBurst = true
            return
        }

        pendingBurst = false
        generarParticulas(width.toFloat(), height.toFloat())
        progress = 0f

        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                progress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                    particles.clear()
                    if (animator === animation) {
                        animator = null
                    }
                    invalidate()
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    particles.clear()
                    if (animator === animation) {
                        animator = null
                    }
                    invalidate()
                }
            })
            start()
        }
        invalidate()
    }

    fun pause() {
        animator?.pause()
    }

    fun resume() {
        if (PrefsHelper.isEfectosActivos(context)) {
            animator?.resume()
        } else {
            stopAndClear()
        }
    }

    fun stopAndClear() {
        pendingBurst = false
        animator?.removeAllUpdateListeners()
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
        if (particles.isNotEmpty()) {
            particles.clear()
        }
        progress = 0f
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (pendingBurst && w > 0 && h > 0) {
            pendingBurst = false
            startBurst()
        }
    }

    override fun onDetachedFromWindow() {
        stopAndClear()
        super.onDetachedFromWindow()
    }

    private fun generarParticulas(w: Float, h: Float) {
        particles.clear()
        val density = resources.displayMetrics.density
        val random = Random(System.nanoTime())
        val colors = palette

        repeat(PARTICLE_COUNT) {
            val isCircle = random.nextFloat() < 0.30f
            val baseSize = (6f + random.nextFloat() * 6f) * density
            val pWidth = if (isCircle) baseSize else baseSize * (0.75f + random.nextFloat() * 0.7f)
            val pHeight = if (isCircle) baseSize else baseSize * (1.35f + random.nextFloat() * 0.8f)

            val startX = w * (0.06f + random.nextFloat() * 0.88f)
            val startY = -h * (0.02f + random.nextFloat() * 0.14f)
            val vx = (random.nextFloat() - 0.5f) * (140f * density)
            val vy = (90f + random.nextFloat() * 210f) * density
            val gravity = (340f + random.nextFloat() * 220f) * density

            particles.add(
                Particle(
                    startX = startX,
                    startY = startY,
                    vx = vx,
                    vy = vy,
                    gravity = gravity,
                    swayAmplitude = (10f + random.nextFloat() * 18f) * density,
                    swayFrequency = 2.5f + random.nextFloat() * 3.5f,
                    swayPhase = random.nextFloat() * (Math.PI.toFloat() * 2f),
                    startRotation = random.nextFloat() * 360f,
                    rotationSpeed = (random.nextFloat() - 0.5f) * 540f,
                    width = pWidth,
                    height = pHeight,
                    isCircle = isCircle,
                    color = colors[random.nextInt(colors.size)]
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (particles.isEmpty()) return

        val elapsedSec = progress * (DURATION_MS / 1000f)
        val alphaFactor = if (progress <= 0.58f) {
            1f
        } else {
            (1f - (progress - 0.58f) / 0.42f).coerceIn(0f, 1f)
        }
        val alphaInt = (alphaFactor * 255f).toInt().coerceIn(0, 255)
        if (alphaInt == 0) return

        for (p in particles) {
            val x = p.startX + p.vx * elapsedSec +
                p.swayAmplitude * sin((p.swayFrequency * elapsedSec + p.swayPhase).toDouble()).toFloat()
            val y = p.startY + p.vy * elapsedSec + 0.5f * p.gravity * elapsedSec * elapsedSec
            if (y - p.height > height) continue

            paint.color = p.color
            paint.alpha = alphaInt

            val rot = p.startRotation + p.rotationSpeed * elapsedSec
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(rot)
            if (p.isCircle) {
                canvas.drawCircle(0f, 0f, p.width * 0.5f, paint)
            } else {
                val halfW = p.width * 0.5f
                val halfH = p.height * 0.5f
                rect.set(-halfW, -halfH, halfW, halfH)
                canvas.drawRoundRect(rect, 2f, 2f, paint)
            }
            canvas.restore()
        }
    }

    private companion object {
        const val PARTICLE_COUNT = 45
        const val DURATION_MS = 2860L
    }
}

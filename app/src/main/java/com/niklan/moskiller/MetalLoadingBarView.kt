package com.niklan.moskiller

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Barra de carga metálica animada con engranaje giratorio, spinner radial dorado,
 * segmentos dorados inclinados y texto "CARGANDO..." con contorno grueso.
 */
class MetalLoadingBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val DESIGN_WIDTH = 340f
        private const val DESIGN_HEIGHT = 116f

        private const val GEAR_CX = 58f
        private const val GEAR_CY = 60f
        private const val GEAR_TEETH = 8
        private const val GEAR_OUTER_R = 49f
        private const val GEAR_INNER_R = 38.5f
        private const val GEAR_CORE_R = 27.5f

        private const val TRACK_LEFT = 72f
        private const val TRACK_RIGHT = 328f
        private const val TRACK_TOP = 57f
        private const val TRACK_BOTTOM = 99f

        private const val FILL_START_X = 80f
        private const val FILL_END_X = 318f
        private const val BAR_WIDTH = 12.5f
        private const val BAR_GAP = 4.5f
        private const val BAR_PITCH = BAR_WIDTH + BAR_GAP
        private const val BAR_SLANT = 9.5f
    }

    var loadingText: String = "CARGANDO..."
        set(value) {
            field = value
            invalidate()
        }

    var maxProgress: Float = 100f
        set(value) {
            field = value.coerceAtLeast(1f)
            invalidate()
        }

    private var _progress: Float = 62f

    var progress: Float
        get() = _progress
        set(value) {
            progressAnimator?.cancel()
            progressAnimator = null
            setProgressInternal(value)
        }

    var isIndeterminate: Boolean = false
        set(value) {
            if (value) {
                progressAnimator?.cancel()
                progressAnimator = null
            }
            field = value
            updateLoopState()
            invalidate()
        }

    private fun setProgressInternal(value: Float) {
        _progress = value.coerceIn(0f, maxProgress)
        invalidate()
    }

    // Estado de animaciones
    private var gearRotationDeg = 0f
    private var spinnerPhase = 0f
    private var shimmerPhase = 0f
    private var indeterminatePhase = 0f

    private var loopAnimator: ValueAnimator? = null
    private var progressAnimator: ValueAnimator? = null

    // Geometría precalculada en espacio de diseño (340 x 116)
    private val gearPath = Path()
    private val trackOuterRect = RectF(TRACK_LEFT, TRACK_TOP, TRACK_RIGHT, TRACK_BOTTOM)
    private val trackBorderRect = RectF(TRACK_LEFT - 3.5f, TRACK_TOP - 3.5f, TRACK_RIGHT + 3.5f, TRACK_BOTTOM + 3.5f)
    private val trackInnerBorderRect = RectF(TRACK_LEFT + 5.5f, TRACK_TOP + 5.5f, TRACK_RIGHT - 5.5f, TRACK_BOTTOM - 5.5f)
    private val trackInnerRect = RectF(TRACK_LEFT + 8f, TRACK_TOP + 8f, TRACK_RIGHT - 8f, TRACK_BOTTOM - 8f)
    private val trackInnerClipPath = Path()
    private val progressClipPath = Path()
    private val barPath = Path()
    private val spokeRect = RectF()

    // Paints reutilizables
    private val blackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F1012")
        style = Paint.Style.FILL
    }

    private val gearFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        pathEffect = CornerPathEffect(2.6f)
        shader = LinearGradient(
            GEAR_CX - GEAR_OUTER_R, GEAR_CY - GEAR_OUTER_R,
            GEAR_CX + GEAR_OUTER_R, GEAR_CY + GEAR_OUTER_R,
            intArrayOf(
                Color.parseColor("#D5DADF"),
                Color.parseColor("#9DA4A9"),
                Color.parseColor("#B6BDC2"),
                Color.parseColor("#6E757A"),
                Color.parseColor("#4F5559"),
                Color.parseColor("#868D92")
            ),
            floatArrayOf(0f, 0.25f, 0.45f, 0.7f, 0.88f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val gearOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0E0F11")
        style = Paint.Style.STROKE
        strokeWidth = 6.8f
        strokeJoin = Paint.Join.ROUND
        pathEffect = CornerPathEffect(2.6f)
    }

    private val gearInnerBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.2f
        shader = LinearGradient(
            GEAR_CX - 34f, GEAR_CY - 34f,
            GEAR_CX + 34f, GEAR_CY + 34f,
            Color.parseColor("#DCE1E5"),
            Color.parseColor("#3E4347"),
            Shader.TileMode.CLAMP
        )
    }

    private val gearCoreBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            GEAR_CX, GEAR_CY - GEAR_CORE_R,
            GEAR_CX, GEAR_CY + GEAR_CORE_R,
            Color.parseColor("#111214"),
            Color.parseColor("#232528"),
            Shader.TileMode.CLAMP
        )
    }

    private val gearCoreRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.6f
        color = Color.parseColor("#0C0D0F")
    }

    private val spokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val spokeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val trackBezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            0f, TRACK_TOP, 0f, TRACK_BOTTOM,
            intArrayOf(
                Color.parseColor("#B4BBC0"),
                Color.parseColor("#7E858B"),
                Color.parseColor("#545A5F"),
                Color.parseColor("#757C82"),
                Color.parseColor("#3F4448")
            ),
            floatArrayOf(0f, 0.25f, 0.55f, 0.85f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val trackHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#44FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
    }

    private val trackWellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            0f, trackInnerRect.top, 0f, trackInnerRect.bottom,
            intArrayOf(
                Color.parseColor("#0D0E10"),
                Color.parseColor("#1B1D20"),
                Color.parseColor("#131518")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val goldBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(
            0f, trackInnerRect.top, 0f, trackInnerRect.bottom,
            intArrayOf(
                Color.parseColor("#FFF4B8"),
                Color.parseColor("#F5CC60"),
                Color.parseColor("#D6992D"),
                Color.parseColor("#AF7018"),
                Color.parseColor("#D79E38")
            ),
            floatArrayOf(0f, 0.26f, 0.58f, 0.84f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val goldBarHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#55FFFCE0")
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
    }

    private val shimmerMatrix = Matrix()
    private val shimmerShader = LinearGradient(
        -26f, trackInnerRect.top + 1.5f,
        26f, trackInnerRect.bottom - 1.5f,
        intArrayOf(
            Color.TRANSPARENT,
            Color.parseColor("#55FFFBE0"),
            Color.TRANSPARENT
        ),
        floatArrayOf(0f, 0.5f, 1f),
        Shader.TileMode.CLAMP
    )

    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = shimmerShader
    }

    private val textStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0E0F11")
        style = Paint.Style.STROKE
        strokeWidth = 7.4f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        textSize = 31.5f
        letterSpacing = 0.02f
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    private val textFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textSize = 31.5f
        letterSpacing = 0.02f
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        shader = LinearGradient(
            0f, 20f, 0f, 50f,
            intArrayOf(
                Color.parseColor("#FCEBB0"),
                Color.parseColor("#E9C067"),
                Color.parseColor("#C79136")
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    init {
        if (attrs != null) {
            val ta = context.obtainStyledAttributes(attrs, R.styleable.MetalLoadingBarView)
            try {
                ta.getString(R.styleable.MetalLoadingBarView_loadingText)?.let {
                    loadingText = it
                }
                maxProgress = ta.getFloat(R.styleable.MetalLoadingBarView_maxProgress, 100f)
                setProgressInternal(ta.getFloat(R.styleable.MetalLoadingBarView_progress, 62f))
                isIndeterminate = ta.getBoolean(R.styleable.MetalLoadingBarView_indeterminate, false)
            } finally {
                ta.recycle()
            }
        }

        buildGearPath()
        val innerRadius = trackInnerRect.height() / 2f
        trackInnerClipPath.addRoundRect(trackInnerRect, innerRadius, innerRadius, Path.Direction.CW)
    }

    private fun buildGearPath() {
        gearPath.reset()
        val stepDeg = 360.0 / GEAR_TEETH
        // Cada diente ocupa una proporción equilibrada con costados ligeramente cónicos
        for (i in 0 until GEAR_TEETH) {
            val baseAngle = i * stepDeg - 90.0
            val a0 = Math.toRadians(baseAngle - stepDeg * 0.25)
            val a1 = Math.toRadians(baseAngle - stepDeg * 0.16)
            val a2 = Math.toRadians(baseAngle + stepDeg * 0.16)
            val a3 = Math.toRadians(baseAngle + stepDeg * 0.25)

            val x0 = GEAR_CX + (GEAR_INNER_R * cos(a0)).toFloat()
            val y0 = GEAR_CY + (GEAR_INNER_R * sin(a0)).toFloat()
            val x1 = GEAR_CX + (GEAR_OUTER_R * cos(a1)).toFloat()
            val y1 = GEAR_CY + (GEAR_OUTER_R * sin(a1)).toFloat()
            val x2 = GEAR_CX + (GEAR_OUTER_R * cos(a2)).toFloat()
            val y2 = GEAR_CY + (GEAR_OUTER_R * sin(a2)).toFloat()
            val x3 = GEAR_CX + (GEAR_INNER_R * cos(a3)).toFloat()
            val y3 = GEAR_CY + (GEAR_INNER_R * sin(a3)).toFloat()

            if (i == 0) {
                gearPath.moveTo(x0, y0)
            } else {
                gearPath.lineTo(x0, y0)
            }
            gearPath.lineTo(x1, y1)
            gearPath.lineTo(x2, y2)
            gearPath.lineTo(x3, y3)
        }
        gearPath.close()
    }

    /**
     * Anima suavemente el progreso desde el valor actual hasta [targetProgress].
     */
    fun animateProgressTo(targetProgress: Float, durationMs: Long = 1000L) {
        isIndeterminate = false
        progressAnimator?.cancel()
        progressAnimator = null
        val clamped = targetProgress.coerceIn(0f, maxProgress)
        if (!efectosActivos()) {
            setProgressInternal(clamped)
            return
        }
        progressAnimator = ValueAnimator.ofFloat(_progress, clamped).apply {
            duration = durationMs.coerceAtLeast(100L)
            interpolator = DecelerateInterpolator(1.3f)
            addUpdateListener { anim ->
                setProgressInternal(anim.animatedValue as Float)
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val defaultW = (300f * density).toInt()
        val defaultH = (defaultW * (DESIGN_HEIGHT / DESIGN_WIDTH)).toInt()

        val wMode = MeasureSpec.getMode(widthMeasureSpec)
        val wSize = MeasureSpec.getSize(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val hSize = MeasureSpec.getSize(heightMeasureSpec)

        val measuredW = when (wMode) {
            MeasureSpec.EXACTLY -> wSize
            MeasureSpec.AT_MOST -> min(defaultW, wSize)
            else -> defaultW
        }

        val desiredHForW = (measuredW * (DESIGN_HEIGHT / DESIGN_WIDTH)).toInt()
        val measuredH = when (hMode) {
            MeasureSpec.EXACTLY -> hSize
            MeasureSpec.AT_MOST -> min(desiredHForW, hSize)
            else -> if (wMode == MeasureSpec.EXACTLY) desiredHForW else defaultH
        }

        setMeasuredDimension(measuredW, measuredH)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateLoopState()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopAnimations()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateLoopState()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateLoopState()
    }

    private fun efectosActivos(): Boolean {
        return !isInEditMode && PrefsHelper.isEfectosActivos(context)
    }

    private fun shouldRunLoop(): Boolean {
        return efectosActivos()
    }

    private fun updateLoopState() {
        val shouldRun = isAttachedToWindow &&
            windowVisibility == VISIBLE &&
            isShown &&
            !isInEditMode &&
            shouldRunLoop()
        if (shouldRun) {
            startLoopAnimation()
        } else {
            loopAnimator?.cancel()
            loopAnimator = null
        }
    }

    private fun startLoopAnimation() {
        if (isInEditMode) return
        if (loopAnimator?.isRunning == true) return

        var lastTimeNs = System.nanoTime()
        loopAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val now = System.nanoTime()
                val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                lastTimeNs = now

                // Engranaje gira suave en sentido horario (~55°/seg)
                gearRotationDeg = (gearRotationDeg + dt * 55f) % 360f
                // Spinner interior gira más rápido (~1.15 vueltas/seg)
                spinnerPhase = (spinnerPhase + dt * 9.2f) % 8f
                // Brillo metálico recorre las barras doradas
                shimmerPhase = (shimmerPhase + dt * 0.65f) % 1f
                // Fase indeterminada (si está activa)
                if (isIndeterminate) {
                    indeterminatePhase = (indeterminatePhase + dt * 0.72f) % 1f
                }

                invalidate()
            }
            start()
        }
    }

    private fun stopAnimations() {
        loopAnimator?.cancel()
        loopAnimator = null
        progressAnimator?.cancel()
        progressAnimator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val availW = (width - paddingLeft - paddingRight).toFloat().coerceAtLeast(1f)
        val availH = (height - paddingTop - paddingBottom).toFloat().coerceAtLeast(1f)
        val scale = min(availW / DESIGN_WIDTH, availH / DESIGN_HEIGHT)
        val dx = paddingLeft + (availW - DESIGN_WIDTH * scale) / 2f
        val dy = paddingTop + (availH - DESIGN_HEIGHT * scale) / 2f

        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)

        // 1. Barra horizontal metálica y segmentos dorados (detrás del engranaje)
        drawTrackAndBars(canvas)

        // 2. Texto "CARGANDO..." sobre la barra
        drawLoadingLabel(canvas)

        // 3. Engranaje metálico giratorio + núcleo radial animado
        drawGearAndSpinner(canvas)

        canvas.restore()
    }

    private fun drawTrackAndBars(canvas: Canvas) {
        val outerBorderRadius = trackBorderRect.height() / 2f
        val bezelRadius = trackOuterRect.height() / 2f
        val innerBorderRadius = trackInnerBorderRect.height() / 2f
        val innerRadius = trackInnerRect.height() / 2f

        // Borde negro grueso exterior
        canvas.drawRoundRect(trackBorderRect, outerBorderRadius, outerBorderRadius, blackFillPaint)
        // Marco metálico
        canvas.drawRoundRect(trackOuterRect, bezelRadius, bezelRadius, trackBezelPaint)
        // Brillo sutil superior del marco
        canvas.drawRoundRect(
            trackOuterRect.left + 1.5f,
            trackOuterRect.top + 1.5f,
            trackOuterRect.right - 1.5f,
            trackOuterRect.bottom - 1.5f,
            bezelRadius - 1.5f,
            bezelRadius - 1.5f,
            trackHighlightPaint
        )
        // Contorno negro interno y cavidad oscura
        canvas.drawRoundRect(trackInnerBorderRect, innerBorderRadius, innerBorderRadius, blackFillPaint)
        canvas.drawRoundRect(trackInnerRect, innerRadius, innerRadius, trackWellPaint)

        // Segmentos dorados inclinados dentro de la cavidad
        canvas.save()
        canvas.clipPath(trackInnerClipPath)

        val effectiveStart = FILL_START_X - BAR_SLANT
        val effectiveWidth = FILL_END_X - effectiveStart
        val fillWidth = FILL_END_X - FILL_START_X
        val clipStartX: Float
        val clipEndX: Float
        if (isIndeterminate) {
            val phase = if (efectosActivos()) indeterminatePhase else 0.5f
            val bandWidth = effectiveWidth * 0.45f
            val travel = effectiveWidth + bandWidth
            clipEndX = effectiveStart + phase * travel
            clipStartX = clipEndX - bandWidth
        } else {
            val fraction = (_progress / maxProgress).coerceIn(0f, 1f)
            clipStartX = effectiveStart
            clipEndX = effectiveStart + effectiveWidth * fraction
        }

        if (clipEndX > effectiveStart && clipEndX > clipStartX) {
            // Recorte con borde inclinado para que el avance sea paralelo a las barras
            progressClipPath.reset()
            progressClipPath.moveTo(clipStartX + BAR_SLANT, trackInnerRect.top - 2f)
            progressClipPath.lineTo(clipEndX + BAR_SLANT, trackInnerRect.top - 2f)
            progressClipPath.lineTo(clipEndX, trackInnerRect.bottom + 2f)
            progressClipPath.lineTo(clipStartX, trackInnerRect.bottom + 2f)
            progressClipPath.close()

            canvas.save()
            canvas.clipPath(progressClipPath)

            val topY = trackInnerRect.top + 1.5f
            val bottomY = trackInnerRect.bottom - 1.5f

            var x = FILL_START_X - BAR_PITCH
            while (x < FILL_END_X + BAR_PITCH) {
                barPath.reset()
                barPath.moveTo(x + BAR_SLANT, topY)
                barPath.lineTo(x + BAR_SLANT + BAR_WIDTH, topY)
                barPath.lineTo(x + BAR_WIDTH, bottomY)
                barPath.lineTo(x, bottomY)
                barPath.close()

                canvas.drawPath(barPath, goldBarPaint)
                canvas.drawPath(barPath, goldBarHighlightPaint)
                x += BAR_PITCH
            }

            // Destello metálico deslizante sobre las barras visibles
            if (efectosActivos()) {
                val sheenX = FILL_START_X - 40f + shimmerPhase * (fillWidth + 100f)
                shimmerMatrix.setTranslate(sheenX, 0f)
                shimmerShader.setLocalMatrix(shimmerMatrix)
                canvas.drawRect(trackInnerRect, shimmerPaint)
            }

            canvas.restore()
        }

        canvas.restore()
    }

    private fun drawLoadingLabel(canvas: Canvas) {
        if (loadingText.isEmpty()) return
        val textX = 112f
        val textY = 46f
        canvas.drawText(loadingText, textX, textY, textStrokePaint)
        canvas.drawText(loadingText, textX, textY, textFillPaint)
    }

    private fun drawGearAndSpinner(canvas: Canvas) {
        // Engranaje exterior rotando
        canvas.save()
        canvas.rotate(gearRotationDeg, GEAR_CX, GEAR_CY)
        canvas.drawPath(gearPath, gearOutlinePaint)
        canvas.drawPath(gearPath, gearFillPaint)
        canvas.drawCircle(GEAR_CX, GEAR_CY, 33.5f, gearInnerBevelPaint)
        canvas.restore()

        // Núcleo circular oscuro (fijo)
        canvas.drawCircle(GEAR_CX, GEAR_CY, GEAR_CORE_R + 1.5f, gearCoreRingPaint)
        canvas.drawCircle(GEAR_CX, GEAR_CY, GEAR_CORE_R, gearCoreBgPaint)

        // 8 cápsulas radiales animadas con degradado dorado
        val spokeW = 6.2f
        val spokeTop = -21.8f
        val spokeBottom = -9.6f
        val spokeCorner = spokeW / 2f

        for (i in 0 until 8) {
            // Distancia angular respecto al punto más brillante (0 = líder brillante)
            val diff = ((spinnerPhase - i) % 8f + 8f) % 8f
            // Curva de intensidad suave: el líder brilla intenso y se atenúa hacia atrás
            val intensity = when {
                diff < 1f -> 1f - diff * 0.22f
                diff < 5.5f -> (1f - ((diff - 1f) / 4.5f)).coerceIn(0f, 1f) * 0.78f
                else -> 0.08f
            }.coerceIn(0.08f, 1f)

            val angleDeg = i * 45f

            canvas.save()
            canvas.translate(GEAR_CX, GEAR_CY)
            canvas.rotate(angleDeg)

            // Halo suave en los segmentos más brillantes
            if (intensity > 0.45f) {
                val glowAlpha = ((intensity - 0.45f) * 180f).toInt().coerceIn(0, 120)
                spokeGlowPaint.color = Color.argb(glowAlpha, 255, 224, 122)
                spokeRect.set(
                    -spokeW * 0.85f,
                    spokeTop - 1.6f,
                    spokeW * 0.85f,
                    spokeBottom + 1.6f
                )
                canvas.drawRoundRect(spokeRect, spokeCorner * 1.4f, spokeCorner * 1.4f, spokeGlowPaint)
            }

            spokePaint.color = blendGoldenSpokeColor(intensity)
            spokeRect.set(-spokeW / 2f, spokeTop, spokeW / 2f, spokeBottom)
            canvas.drawRoundRect(spokeRect, spokeCorner, spokeCorner, spokePaint)

            canvas.restore()
        }
    }

    private fun blendGoldenSpokeColor(intensity: Float): Int {
        // De bronce oscuro (#433B2C) a dorado cálido (#E6C06A) hasta crema brillante (#FFF2AE)
        val r: Int
        val g: Int
        val b: Int
        if (intensity < 0.6f) {
            val t = intensity / 0.6f
            r = (0x43 + (0xE6 - 0x43) * t).toInt()
            g = (0x3B + (0xC0 - 0x3B) * t).toInt()
            b = (0x2C + (0x6A - 0x2C) * t).toInt()
        } else {
            val t = (intensity - 0.6f) / 0.4f
            r = (0xE6 + (0xFF - 0xE6) * t).toInt()
            g = (0xC0 + (0xF2 - 0xC0) * t).toInt()
            b = (0x6A + (0xAE - 0x6A) * t).toInt()
        }
        return Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
    }
}

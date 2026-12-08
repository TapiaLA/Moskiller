package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import androidx.appcompat.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.Animatable
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Choreographer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Random
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

class GameActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_NIVEL_ID = "NIVEL_ID"
        const val EXTRA_MODO_JUEGO = "MODO_JUEGO"
        const val EXTRA_PUNTAJE = "PUNTAJE"
        const val EXTRA_ESTRELLAS = "ESTRELLAS"
        const val EXTRA_VICTORIA = "VICTORIA"
        private const val VIDAS_MAX = 3
        private const val DURACION_VENENO_MS = 3000L
        private const val DURACION_MANCHA_MS = 2500L

        private val COLOR_GOLD = Color.parseColor("#FFD700")
        private val COLOR_CRIT_AMBER = Color.parseColor("#FFE082")
        private val COLOR_BLOOD_RED = Color.parseColor("#C0392B")
        private val COLOR_BUG_GREEN = Color.parseColor("#2ECC71")
        private val COLOR_POISON_LIME = Color.parseColor("#CCFF00")
        private val COLOR_EXPLOSIVE_PINK = Color.parseColor("#FF2A5F")
        private val COLOR_ESCAPE_RED = Color.parseColor("#FF5252")
    }

    // --- DATA CLASS PARA FÍSICAS Y ESTADO DE MOSQUITOS ---
    private data class MosquitoEntity(
        val view: View,
        val iconView: ImageView,
        val tipo: TipoMosquito,
        var hp: Int,
        val maxHp: Int,
        var posX: Float,
        var posY: Float,
        var targetX: Float,
        var targetY: Float,
        var speed: Float,
        var buzzPhase: Float,
        val buzzFreq: Float,
        val buzzAmp: Float,
        val sizePx: Int,
        val viewSizePx: Int,
        val baseScale: Float,
        var vx: Float,
        var vy: Float,
        var currentAngleDeg: Float,
        var renderX: Float,
        var renderY: Float,
        var nextRetargetSec: Float,
        var wingPhase: Float,
        var spawnProgress: Float = 0f,
        var hitAnimUntilMs: Long = 0L,
        val isExplosivePool: Boolean,
        val warningBadgeView: ImageView? = null,
        var animGeneration: Int = 0,
        var isSquished: Boolean = false,
        var aliveTimeMs: Long = 0L
    )

    private data class ExplosiveMosquitoViews(
        val container: FrameLayout,
        val icon: ImageView,
        val warningBadge: ImageView
    )

    private data class MosquitoViews(
        val root: View,
        val icon: ImageView,
        val warningBadge: ImageView? = null
    )

    // Configuración del nivel y modo actual
    private lateinit var nivelConfig: NivelConfig
    private lateinit var modoJuego: ModoJuego

    // Estado de la partida
    private var puntaje = 0
    private var bajasActuales = 0
    private var vidas = VIDAS_MAX
    private var juegoActivo = true
    private var pausaManual = false
    private var pausadoPorSistema = false
    private var partidaTerminada = false

    // Temporizadores y modo infinito
    private var timer: CountDownTimer? = null
    private var milisegundosRestantes: Long = 30000L
    private var segundosInfinito = 0
    private var oleadaInfinito = 1

    // Vistas HUD y juego
    private lateinit var tvPuntaje: TextView
    private lateinit var tvTiempo: TextView
    private lateinit var tvMetaJuego: TextView
    private lateinit var tvBannerOleada: TextView
    private lateinit var layoutVidas: LinearLayout
    private lateinit var ivVidas: List<ImageView>
    private lateinit var ivFondoJuego: ImageView
    private lateinit var contenedor: FrameLayout
    private lateinit var layerSplats: FrameLayout
    private lateinit var layerMosquitos: FrameLayout
    private lateinit var layerEffects: FrameLayout
    private lateinit var ivMeowl: ImageView
    private lateinit var overlayRaidCloud: ImageView
    private lateinit var overlayMatamoscas: ImageView
    private lateinit var overlayVeneno: FrameLayout
    private lateinit var tvAvisoVeneno: TextView
    private lateinit var overlayDanio: View

    private lateinit var btnRaid: MaterialButton
    private lateinit var btnMatamoscas: MaterialButton
    private lateinit var btnPausa: ImageButton

    private var cantRaid = 3
    private var cantMatamoscas = 1

    // Estado del gas venenoso
    private var venenoActivo = false
    private var venenoSwipeAcumulado = 0f
    private var ultimoTouchX = 0f
    private var ultimoTouchY = 0f

    // Diálogo de pausa activo
    private var dialogPausa: AlertDialog? = null

    private val random = Random()
    private val handler = Handler(Looper.getMainLooper())
    private val choreographer = Choreographer.getInstance()
    private var lastFrameTimeNanos: Long = 0L
    private val mosquitoList = mutableListOf<MosquitoEntity>()
    private val baseMosquitoPool = ArrayDeque<ImageView>()
    private val explosiveMosquitoPool = ArrayDeque<ExplosiveMosquitoViews>()
    private val textViewPool = ArrayDeque<TextView>()
    private val floatingTextHideRunnables = HashMap<TextView, Runnable>()
    private val splatViewPool = ArrayDeque<ImageView>()
    private val tapRipplePool = ArrayDeque<ImageView>()
    private val shockwavePool = ArrayDeque<ImageView>()

    private var baseMosquitoViewPx = 0
    private var explosiveMosquitoViewPx = 0
    private var splatBaseSizePx = 0
    private var tapRippleSizePx = 0
    private var shockwaveBaseSizePx = 0

    // Interpoladores reutilizables
    private val decelerateInterp = DecelerateInterpolator(2.0f)
    private val accelerateInterp = AccelerateInterpolator(1.5f)
    private val overshootInterp = OvershootInterpolator(2.2f)
    private val swatterOvershootInterp = OvershootInterpolator(1.6f)
    private val accelerateDecelerateInterp = AccelerateDecelerateInterpolator()

    // Animadores y estado de animaciones HUD / combate
    private var bannerInicioMostrado = false
    private var finPartidaRunnable: Runnable? = null
    private var heartLowPulseAnimator: AnimatorSet? = null
    private var meowlIdleAnimator: ObjectAnimator? = null
    private var venenoTextAnimator: ObjectAnimator? = null
    private var meowlAlertaActiva = false
    private var meowlDamageFlashUntilMs = 0L

    // Estado de Screen Shake amortiguado por VSync
    private var shakeDurationSec = 0.31f
    private var shakeRemainingSec = 0f
    private var shakeMagnitudePx = 0f
    private var shakePhase = 0f

    private var cachedAnchoRef = 0
    private var cachedAltoRef = 0
    private var cachedMeowlCenterX = 0f
    private var cachedMeowlCenterY = 0f
    private var cachedMeowlRadio = 0f

    private val layoutChangeListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        actualizarDimensionesCacheadas()
    }

    private var vibrator: Vibrator? = null
    private lateinit var soundManager: SoundManager
    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private var avisoOfflineMostrado = false

    // Loop de físicas de vuelo sincronizado con VSync
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!juegoActivo || partidaTerminada) return

            val dtSec = if (lastFrameTimeNanos == 0L) {
                1f / 60f
            } else {
                ((frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            }
            lastFrameTimeNanos = frameTimeNanos
            val dtMs = (dtSec * 1000f).toLong().coerceAtLeast(1L)

            actualizarScreenShake(dtSec)
            actualizarFisicasMosquitos(dtMs, dtSec)

            if (juegoActivo && !partidaTerminada) {
                choreographer.postFrameCallback(this)
            }
        }
    }

    // Loop de generación de mosquitos
    private val spawnRunnable = object : Runnable {
        override fun run() {
            if (!juegoActivo || partidaTerminada) return

            val maxActual = obtenerMaxMosquitos()
            val cantidadActual = mosquitoList.count { !it.isSquished }
            if (cantidadActual < maxActual) {
                val spawnCount = if (cantidadActual < 3) random.nextInt(2) + 1 else 1
                for (i in 0 until spawnCount) {
                    if (mosquitoList.count { !it.isSquished } < maxActual) {
                        crearMosquito()
                    }
                }
            }

            handler.postDelayed(this, calcularDelaySpawn())
        }
    }

    // Contador de tiempo y oleadas para modo INFINITO (cada 1s)
    private val infinitoTickRunnable = object : Runnable {
        override fun run() {
            if (!juegoActivo || partidaTerminada || modoJuego != ModoJuego.INFINITO) return

            segundosInfinito++
            tvTiempo.text = "Tiempo: ${segundosInfinito}s"

            val nuevaOleada = (segundosInfinito / 15) + 1
            if (nuevaOleada != oleadaInfinito) {
                oleadaInfinito = nuevaOleada
                actualizarHUDMeta()
                mostrarBannerOleada("¡Oleada $oleadaInfinito! Mayor velocidad")
            }

            handler.postDelayed(this, 1000L)
        }
    }

    private val bannerOleadaHideRunnable = Runnable {
        if (isFinishing || isDestroyed) return@Runnable
        tvBannerOleada.animate().setListener(null)
        tvBannerOleada.animate().cancel()
        if (!PrefsHelper.isEfectosActivos(this)) {
            tvBannerOleada.visibility = View.GONE
            tvBannerOleada.alpha = 0f
            tvBannerOleada.translationY = 0f
            return@Runnable
        }
        tvBannerOleada.animate()
            .alpha(0f)
            .translationY(-dpToPx(12).toFloat())
            .setDuration(310L)
            .setInterpolator(accelerateInterp)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    tvBannerOleada.animate().setListener(null)
                    tvBannerOleada.visibility = View.GONE
                    tvBannerOleada.translationY = 0f
                }
            })
    }

    // Runnable para limpiar automáticamente el gas venenoso tras 3 segundos
    private val venenoDismissRunnable = Runnable {
        ocultarGasVenenoso()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        soundManager = SoundManager.getInstance(this)
        inicializarVibrador()
        cargarConfiguracionNivel()
        enlazarVistas()
        inicializarPoolsVistas()
        configurarToqueContenedor()
        actualizarDimensionesCacheadas()
        contenedor.addOnLayoutChangeListener(layoutChangeListener)
        ivMeowl.addOnLayoutChangeListener(layoutChangeListener)

        // Cargar inventario local inmediato como respaldo offline
        cantRaid = PrefsHelper.getStockHerramientaLocal(this, "raid")
        cantMatamoscas = PrefsHelper.getStockHerramientaLocal(this, "matamoscas")
        actualizarBotonHerramientas()

        configurarOverlayVeneno()
        configurarHerramientas()
        cargarInventarioFirebase()

        // Configuración inicial del HUD y fondo según el nivel/modo
        ivFondoJuego.setImageResource(nivelConfig.fondoResId)
        actualizarHUDVidas()
        actualizarHUDMeta()
        tvPuntaje.text = "Puntos: $puntaje"

        if (modoJuego == ModoJuego.DEFENSA) {
            ivMeowl.visibility = View.VISIBLE
            ivMeowl.setImageResource(R.drawable.ic_meowl)
            PrefsHelper.aplicarTinteSkinMeowl(this, ivMeowl)
        } else {
            ivMeowl.visibility = View.GONE
        }

        AnimUtils.aplicarFeedbackTactil(btnPausa)
        btnPausa.setOnClickListener {
            mostrarMenuPausa()
        }

        // Iniciamos bucles del juego
        iniciarBuclesDeJuego()
    }

    private fun cargarConfiguracionNivel() {
        val nivelIdExtra = intent.getIntExtra(EXTRA_NIVEL_ID, 1)
        val modoExtraStr = intent.getStringExtra(EXTRA_MODO_JUEGO)
        val modoParseado = modoExtraStr?.let {
            runCatching { ModoJuego.valueOf(it.uppercase()) }.getOrNull()
        }

        nivelConfig = if (modoParseado == ModoJuego.INFINITO) {
            RepositorioNiveles.obtenerConfigInfinito()
        } else {
            val baseConfig = RepositorioNiveles.obtenerNivel(nivelIdExtra)
            if (modoParseado != null && modoParseado != baseConfig.modo) {
                baseConfig.copy(modo = modoParseado)
            } else {
                baseConfig
            }
        }

        modoJuego = nivelConfig.modo
        milisegundosRestantes = (nivelConfig.duracionSegundos.coerceAtLeast(1) * 1000L)
    }

    private fun enlazarVistas() {
        tvPuntaje = findViewById(R.id.tvPuntajeJuego)
        tvTiempo = findViewById(R.id.tvTiempo)
        tvMetaJuego = findViewById(R.id.tvMetaJuego)
        tvBannerOleada = findViewById(R.id.tvBannerOleada)
        layoutVidas = findViewById(R.id.layoutVidas)
        ivVidas = listOf(
            findViewById(R.id.ivVida1),
            findViewById(R.id.ivVida2),
            findViewById(R.id.ivVida3)
        )
        ivFondoJuego = findViewById(R.id.ivFondoJuego)
        contenedor = findViewById(R.id.contenedorJuego)
        layerSplats = findViewById(R.id.layerSplats)
        layerMosquitos = findViewById(R.id.layerMosquitos)
        layerEffects = findViewById(R.id.layerEffects)
        ivMeowl = findViewById(R.id.ivMeowl)
        overlayRaidCloud = findViewById(R.id.overlayRaidCloud)
        overlayMatamoscas = findViewById(R.id.overlayMatamoscas)
        overlayVeneno = findViewById(R.id.overlayVeneno)
        tvAvisoVeneno = findViewById(R.id.tvAvisoVeneno)
        overlayDanio = findViewById(R.id.overlayDanio)

        btnRaid = findViewById(R.id.btnRaid)
        btnMatamoscas = findViewById(R.id.btnMatamoscas)
        btnPausa = findViewById(R.id.btnPausa)
    }

    private fun inicializarPoolsVistas() {
        baseMosquitoViewPx = dpToPx(80)
        explosiveMosquitoViewPx = dpToPx(72)
        splatBaseSizePx = dpToPx(72)
        tapRippleSizePx = dpToPx(44)
        shockwaveBaseSizePx = dpToPx(92)

        repeat(14) {
            baseMosquitoPool.addLast(crearVistaMosquitoBase())
        }
        repeat(6) {
            explosiveMosquitoPool.addLast(crearVistaMosquitoExplosivo())
        }
        repeat(12) {
            splatViewPool.addLast(crearVistaMancha())
        }
        repeat(14) {
            textViewPool.addLast(crearVistaTextoFlotante())
        }
        repeat(8) {
            tapRipplePool.addLast(crearVistaTapRipple())
        }
        repeat(4) {
            shockwavePool.addLast(crearVistaShockwave())
        }
    }

    private fun crearVistaMosquitoBase(): ImageView {
        val iconView = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(baseMosquitoViewPx, baseMosquitoViewPx)
            pivotX = baseMosquitoViewPx / 2f
            pivotY = baseMosquitoViewPx / 2f
            setImageResource(R.drawable.ic_mosquito)
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }
        layerMosquitos.addView(iconView)
        return iconView
    }

    private fun crearVistaMosquitoExplosivo(): ExplosiveMosquitoViews {
        val container = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(explosiveMosquitoViewPx, explosiveMosquitoViewPx)
            pivotX = explosiveMosquitoViewPx / 2f
            pivotY = explosiveMosquitoViewPx / 2f
            setBackgroundResource(R.drawable.bg_explosive_warning)
            val pad = dpToPx(6)
            setPadding(pad, pad, pad, pad)
            contentDescription = "Mosquito explosivo peligroso"
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }

        val icon = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setImageResource(R.drawable.ic_mosquito_explosive)
        }

        val badgeSize = dpToPx(22)
        val warningBadge = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.END)
            pivotX = badgeSize / 2f
            pivotY = badgeSize / 2f
            setImageResource(R.drawable.ic_warning_badge)
        }

        container.addView(icon)
        container.addView(warningBadge)
        layerMosquitos.addView(container)
        return ExplosiveMosquitoViews(container, icon, warningBadge)
    }

    private fun crearVistaMancha(): ImageView {
        val mancha = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(splatBaseSizePx, splatBaseSizePx)
            pivotX = splatBaseSizePx / 2f
            pivotY = splatBaseSizePx / 2f
            setImageResource(R.drawable.ic_splat_stain)
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }
        layerSplats.addView(mancha)
        return mancha
    }

    private fun crearVistaTextoFlotante(): TextView {
        val tv = TextView(this).apply {
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setShadowLayer(4f, 1f, 1f, Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }
        layerEffects.addView(tv)
        return tv
    }

    private fun crearVistaTapRipple(): ImageView {
        val ripple = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(tapRippleSizePx, tapRippleSizePx)
            pivotX = tapRippleSizePx / 2f
            pivotY = tapRippleSizePx / 2f
            setImageResource(R.drawable.ic_tap_ripple)
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }
        layerEffects.addView(ripple)
        return ripple
    }

    private fun crearVistaShockwave(): ImageView {
        val ring = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(shockwaveBaseSizePx, shockwaveBaseSizePx)
            pivotX = shockwaveBaseSizePx / 2f
            pivotY = shockwaveBaseSizePx / 2f
            setImageResource(R.drawable.ic_shockwave_ring)
            isClickable = false
            isFocusable = false
            visibility = View.INVISIBLE
        }
        layerEffects.addView(ring)
        return ring
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun configurarToqueContenedor() {
        contenedor.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN,
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (!juegoActivo || partidaTerminada) return@setOnTouchListener false
                    val idx = event.actionIndex
                    val tx = event.getX(idx)
                    val ty = event.getY(idx)
                    procesarToqueEnArena(tx, ty)
                    true
                }
                else -> false
            }
        }
    }

    private fun procesarToqueEnArena(tx: Float, ty: Float) {
        var mejorCandidato: MosquitoEntity? = null
        var mejorDistSq = Float.MAX_VALUE

        for (i in mosquitoList.lastIndex downTo 0) {
            val entity = mosquitoList[i]
            if (entity.isSquished) continue
            val cx = entity.renderX + entity.viewSizePx / 2f
            val cy = entity.renderY + entity.viewSizePx / 2f
            val dx = tx - cx
            val dy = ty - cy
            val distSq = dx * dx + dy * dy
            val hitRadio = entity.sizePx * 0.62f
            if (distSq <= hitRadio * hitRadio && distSq < mejorDistSq) {
                mejorDistSq = distSq
                mejorCandidato = entity
            }
        }

        mostrarTapRipple(tx, ty, hit = mejorCandidato != null)
        mejorCandidato?.let { manejarToqueMosquito(it) }
    }

    private fun mostrarTapRipple(tx: Float, ty: Float, hit: Boolean) {
        if (!PrefsHelper.isEfectosActivos(this)) return
        val ripple = tapRipplePool.removeFirstOrNull() ?: crearVistaTapRipple()
        val gen = ((ripple.tag as? Int) ?: 0) + 1
        ripple.tag = gen
        ripple.animate().setListener(null)
        ripple.animate().cancel()

        if (hit) {
            ripple.setColorFilter(COLOR_GOLD, PorterDuff.Mode.SRC_IN)
            ripple.alpha = 0.95f
        } else {
            ripple.clearColorFilter()
            ripple.alpha = 0.6f
        }

        ripple.translationX = tx - tapRippleSizePx / 2f
        ripple.translationY = ty - tapRippleSizePx / 2f
        ripple.scaleX = 0.35f
        ripple.scaleY = 0.35f
        ripple.visibility = View.VISIBLE

        ripple.animate()
            .scaleX(1.65f)
            .scaleY(1.65f)
            .alpha(0f)
            .setDuration(290L)
            .setInterpolator(decelerateInterp)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || ripple.tag != gen) return
                    ripple.animate().setListener(null)
                    ripple.visibility = View.INVISIBLE
                    ripple.clearColorFilter()
                    if (!isFinishing && !isDestroyed) {
                        tapRipplePool.addLast(ripple)
                    }
                }
            })
    }

    private fun mostrarShockwaveExplosion(centerX: Float, centerY: Float) {
        if (!PrefsHelper.isEfectosActivos(this)) return
        val ring = shockwavePool.removeFirstOrNull() ?: crearVistaShockwave()
        val gen = ((ring.tag as? Int) ?: 0) + 1
        ring.tag = gen
        ring.animate().setListener(null)
        ring.animate().cancel()

        ring.translationX = centerX - shockwaveBaseSizePx / 2f
        ring.translationY = centerY - shockwaveBaseSizePx / 2f
        ring.scaleX = 0.35f
        ring.scaleY = 0.35f
        ring.alpha = 0.95f
        ring.visibility = View.VISIBLE

        ring.animate()
            .scaleX(2.4f)
            .scaleY(2.4f)
            .alpha(0f)
            .setDuration(390L)
            .setInterpolator(decelerateInterp)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || ring.tag != gen) return
                    ring.animate().setListener(null)
                    ring.visibility = View.INVISIBLE
                    if (!isFinishing && !isDestroyed) {
                        shockwavePool.addLast(ring)
                    }
                }
            })
    }

    private fun actualizarDimensionesCacheadas() {
        val w = contenedor.width
        val h = contenedor.height
        cachedAnchoRef = if (w > 0) w else resources.displayMetrics.widthPixels
        cachedAltoRef = if (h > 0) h else (resources.displayMetrics.heightPixels * 0.75f).toInt()

        val mw = ivMeowl.width
        val mh = ivMeowl.height
        cachedMeowlCenterX = if (mw > 0) ivMeowl.x + mw / 2f else cachedAnchoRef / 2f
        cachedMeowlCenterY = if (mh > 0) ivMeowl.y + mh / 2f else cachedAltoRef / 2f
        cachedMeowlRadio = (if (mw > 0) mw else dpToPx(96)) * 0.42f
    }

    private fun iniciarBuclesDeJuego() {
        detenerBucles()
        actualizarAleteoMosquitos(activo = PrefsHelper.isEfectosActivos(this))
        juegoActivo = true

        if (modoJuego == ModoJuego.INFINITO) {
            tvTiempo.text = "Tiempo: ${segundosInfinito}s"
            handler.postDelayed(infinitoTickRunnable, 1000L)
        } else {
            iniciarTemporizador(milisegundosRestantes)
        }

        actualizarHeartLowPulse()
        iniciarMeowlIdle()
        if (venenoActivo) {
            iniciarAnimacionTextoVeneno()
        }

        if (!bannerInicioMostrado) {
            bannerInicioMostrado = true
            val textoInicio = when (modoJuego) {
                ModoJuego.ATAQUE -> "ATAQUE · Meta: ${nivelConfig.metaBajas} bajas"
                ModoJuego.DEFENSA -> "DEFENSA · ¡Protege a Meowl!"
                ModoJuego.INFINITO -> "MODO INFINITO · ¡Sobrevive!"
            }
            mostrarBannerOleada(textoInicio)
        }

        handler.postDelayed(spawnRunnable, 700L)
        lastFrameTimeNanos = 0L
        choreographer.postFrameCallback(frameCallback)
    }

    /** Congela o reanuda el aleteo de los moscos vivos (pausa, efectos desactivados). */
    private fun actualizarAleteoMosquitos(activo: Boolean) {
        for (entity in mosquitoList) {
            val alas = entity.iconView.drawable as? Animatable ?: continue
            if (activo && !entity.isSquished) alas.start() else alas.stop()
        }
    }

    private fun detenerBucles() {
        actualizarAleteoMosquitos(activo = false)
        timer?.cancel()
        timer = null
        handler.removeCallbacks(spawnRunnable)
        handler.removeCallbacks(infinitoTickRunnable)
        handler.removeCallbacks(venenoDismissRunnable)
        handler.removeCallbacks(bannerOleadaHideRunnable)
        choreographer.removeFrameCallback(frameCallback)
        lastFrameTimeNanos = 0L
        resetearScreenShake()
        detenerHeartLowPulse()
        detenerMeowlIdle()
        detenerAnimacionTextoVeneno()
        resetearAlertaMeowl()
        cancelarOverlaysTransitorios()
        if (::btnRaid.isInitialized) AnimUtils.cancelarShake(btnRaid)
        if (::btnMatamoscas.isInitialized) AnimUtils.cancelarShake(btnMatamoscas)
        if (::ivVidas.isInitialized) ivVidas.forEach { AnimUtils.cancelarShake(it) }
        if (!partidaTerminada && ::tvBannerOleada.isInitialized) {
            tvBannerOleada.animate().setListener(null)
            tvBannerOleada.animate().cancel()
            tvBannerOleada.visibility = View.GONE
            tvBannerOleada.alpha = 0f
            tvBannerOleada.translationY = 0f
        }
    }

    private fun cancelarOverlaysTransitorios() {
        if (::overlayDanio.isInitialized) {
            overlayDanio.animate().setListener(null)
            overlayDanio.animate().cancel()
            overlayDanio.alpha = 0f
            overlayDanio.scaleX = 1f
            overlayDanio.scaleY = 1f
            overlayDanio.visibility = View.GONE
        }
        if (::overlayRaidCloud.isInitialized) {
            overlayRaidCloud.animate().setListener(null)
            overlayRaidCloud.animate().cancel()
            overlayRaidCloud.alpha = 0f
            overlayRaidCloud.scaleX = 1f
            overlayRaidCloud.scaleY = 1f
            overlayRaidCloud.visibility = View.GONE
        }
        if (::overlayMatamoscas.isInitialized) {
            overlayMatamoscas.animate().setListener(null)
            overlayMatamoscas.animate().cancel()
            overlayMatamoscas.alpha = 0f
            overlayMatamoscas.scaleX = 1f
            overlayMatamoscas.scaleY = 1f
            overlayMatamoscas.visibility = View.GONE
        }
        if (::ivMeowl.isInitialized) {
            ivMeowl.animate().setListener(null)
            ivMeowl.animate().cancel()
            ivMeowl.scaleX = 1f
            ivMeowl.scaleY = 1f
        }
        if (::overlayVeneno.isInitialized) {
            overlayVeneno.animate().setListener(null)
            overlayVeneno.animate().cancel()
            if (!venenoActivo) {
                overlayVeneno.alpha = 0f
                overlayVeneno.visibility = View.GONE
                overlayVeneno.isClickable = false
                overlayVeneno.isFocusable = false
            }
        }
    }

    private fun resetearScreenShake() {
        shakeRemainingSec = 0f
        if (::contenedor.isInitialized) {
            contenedor.translationX = 0f
            contenedor.translationY = 0f
        }
    }

    private fun inicializarVibrador() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
    }

    private fun vibrarImpacto(duracionMs: Long = 40) {
        if (!PrefsHelper.isVibracionActiva(this)) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(duracionMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(duracionMs)
            }
        } catch (_: Exception) {}
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun actualizarHUDVidas() {
        for (i in ivVidas.indices) {
            ivVidas[i].setImageResource(
                if (i < vidas) R.drawable.ic_heart_full else R.drawable.ic_heart_empty
            )
        }
        layoutVidas.contentDescription = "Vidas restantes: $vidas de $VIDAS_MAX"
        actualizarHeartLowPulse()
    }

    private fun actualizarHeartLowPulse() {
        if (vidas == 1 && juegoActivo && !partidaTerminada && PrefsHelper.isEfectosActivos(this)) {
            if (heartLowPulseAnimator?.isRunning == true) return
            val heart = ivVidas.firstOrNull() ?: return
            heart.animate().setListener(null)
            heart.animate().cancel()
            val sx = ObjectAnimator.ofFloat(heart, View.SCALE_X, 1.0f, 1.18f, 1.0f).apply {
                duration = 940L
                repeatCount = ValueAnimator.INFINITE
                interpolator = accelerateDecelerateInterp
            }
            val sy = ObjectAnimator.ofFloat(heart, View.SCALE_Y, 1.0f, 1.18f, 1.0f).apply {
                duration = 940L
                repeatCount = ValueAnimator.INFINITE
                interpolator = accelerateDecelerateInterp
            }
            heartLowPulseAnimator = AnimatorSet().apply {
                playTogether(sx, sy)
                start()
            }
        } else {
            detenerHeartLowPulse()
        }
    }

    private fun detenerHeartLowPulse() {
        heartLowPulseAnimator?.cancel()
        heartLowPulseAnimator = null
        if (::ivVidas.isInitialized && ivVidas.isNotEmpty()) {
            ivVidas[0].scaleX = 1f
            ivVidas[0].scaleY = 1f
        }
    }

    private fun animarPerdidaCorazon(heart: ImageView) {
        heart.animate().setListener(null)
        heart.animate().cancel()
        if (!PrefsHelper.isEfectosActivos(this)) {
            heart.scaleX = 1f
            heart.scaleY = 1f
            heart.translationX = 0f
            return
        }
        AnimUtils.animarShakeError(heart, amplitudeDp = 5f, durationMs = 340L)
        heart.scaleX = 1.28f
        heart.scaleY = 1.28f
        heart.animate()
            .scaleX(0.84f)
            .scaleY(0.84f)
            .setDuration(140L)
            .setInterpolator(decelerateInterp)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || isFinishing || isDestroyed) return
                    heart.animate().setListener(null)
                    heart.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(170L)
                        .setInterpolator(overshootInterp)
                        .start()
                }
            })
            .start()
    }

    private fun iniciarMeowlIdle() {
        if (modoJuego != ModoJuego.DEFENSA || !juegoActivo || partidaTerminada || !PrefsHelper.isEfectosActivos(this)) {
            detenerMeowlIdle()
            return
        }
        if (meowlIdleAnimator?.isPaused == true) {
            meowlIdleAnimator?.resume()
            return
        }
        if (meowlIdleAnimator?.isRunning == true) return
        meowlIdleAnimator = ObjectAnimator.ofFloat(ivMeowl, View.SCALE_Y, 1.0f, 1.05f).apply {
            duration = 1360L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = accelerateDecelerateInterp
            start()
        }
    }

    private fun detenerMeowlIdle() {
        meowlIdleAnimator?.cancel()
        meowlIdleAnimator = null
        if (::ivMeowl.isInitialized) {
            ivMeowl.scaleX = 1f
            ivMeowl.scaleY = 1f
        }
    }

    private fun resetearAlertaMeowl() {
        meowlAlertaActiva = false
        if (::ivMeowl.isInitialized) {
            ivMeowl.rotation = 0f
            if (SystemClock.uptimeMillis() >= meowlDamageFlashUntilMs) {
                ivMeowl.setImageResource(R.drawable.ic_meowl)
                PrefsHelper.aplicarTinteSkinMeowl(this, ivMeowl)
            }
        }
    }

    private fun actualizarHUDMeta() {
        tvMetaJuego.text = when (modoJuego) {
            ModoJuego.ATAQUE ->
                "Nv.${nivelConfig.id} · Bajas: $bajasActuales/${nivelConfig.metaBajas}"
            ModoJuego.DEFENSA -> {
                val prefijo = if (nivelConfig.esEspecial) "★ " else ""
                "${prefijo}Nv.${nivelConfig.id} · Def: $bajasActuales/${nivelConfig.metaBajas}"
            }
            ModoJuego.INFINITO ->
                "Infinito · Oleada $oleadaInfinito"
        }
    }

    private fun perderVida(parpadearMeowl: Boolean = false, esExplosion: Boolean = false) {
        if (!juegoActivo || partidaTerminada) return

        vidas = (vidas - 1).coerceAtLeast(0)
        actualizarHUDVidas()
        if (vidas in ivVidas.indices) {
            animarPerdidaCorazon(ivVidas[vidas])
        }
        vibrarImpacto(180)
        if (!esExplosion) {
            soundManager.playDamage()
        }
        mostrarParpadeoRojo(parpadearMeowl)

        if (vidas <= 0) {
            finalizarPartida(victoria = false)
        }
    }

    private fun mostrarParpadeoRojo(parpadearMeowl: Boolean) {
        val efectosActivos = PrefsHelper.isEfectosActivos(this)
        overlayDanio.animate().setListener(null)
        overlayDanio.animate().cancel()
        if (efectosActivos) {
            overlayDanio.visibility = View.VISIBLE
            overlayDanio.alpha = 0.65f
            overlayDanio.animate()
                .alpha(0f)
                .setDuration(420L)
                .withEndAction {
                    overlayDanio.visibility = View.GONE
                }
                .start()
        } else {
            overlayDanio.visibility = View.GONE
            overlayDanio.alpha = 0f
        }

        if (parpadearMeowl && ivMeowl.visibility == View.VISIBLE) {
            if (!efectosActivos) {
                ivMeowl.scaleX = 1f
                ivMeowl.scaleY = 1f
                PrefsHelper.aplicarTinteSkinMeowl(this, ivMeowl)
                return
            }
            meowlAlertaActiva = false
            meowlDamageFlashUntilMs = SystemClock.uptimeMillis() + 340L
            meowlIdleAnimator?.pause()
            ivMeowl.clearColorFilter()
            ivMeowl.setImageResource(R.drawable.ic_meowl_hurt)
            ivMeowl.animate().setListener(null)
            ivMeowl.animate().cancel()
            ivMeowl.animate()
                .scaleX(0.86f)
                .scaleY(0.86f)
                .setDuration(120L)
                .withEndAction {
                    if (isFinishing || isDestroyed) return@withEndAction
                    PrefsHelper.aplicarTinteSkinMeowl(this, ivMeowl)
                    ivMeowl.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(160L)
                        .withEndAction {
                            if (juegoActivo && !partidaTerminada && !isFinishing && !isDestroyed) {
                                iniciarMeowlIdle()
                            }
                        }
                        .start()
                }
                .start()
        }
    }

    private fun mostrarBannerOleada(texto: String) {
        handler.removeCallbacks(bannerOleadaHideRunnable)
        tvBannerOleada.animate().setListener(null)
        tvBannerOleada.animate().cancel()

        tvBannerOleada.text = texto
        tvBannerOleada.visibility = View.VISIBLE
        if (PrefsHelper.isEfectosActivos(this)) {
            tvBannerOleada.alpha = 0f
            tvBannerOleada.translationY = -dpToPx(16).toFloat()
            tvBannerOleada.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(340L)
                .setInterpolator(decelerateInterp)
                .setListener(null)
        } else {
            tvBannerOleada.alpha = 1f
            tvBannerOleada.translationY = 0f
        }

        handler.postDelayed(bannerOleadaHideRunnable, 1600L)
    }

    private fun ejecutarScreenShake() {
        if (!PrefsHelper.isEfectosActivos(this)) return
        shakeDurationSec = 0.31f
        shakeRemainingSec = 0.24f
        shakeMagnitudePx = dpToPx(10).toFloat()
        shakePhase = 0f
    }

    private fun actualizarScreenShake(dtSec: Float) {
        if (shakeRemainingSec <= 0f) return
        shakeRemainingSec = (shakeRemainingSec - dtSec).coerceAtLeast(0f)
        if (shakeRemainingSec <= 0f) {
            contenedor.translationX = 0f
            contenedor.translationY = 0f
            return
        }
        shakePhase += dtSec
        val decay = shakeRemainingSec / shakeDurationSec
        val amp = shakeMagnitudePx * decay * decay
        contenedor.translationX = sin(shakePhase * 55f) * amp
        contenedor.translationY = cos(shakePhase * 43f) * amp * 0.6f
    }

    // --- GESTIÓN DE GAS VENENOSO (DESLIZAR PARA LIMPIAR MÁS RÁPIDO) ---
    @SuppressLint("ClickableViewAccessibility")
    private fun configurarOverlayVeneno() {
        val distanciaParaLimpiar = dpToPx(180).toFloat()

        overlayVeneno.setOnTouchListener { _, event ->
            if (!venenoActivo) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    overlayVeneno.animate().setListener(null)
                    overlayVeneno.animate().cancel()
                    ultimoTouchX = event.x
                    ultimoTouchY = event.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    overlayVeneno.animate().setListener(null)
                    overlayVeneno.animate().cancel()
                    val dx = event.x - ultimoTouchX
                    val dy = event.y - ultimoTouchY
                    ultimoTouchX = event.x
                    ultimoTouchY = event.y

                    venenoSwipeAcumulado += hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    val progreso = (venenoSwipeAcumulado / distanciaParaLimpiar).coerceIn(0f, 1f)
                    overlayVeneno.alpha = (0.88f * (1f - progreso)).coerceAtLeast(0.15f)

                    if (progreso >= 1f) {
                        handler.removeCallbacks(venenoDismissRunnable)
                        ocultarGasVenenoso()
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun activarGasVenenoso() {
        if (partidaTerminada) return
        handler.removeCallbacks(venenoDismissRunnable)
        overlayVeneno.animate().setListener(null)
        overlayVeneno.animate().cancel()

        val estabaVisible = overlayVeneno.visibility == View.VISIBLE
        venenoActivo = true
        venenoSwipeAcumulado = 0f
        overlayVeneno.isClickable = true
        overlayVeneno.isFocusable = true
        overlayVeneno.visibility = View.VISIBLE
        if (PrefsHelper.isEfectosActivos(this)) {
            if (!estabaVisible) {
                overlayVeneno.alpha = 0f
            }
            overlayVeneno.animate()
                .alpha(0.88f)
                .setDuration(230L)
                .setInterpolator(decelerateInterp)
                .start()
        } else {
            overlayVeneno.alpha = 0.88f
        }
        iniciarAnimacionTextoVeneno()
        vibrarImpacto(110)
        soundManager.playPoison()

        handler.postDelayed(venenoDismissRunnable, DURACION_VENENO_MS)
    }

    private fun iniciarAnimacionTextoVeneno() {
        detenerAnimacionTextoVeneno()
        if (!venenoActivo || !juegoActivo || partidaTerminada || !PrefsHelper.isEfectosActivos(this)) return
        val ampPx = dpToPx(14).toFloat()
        tvAvisoVeneno.translationX = -ampPx
        venenoTextAnimator = ObjectAnimator.ofFloat(tvAvisoVeneno, View.TRANSLATION_X, -ampPx, ampPx).apply {
            duration = 840L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = accelerateDecelerateInterp
            start()
        }
    }

    private fun detenerAnimacionTextoVeneno() {
        venenoTextAnimator?.cancel()
        venenoTextAnimator = null
        if (::tvAvisoVeneno.isInitialized) {
            tvAvisoVeneno.translationX = 0f
        }
    }

    private fun ocultarGasVenenoso() {
        if (!venenoActivo) return
        venenoActivo = false
        overlayVeneno.isClickable = false
        overlayVeneno.isFocusable = false
        detenerAnimacionTextoVeneno()
        overlayVeneno.animate().setListener(null)
        overlayVeneno.animate().cancel()
        if (PrefsHelper.isEfectosActivos(this)) {
            overlayVeneno.animate()
                .alpha(0f)
                .setDuration(290L)
                .withEndAction {
                    overlayVeneno.visibility = View.GONE
                }
                .start()
        } else {
            overlayVeneno.alpha = 0f
            overlayVeneno.visibility = View.GONE
        }
    }

    // --- INVENTARIO Y HERRAMIENTAS (FIREBASE + RESPALDO LOCAL OFFLINE) ---
    private fun mostrarAvisoOfflineUnaVez() {
        if (avisoOfflineMostrado || isFinishing || isDestroyed) return
        avisoOfflineMostrado = true
        Toast.makeText(this, "Modo sin conexión: progreso guardado localmente", Toast.LENGTH_SHORT).show()
    }

    private fun cargarInventarioFirebase() {
        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null } ?: return
        try {
            db.collection("jugadores").document(userId).get()
                .addOnSuccessListener { doc ->
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    if (doc.exists()) {
                        val inventario = doc.get("inventario_herramientas") as? Map<*, *>
                        cantRaid = (inventario?.get("raid") as? Number)?.toInt() ?: cantRaid
                        cantMatamoscas = (inventario?.get("matamoscas") as? Number)?.toInt() ?: cantMatamoscas
                        PrefsHelper.setStockHerramientaLocal(this, "raid", cantRaid)
                        PrefsHelper.setStockHerramientaLocal(this, "matamoscas", cantMatamoscas)
                        actualizarBotonHerramientas()
                    }
                }
                .addOnFailureListener {
                    mostrarAvisoOfflineUnaVez()
                }
        } catch (_: Throwable) {
            mostrarAvisoOfflineUnaVez()
        }
    }

    private fun actualizarBotonHerramientas() {
        btnRaid.text = "RAID ($cantRaid)"
        btnMatamoscas.text = "MATAMOSCAS ($cantMatamoscas)"
    }

    private fun configurarHerramientas() {
        AnimUtils.aplicarFeedbackTactil(btnRaid)
        AnimUtils.aplicarFeedbackTactil(btnMatamoscas)

        btnRaid.setOnClickListener {
            if (!juegoActivo || partidaTerminada) return@setOnClickListener
            if (cantRaid > 0) {
                usarRaidPoder()
            } else {
                AnimUtils.animarShakeError(btnRaid)
                Toast.makeText(this, "¡Sin cargas de RAID! Cómpralas en la tienda.", Toast.LENGTH_SHORT).show()
            }
        }

        btnMatamoscas.setOnClickListener {
            if (!juegoActivo || partidaTerminada) return@setOnClickListener
            if (cantMatamoscas > 0) {
                usarMatamoscasPoder()
            } else {
                AnimUtils.animarShakeError(btnMatamoscas)
                Toast.makeText(this, "¡Sin cargas de Matamoscas! Cómpralas en la tienda.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun usarRaidPoder() {
        cantRaid--
        actualizarBotonHerramientas()
        descontarHerramientaFirebase("raid")
        vibrarImpacto(200)

        // Animación de nube de insecticida RAID
        overlayRaidCloud.animate().setListener(null)
        overlayRaidCloud.animate().cancel()
        if (PrefsHelper.isEfectosActivos(this)) {
            overlayRaidCloud.visibility = View.VISIBLE
            overlayRaidCloud.alpha = 0f
            overlayRaidCloud.scaleX = 0.5f
            overlayRaidCloud.scaleY = 0.5f

            overlayRaidCloud.animate()
                .alpha(0.85f)
                .scaleX(1.2f)
                .scaleY(1.2f)
                .setDuration(520)
                .withEndAction {
                    if (isFinishing || isDestroyed || !juegoActivo) return@withEndAction
                    overlayRaidCloud.animate()
                        .alpha(0f)
                        .setDuration(520)
                        .withEndAction {
                            if (isFinishing || isDestroyed || !juegoActivo) return@withEndAction
                            overlayRaidCloud.visibility = View.GONE
                            overlayRaidCloud.scaleX = 1f
                            overlayRaidCloud.scaleY = 1f
                            overlayRaidCloud.alpha = 0f
                        }
                        .start()
                }
                .start()
        } else {
            overlayRaidCloud.visibility = View.GONE
            overlayRaidCloud.alpha = 0f
            overlayRaidCloud.scaleX = 1f
            overlayRaidCloud.scaleY = 1f
        }

        // Elimina de forma segura a todos los mosquitos activos
        var eliminados = 0
        for (i in mosquitoList.lastIndex downTo 0) {
            val entity = mosquitoList[i]
            if (!entity.isSquished) {
                val bonus = if (entity.tipo == TipoMosquito.BLINDADO) 30 else 10
                aplastarMosquito(
                    entity,
                    puntosBonus = bonus,
                    contarBaja = true,
                    reproducirFeedback = false,
                    animarHud = false
                )
                eliminados++
            }
        }
        if (eliminados > 0) {
            AnimUtils.animarPulsoPop(tvPuntaje, 1.14f, 170L)
            AnimUtils.animarPulsoPop(tvMetaJuego, 1.12f, 170L)
        }
    }

    private fun usarMatamoscasPoder() {
        cantMatamoscas--
        actualizarBotonHerramientas()
        descontarHerramientaFirebase("matamoscas")
        vibrarImpacto(150)
        ejecutarScreenShake()

        if (PrefsHelper.isEfectosActivos(this)) {
            overlayMatamoscas.animate().setListener(null)
            overlayMatamoscas.animate().cancel()
            overlayMatamoscas.visibility = View.VISIBLE
            overlayMatamoscas.scaleX = 0.45f
            overlayMatamoscas.scaleY = 0.45f
            overlayMatamoscas.alpha = 0f
            overlayMatamoscas.animate()
                .scaleX(1.15f)
                .scaleY(1.15f)
                .alpha(0.9f)
                .setDuration(180L)
                .setInterpolator(swatterOvershootInterp)
                .setListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false
                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }
                    override fun onAnimationEnd(animation: Animator) {
                        if (cancelled || isFinishing || isDestroyed) return
                        overlayMatamoscas.animate().setListener(null)
                        overlayMatamoscas.animate()
                            .alpha(0f)
                            .scaleX(1.3f)
                            .scaleY(1.3f)
                            .setDuration(360L)
                            .setInterpolator(decelerateInterp)
                            .setListener(object : AnimatorListenerAdapter() {
                                private var innerCancelled = false
                                override fun onAnimationCancel(animation: Animator) {
                                    innerCancelled = true
                                }
                                override fun onAnimationEnd(animation: Animator) {
                                    if (innerCancelled) return
                                    overlayMatamoscas.animate().setListener(null)
                                    overlayMatamoscas.visibility = View.GONE
                                    overlayMatamoscas.scaleX = 1f
                                    overlayMatamoscas.scaleY = 1f
                                    overlayMatamoscas.alpha = 0f
                                }
                            })
                            .start()
                    }
                })
                .start()
        } else {
            overlayMatamoscas.animate().setListener(null)
            overlayMatamoscas.animate().cancel()
            overlayMatamoscas.alpha = 0f
            overlayMatamoscas.scaleX = 1f
            overlayMatamoscas.scaleY = 1f
            overlayMatamoscas.visibility = View.GONE
        }

        // Elimina mosquitos en pantalla con doble puntuación
        var eliminados = 0
        for (i in mosquitoList.lastIndex downTo 0) {
            val entity = mosquitoList[i]
            if (!entity.isSquished) {
                val bonus = if (entity.tipo == TipoMosquito.BLINDADO) 40 else 20
                aplastarMosquito(
                    entity,
                    puntosBonus = bonus,
                    contarBaja = true,
                    reproducirFeedback = false,
                    animarHud = false
                )
                eliminados++
            }
        }
        if (eliminados > 0) {
            AnimUtils.animarPulsoPop(tvPuntaje, 1.14f, 170L)
            AnimUtils.animarPulsoPop(tvMetaJuego, 1.12f, 170L)
        }
    }

    private fun descontarHerramientaFirebase(nombre: String) {
        val nuevoStock = if (nombre == "raid") cantRaid else cantMatamoscas
        PrefsHelper.setStockHerramientaLocal(this, nombre, nuevoStock)

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null } ?: return
        try {
            db.collection("jugadores").document(userId)
                .update("inventario_herramientas.$nombre", FieldValue.increment(-1))
                .addOnFailureListener {
                    mostrarAvisoOfflineUnaVez()
                }
        } catch (_: Throwable) {
            mostrarAvisoOfflineUnaVez()
        }
    }

    // --- TEMPORIZADOR (ATAQUE / DEFENSA) ---
    private fun iniciarTemporizador(tiempo: Long) {
        timer?.cancel()
        timer = object : CountDownTimer(tiempo, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                milisegundosRestantes = millisUntilFinished
                tvTiempo.text = "Tiempo: ${millisUntilFinished / 1000}s"
                if (millisUntilFinished <= 10_000L) {
                    tvTiempo.setTextColor(ContextCompat.getColor(this@GameActivity, R.color.moskiller_heart_red))
                    AnimUtils.animarPulsoPop(tvTiempo, 1.15f, 200L)
                } else {
                    tvTiempo.setTextColor(ContextCompat.getColor(this@GameActivity, R.color.mil_text))
                    tvTiempo.scaleX = 1f
                    tvTiempo.scaleY = 1f
                }
            }

            override fun onFinish() {
                milisegundosRestantes = 0L
                tvTiempo.text = "Tiempo: 0s"
                tvTiempo.scaleX = 1f
                tvTiempo.scaleY = 1f
                if (!partidaTerminada) {
                    finalizarPartida(victoria = vidas > 0)
                }
            }
        }.start()
    }

    // --- DIFICULTAD DINÁMICA Y GENERACIÓN DE MOSQUITOS ---
    private fun obtenerMaxMosquitos(): Int {
        return when (modoJuego) {
            ModoJuego.INFINITO -> (10 + oleadaInfinito).coerceAtMost(16)
            ModoJuego.DEFENSA -> if (nivelConfig.esEspecial) 14 else 11
            ModoJuego.ATAQUE -> 12
        }
    }

    private fun calcularDelaySpawn(): Long {
        return when (modoJuego) {
            ModoJuego.INFINITO -> (1350L - (oleadaInfinito - 1) * 140L).coerceAtLeast(450L)
            else -> when {
                milisegundosRestantes < 10000L -> 600L
                milisegundosRestantes < 20000L -> 900L
                else -> if (nivelConfig.esEspecial) 1050L else 1350L
            }
        }
    }

    private fun elegirTipoMosquito(): TipoMosquito {
        val permitidos = nivelConfig.tiposPermitidos
        if (permitidos.size <= 1) return permitidos.firstOrNull() ?: TipoMosquito.BASE

        // Mayor probabilidad de BASE para equilibrio jugable y progresión en INFINITO
        val especiales = permitidos.filter { it != TipoMosquito.BASE }
        val probEspecial = when (modoJuego) {
            ModoJuego.INFINITO -> (0.25f + (oleadaInfinito - 1) * 0.08f).coerceAtMost(0.65f)
            else -> if (nivelConfig.esEspecial) 0.50f else 0.35f
        }

        return if (especiales.isNotEmpty() && random.nextFloat() < probEspecial) {
            especiales[random.nextInt(especiales.size)]
        } else {
            TipoMosquito.BASE
        }
    }

    private fun crearMosquito() {
        if (!juegoActivo || partidaTerminada) return

        val tipo = elegirTipoMosquito()
        val anchoRef = if (cachedAnchoRef > 0) cachedAnchoRef else resources.displayMetrics.widthPixels
        val altoRef = if (cachedAltoRef > 0) cachedAltoRef else (resources.displayMetrics.heightPixels * 0.75f).toInt()

        // Tamaños en dp >= 48dp (cumplimiento estricto Ley de Fitts en todas las densidades)
        val tamanoDp = when (tipo) {
            TipoMosquito.BLINDADO -> random.nextInt(12) + 76 // Más grande: 76dp - 87dp
            TipoMosquito.EXPLOSIVO -> random.nextInt(12) + 60 // 60dp - 71dp
            TipoMosquito.VENENOSO -> random.nextInt(12) + 58 // 58dp - 69dp
            TipoMosquito.BASE -> random.nextInt(14) + 56 // 56dp - 69dp
        }
        val tamanoPx = dpToPx(tamanoDp)
        val isExplosivePool = tipo == TipoMosquito.EXPLOSIVO
        val viewSizePx = if (isExplosivePool) explosiveMosquitoViewPx else baseMosquitoViewPx
        val baseScale = tamanoPx.toFloat() / viewSizePx.toFloat()

        val vista = obtenerVistaMosquitoDesdePool(tipo)
        val rootView = vista.root
        val iconView = vista.icon
        val warningBadgeView = vista.warningBadge

        var startX = 0f
        var startY = 0f
        val borde = random.nextInt(4)
        when (borde) {
            0 -> { startY = -viewSizePx.toFloat(); startX = random.nextInt((anchoRef - viewSizePx).coerceAtLeast(1)).toFloat() }
            1 -> { startY = altoRef.toFloat(); startX = random.nextInt((anchoRef - viewSizePx).coerceAtLeast(1)).toFloat() }
            2 -> { startX = -viewSizePx.toFloat(); startY = random.nextInt((altoRef - viewSizePx).coerceAtLeast(1)).toFloat() }
            3 -> { startX = anchoRef.toFloat(); startY = random.nextInt((altoRef - viewSizePx).coerceAtLeast(1)).toFloat() }
        }

        // Objetivo inicial según modo y tipo
        val (targetX, targetY) = calcularObjetivoInicial(tipo, borde, anchoRef, altoRef, viewSizePx)

        // Velocidad adaptativa según modo, oleada y tipo
        val baseSpeed = when (modoJuego) {
            ModoJuego.INFINITO -> 7.5f + (oleadaInfinito - 1) * 1.6f
            ModoJuego.DEFENSA -> if (milisegundosRestantes < 10000L || nivelConfig.esEspecial) 8.5f else 6.0f
            ModoJuego.ATAQUE -> if (milisegundosRestantes < 10000L) 12.5f else 8.5f
        }
        val factorTipo = when (tipo) {
            TipoMosquito.BLINDADO -> 0.78f
            TipoMosquito.EXPLOSIVO -> 0.90f
            TipoMosquito.VENENOSO -> 1.05f
            TipoMosquito.BASE -> 1.0f
        }
        val densityFactor = (resources.displayMetrics.density / 2f).coerceAtLeast(0.75f)
        val speed = (baseSpeed + random.nextFloat() * 4.5f) * factorTipo * densityFactor
        val speedPxPerSec = speed * 50f

        val dx = targetX - startX
        val dy = targetY - startY
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val initVx = if (dist > 0.001f) (dx / dist) * speedPxPerSec else speedPxPerSec
        val initVy = if (dist > 0.001f) (dy / dist) * speedPxPerSec else 0f
        val initAngleDeg = Math.toDegrees(atan2(initVy.toDouble(), initVx.toDouble())).toFloat() + 90f

        val efectos = PrefsHelper.isEfectosActivos(this)
        val initScale = if (efectos) baseScale * 0.35f else baseScale

        rootView.translationX = startX
        rootView.translationY = startY
        rootView.scaleX = initScale
        rootView.scaleY = initScale
        rootView.alpha = 1f
        rootView.rotation = 0f
        rootView.visibility = View.VISIBLE
        iconView.rotation = initAngleDeg

        val hpInicial = if (tipo == TipoMosquito.BLINDADO) 3 else 1

        val entity = MosquitoEntity(
            view = rootView,
            iconView = iconView,
            tipo = tipo,
            hp = hpInicial,
            maxHp = hpInicial,
            posX = startX,
            posY = startY,
            targetX = targetX,
            targetY = targetY,
            speed = speedPxPerSec,
            buzzPhase = random.nextFloat() * 6.28f,
            buzzFreq = 0.25f + random.nextFloat() * 0.2f,
            buzzAmp = if (modoJuego == ModoJuego.DEFENSA) 8f + random.nextFloat() * 10f else 14f + random.nextFloat() * 16f,
            sizePx = tamanoPx,
            viewSizePx = viewSizePx,
            baseScale = baseScale,
            vx = initVx,
            vy = initVy,
            currentAngleDeg = initAngleDeg,
            renderX = startX,
            renderY = startY,
            nextRetargetSec = 1.2f + random.nextFloat() * 1.8f,
            wingPhase = random.nextFloat() * 6.28f,
            spawnProgress = if (efectos) 0f else 1f,
            hitAnimUntilMs = 0L,
            isExplosivePool = isExplosivePool,
            warningBadgeView = warningBadgeView
        )

        mosquitoList.add(entity)
    }

    /**
     * Cambia el sprite de un mosco. Si es un avd_* (alas animadas) arranca el aleteo,
     * salvo que el jugador haya desactivado los efectos visuales.
     */
    private fun ponerSpriteMosquito(iconView: ImageView, resId: Int) {
        (iconView.drawable as? Animatable)?.stop()
        iconView.setImageResource(resId)
        if (PrefsHelper.isEfectosActivos(this)) {
            (iconView.drawable as? Animatable)?.start()
        }
    }

    private fun obtenerVistaMosquitoDesdePool(tipo: TipoMosquito): MosquitoViews {
        if (tipo == TipoMosquito.EXPLOSIVO) {
            val views = explosiveMosquitoPool.removeFirstOrNull() ?: crearVistaMosquitoExplosivo()
            val container = views.container
            val icon = views.icon
            val warningBadge = views.warningBadge
            container.animate().setListener(null)
            container.animate().cancel()
            icon.clearColorFilter()
            ponerSpriteMosquito(icon, R.drawable.avd_mosquito_explosive)
            warningBadge.alpha = 1f
            warningBadge.scaleX = 1f
            warningBadge.scaleY = 1f
            container.contentDescription = "Mosquito explosivo peligroso"
            return MosquitoViews(container, icon, warningBadge)
        }

        val iconView = baseMosquitoPool.removeFirstOrNull() ?: crearVistaMosquitoBase()
        iconView.animate().setListener(null)
        iconView.animate().cancel()
        iconView.clearColorFilter()
        when (tipo) {
            TipoMosquito.BLINDADO -> {
                ponerSpriteMosquito(iconView, R.drawable.avd_mosquito_armored)
                iconView.contentDescription = "Mosquito blindado"
            }
            TipoMosquito.VENENOSO -> {
                ponerSpriteMosquito(iconView, R.drawable.avd_mosquito_venom)
                iconView.contentDescription = "Mosquito venenoso"
            }
            TipoMosquito.BASE -> {
                ponerSpriteMosquito(iconView, R.drawable.avd_mosquito)
                iconView.contentDescription = "Mosquito"
            }
            else -> {
                ponerSpriteMosquito(iconView, R.drawable.avd_mosquito)
            }
        }
        return MosquitoViews(iconView, iconView, null)
    }

    private fun devolverMosquitoAlPool(entity: MosquitoEntity) {
        entity.animGeneration++
        entity.view.animate().setListener(null)
        entity.view.animate().cancel()
        entity.view.visibility = View.INVISIBLE
        entity.view.alpha = 1f
        entity.view.scaleX = 1f
        entity.view.scaleY = 1f
        entity.view.rotation = 0f
        entity.view.translationX = 0f
        entity.view.translationY = 0f
        entity.iconView.clearColorFilter()
        ponerSpriteMosquito(entity.iconView, R.drawable.ic_mosquito)
        entity.iconView.rotation = 0f
        entity.warningBadgeView?.apply {
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }

        if (!mosquitoList.remove(entity)) return

        if (!isFinishing && !isDestroyed) {
            if (entity.isExplosivePool && entity.warningBadgeView != null) {
                explosiveMosquitoPool.addLast(
                    ExplosiveMosquitoViews(entity.view as FrameLayout, entity.iconView, entity.warningBadgeView)
                )
            } else {
                baseMosquitoPool.addLast(entity.iconView)
            }
        }
    }

    private fun calcularObjetivoInicial(
        tipo: TipoMosquito,
        bordeOrigen: Int,
        anchoRef: Int,
        altoRef: Int,
        viewSizePx: Int
    ): Pair<Float, Float> {
        if (modoJuego == ModoJuego.DEFENSA && tipo != TipoMosquito.EXPLOSIVO) {
            val meowlCenterX = if (cachedMeowlCenterX > 0f) cachedMeowlCenterX else anchoRef / 2f
            val meowlCenterY = if (cachedMeowlCenterY > 0f) cachedMeowlCenterY else altoRef / 2f
            val centroX = meowlCenterX - (viewSizePx / 2f)
            val centroY = meowlCenterY - (viewSizePx / 2f)
            return Pair(centroX, centroY)
        }

        // En DEFENSA, el EXPLOSIVO cruza por un lateral para que el jugador pueda dejarlo pasar
        if (modoJuego == ModoJuego.DEFENSA && tipo == TipoMosquito.EXPLOSIVO) {
            val margen = dpToPx(24)
            return when (bordeOrigen) {
                0 -> Pair(if (random.nextBoolean()) margen.toFloat() else (anchoRef - viewSizePx - margen).toFloat(), altoRef.toFloat() + viewSizePx)
                1 -> Pair(if (random.nextBoolean()) margen.toFloat() else (anchoRef - viewSizePx - margen).toFloat(), -viewSizePx.toFloat())
                2 -> Pair(anchoRef.toFloat() + viewSizePx, if (random.nextBoolean()) margen.toFloat() else (altoRef - viewSizePx - margen).toFloat())
                else -> Pair(-viewSizePx.toFloat(), if (random.nextBoolean()) margen.toFloat() else (altoRef - viewSizePx - margen).toFloat())
            }
        }

        val tx = random.nextInt((anchoRef - viewSizePx).coerceAtLeast(10)).toFloat()
        val ty = random.nextInt((altoRef - viewSizePx).coerceAtLeast(10)).toFloat()
        return Pair(tx, ty)
    }

    // --- LÓGICA DE INTERACCIÓN POR TIPO DE MOSQUITO ---
    private fun manejarToqueMosquito(entity: MosquitoEntity) {
        when (entity.tipo) {
            TipoMosquito.BASE -> {
                aplastarMosquito(entity, puntosBonus = 10, contarBaja = true)
                reponerMosquitoSiCorresponde()
            }

            TipoMosquito.BLINDADO -> {
                entity.hp--
                if (entity.hp > 0) {
                    vibrarImpacto(25)
                    soundManager.playArmorHit()
                    // Squash & stretch relativo a baseScale con overshootInterp
                    if (PrefsHelper.isEfectosActivos(this)) {
                        val gen = ++entity.animGeneration
                        entity.hitAnimUntilMs = entity.aliveTimeMs + 300L
                        entity.view.animate().setListener(null)
                        entity.view.animate().cancel()
                        entity.view.animate()
                            .scaleX(entity.baseScale * 1.24f)
                            .scaleY(entity.baseScale * 0.82f)
                            .setDuration(100L)
                            .setInterpolator(decelerateInterp)
                            .setListener(object : AnimatorListenerAdapter() {
                                private var cancelled = false
                                override fun onAnimationCancel(animation: Animator) {
                                    cancelled = true
                                }
                                override fun onAnimationEnd(animation: Animator) {
                                    if (cancelled || entity.animGeneration != gen || entity.isSquished || isFinishing || isDestroyed) return
                                    entity.view.animate()
                                        .scaleX(entity.baseScale)
                                        .scaleY(entity.baseScale)
                                        .setDuration(140L)
                                        .setInterpolator(overshootInterp)
                                        .setListener(null)
                                        .start()
                                }
                            })
                            .start()
                    }

                    // Cambio de sprite progresivo según daño recibido
                    entity.iconView.clearColorFilter()
                    ponerSpriteMosquito(
                        entity.iconView,
                        if (entity.hp == 2) R.drawable.avd_mosquito_armored_dmg1
                        else R.drawable.avd_mosquito_armored_dmg2
                    )
                    mostrarTextoFlotante(entity.renderX, entity.renderY, "HP ${entity.hp}/${entity.maxHp}", COLOR_CRIT_AMBER)
                } else {
                    aplastarMosquito(entity, puntosBonus = 30, contarBaja = true)
                    reponerMosquitoSiCorresponde()
                }
            }

            TipoMosquito.VENENOSO -> {
                entity.isSquished = true
                entity.iconView.clearColorFilter()
                ponerSpriteMosquito(entity.iconView, R.drawable.ic_mosquito_squished_venom)
                mostrarTextoFlotante(entity.renderX, entity.renderY, "¡VENENO!", COLOR_POISON_LIME)
                activarGasVenenoso()
                animarYRemoverMosquito(entity)
            }

            TipoMosquito.EXPLOSIVO -> {
                detonarMosquitoExplosivo(entity)
            }
        }
    }

    private fun reponerMosquitoSiCorresponde() {
        if (!juegoActivo || partidaTerminada) return
        if (mosquitoList.count { !it.isSquished } < obtenerMaxMosquitos() / 2) {
            crearMosquito()
        }
    }

    private fun detonarMosquitoExplosivo(entity: MosquitoEntity) {
        if (entity.isSquished) return
        entity.isSquished = true

        soundManager.playExplosion()
        ejecutarScreenShake()
        mostrarTextoFlotante(entity.renderX, entity.renderY, "¡BOOM! -1", COLOR_EXPLOSIVE_PINK)
        val cx = entity.renderX + entity.viewSizePx / 2f
        val cy = entity.renderY + entity.viewSizePx / 2f
        mostrarShockwaveExplosion(cx, cy)

        val gen = ++entity.animGeneration
        entity.view.animate().setListener(null)
        entity.view.animate().cancel()
        entity.iconView.clearColorFilter()
        ponerSpriteMosquito(entity.iconView, R.drawable.ic_mosquito_squished_explosive)
        if (PrefsHelper.isEfectosActivos(this)) {
            entity.view.animate()
                .scaleX(entity.baseScale * 1.75f)
                .scaleY(entity.baseScale * 1.75f)
                .alpha(0f)
                .setDuration(310L)
                .setInterpolator(decelerateInterp)
                .setListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false
                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }
                    override fun onAnimationEnd(animation: Animator) {
                        if (cancelled || entity.animGeneration != gen) return
                        devolverMosquitoAlPool(entity)
                    }
                })
        } else {
            devolverMosquitoAlPool(entity)
        }

        perderVida(parpadearMeowl = false, esExplosion = true)
    }

    private fun aplastarMosquito(
        entity: MosquitoEntity,
        puntosBonus: Int = 10,
        contarBaja: Boolean = true,
        reproducirFeedback: Boolean = true,
        animarHud: Boolean = true
    ) {
        if (entity.isSquished) return
        entity.isSquished = true

        if (reproducirFeedback) {
            vibrarImpacto(35)
            soundManager.playSquish()
        }

        // Actualizar puntuación con pulso HUD
        puntaje += puntosBonus
        tvPuntaje.text = "Puntos: $puntaje"
        if (animarHud) {
            AnimUtils.animarPulsoPop(tvPuntaje, 1.14f, 170L)
        }

        // Dejar mancha roja, verde o gris pizarra semi-transparente con fade-out de 2.5s al morir BASE / BLINDADO
        if (entity.tipo == TipoMosquito.BASE || entity.tipo == TipoMosquito.BLINDADO) {
            val splatX = entity.renderX + (entity.viewSizePx - splatBaseSizePx) / 2f
            val splatY = entity.renderY + (entity.viewSizePx - splatBaseSizePx) / 2f
            val colorOverride = if (entity.tipo == TipoMosquito.BLINDADO) {
                Color.parseColor("#78909C")
            } else {
                null
            }
            crearManchaMuerte(splatX, splatY, entity.sizePx, colorOverride = colorOverride)
        }

        // Cambiar gráfico a vector aplastado según tipo
        entity.iconView.clearColorFilter()
        ponerSpriteMosquito(
            entity.iconView,
            when (entity.tipo) {
                TipoMosquito.VENENOSO -> R.drawable.ic_mosquito_squished_venom
                TipoMosquito.EXPLOSIVO -> R.drawable.ic_mosquito_squished_explosive
                else -> R.drawable.ic_mosquito_squished
            }
        )

        mostrarTextoFlotante(entity.renderX, entity.renderY, "+$puntosBonus", COLOR_GOLD)
        animarYRemoverMosquito(entity)

        // Registrar baja y comprobar meta del nivel
        if (contarBaja) {
            bajasActuales++
            actualizarHUDMeta()
            if (animarHud) {
                AnimUtils.animarPulsoPop(tvMetaJuego, 1.12f, 170L)
            }

            if (modoJuego != ModoJuego.INFINITO &&
                nivelConfig.metaBajas > 0 &&
                bajasActuales >= nivelConfig.metaBajas
            ) {
                finalizarPartida(victoria = true)
            }
        }
    }

    private fun crearManchaMuerte(x: Float, y: Float, sizePx: Int, colorOverride: Int? = null) {
        if (!PrefsHelper.isEfectosActivos(this)) return
        val mancha = splatViewPool.removeFirstOrNull() ?: crearVistaMancha()
        val gen = ((mancha.tag as? Int) ?: 0) + 1
        mancha.tag = gen
        mancha.animate().setListener(null)
        mancha.animate().cancel()

        val colorMancha = colorOverride ?: if (random.nextBoolean()) COLOR_BLOOD_RED else COLOR_BUG_GREEN
        mancha.setColorFilter(colorMancha, PorterDuff.Mode.SRC_IN)
        val splatScale = sizePx.toFloat() / splatBaseSizePx.toFloat()
        mancha.alpha = 0.55f
        mancha.scaleX = splatScale
        mancha.scaleY = splatScale
        mancha.translationX = x
        mancha.translationY = y
        mancha.rotation = random.nextFloat() * 360f
        mancha.visibility = View.VISIBLE

        mancha.animate()
            .alpha(0f)
            .setDuration(DURACION_MANCHA_MS)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || mancha.tag != gen) return
                    mancha.animate().setListener(null)
                    mancha.visibility = View.INVISIBLE
                    mancha.clearColorFilter()
                    if (!isFinishing && !isDestroyed) {
                        splatViewPool.addLast(mancha)
                    }
                }
            })
    }

    private fun animarYRemoverMosquito(entity: MosquitoEntity) {
        if (!PrefsHelper.isEfectosActivos(this)) {
            devolverMosquitoAlPool(entity)
            return
        }
        val gen = ++entity.animGeneration
        entity.view.animate().setListener(null)
        entity.view.animate().cancel()
        entity.view.animate()
            .scaleX(entity.baseScale * 1.32f)
            .scaleY(entity.baseScale * 1.32f)
            .alpha(0.95f)
            .setDuration(120L)
            .setInterpolator(overshootInterp)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || entity.animGeneration != gen || isFinishing || isDestroyed) return
                    entity.view.animate()
                        .scaleX(entity.baseScale * 0.2f)
                        .scaleY(entity.baseScale * 0.2f)
                        .alpha(0f)
                        .setDuration(210L)
                        .setInterpolator(accelerateInterp)
                        .setListener(object : AnimatorListenerAdapter() {
                            private var innerCancelled = false
                            override fun onAnimationCancel(animation: Animator) {
                                innerCancelled = true
                            }
                            override fun onAnimationEnd(animation: Animator) {
                                if (innerCancelled || entity.animGeneration != gen) return
                                devolverMosquitoAlPool(entity)
                            }
                        })
                }
            })
    }

    private fun mostrarTextoFlotante(x: Float, y: Float, texto: String, color: Int) {
        val tv = textViewPool.removeFirstOrNull() ?: crearVistaTextoFlotante()
        floatingTextHideRunnables.remove(tv)?.let { handler.removeCallbacks(it) }
        val gen = ((tv.tag as? Int) ?: 0) + 1
        tv.tag = gen
        tv.animate().setListener(null)
        tv.animate().cancel()

        tv.text = texto
        tv.setTextColor(color)
        tv.alpha = 1f
        tv.rotation = 0f
        tv.translationX = x
        tv.translationY = y
        tv.visibility = View.VISIBLE

        if (!PrefsHelper.isEfectosActivos(this)) {
            tv.scaleX = 1f
            tv.scaleY = 1f
            val hideRunnable = Runnable {
                floatingTextHideRunnables.remove(tv)
                if (tv.tag != gen) return@Runnable
                tv.visibility = View.INVISIBLE
                if (!isFinishing && !isDestroyed) {
                    textViewPool.addLast(tv)
                }
            }
            floatingTextHideRunnables[tv] = hideRunnable
            handler.postDelayed(hideRunnable, 590L)
            return
        }

        tv.scaleX = 0.75f
        tv.scaleY = 0.75f

        tv.animate()
            .translationY(y - 90f)
            .alpha(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(780L)
            .setInterpolator(decelerateInterp)
            .setListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled || tv.tag != gen) return
                    tv.animate().setListener(null)
                    tv.visibility = View.INVISIBLE
                    if (!isFinishing && !isDestroyed) {
                        textViewPool.addLast(tv)
                    }
                }
            })
            .start()
    }

    // --- MOTOR DE FÍSICAS (VSync-synced) ---
    private fun actualizarFisicasMosquitos(dtMs: Long, dtSec: Float) {
        if (!juegoActivo || partidaTerminada) return

        val anchoRef = if (cachedAnchoRef > 0) cachedAnchoRef else resources.displayMetrics.widthPixels
        val altoRef = if (cachedAltoRef > 0) cachedAltoRef else (resources.displayMetrics.heightPixels * 0.75f).toInt()

        val meowlCenterX = if (cachedMeowlCenterX > 0f) cachedMeowlCenterX else anchoRef / 2f
        val meowlCenterY = if (cachedMeowlCenterY > 0f) cachedMeowlCenterY else altoRef / 2f
        val meowlRadio = if (cachedMeowlRadio > 0f) cachedMeowlRadio else dpToPx(96) * 0.42f

        val efectosActivos = PrefsHelper.isEfectosActivos(this)
        val frameScale = dtSec * 50f
        val retargetDistPx = dpToPx(24).toFloat()
        val radioAlertaMeowlSq = (meowlRadio * 2.3f) * (meowlRadio * 2.3f)
        var hayMosquitoCercaMeowl = false

        for (i in mosquitoList.lastIndex downTo 0) {
            val entity = mosquitoList[i]
            if (entity.isSquished) continue

            // 1. Escapatoria por tiempo (pausable)
            entity.aliveTimeMs += dtMs
            val limiteVida = if (entity.tipo == TipoMosquito.EXPLOSIVO) 8500L else 12000L
            if (entity.aliveTimeMs > limiteVida) {
                entity.isSquished = true
                val gen = ++entity.animGeneration
                entity.view.animate().setListener(null)
                entity.view.animate().cancel()

                // En modo INFINITO, si un mosquito normal/blindado escapa sin ser cazado resta 1 vida
                val castigarEscape = modoJuego == ModoJuego.INFINITO &&
                    (entity.tipo == TipoMosquito.BASE || entity.tipo == TipoMosquito.BLINDADO)

                if (efectosActivos) {
                    entity.view.animate()
                        .alpha(0f)
                        .setDuration(320L)
                        .setInterpolator(accelerateInterp)
                        .setListener(object : AnimatorListenerAdapter() {
                            private var cancelled = false
                            override fun onAnimationCancel(animation: Animator) {
                                cancelled = true
                            }
                            override fun onAnimationEnd(animation: Animator) {
                                if (cancelled || entity.animGeneration != gen) return
                                devolverMosquitoAlPool(entity)
                            }
                        })
                        .start()
                } else {
                    devolverMosquitoAlPool(entity)
                }

                if (castigarEscape) {
                    mostrarTextoFlotante(
                        (anchoRef * 0.35f),
                        (altoRef * 0.25f),
                        "¡Escapó! -1",
                        COLOR_ESCAPE_RED
                    )
                    perderVida(parpadearMeowl = false)
                }
                continue
            }

            // 2. Actualizar objetivo
            if (modoJuego == ModoJuego.DEFENSA && entity.tipo != TipoMosquito.EXPLOSIVO) {
                entity.targetX = meowlCenterX - entity.viewSizePx / 2f
                entity.targetY = meowlCenterY - entity.viewSizePx / 2f
            }

            val dx = entity.targetX - entity.posX
            val dy = entity.targetY - entity.posY
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()

            // Re-enrutar en ATAQUE / INFINITO independiente de Hz
            if (modoJuego != ModoJuego.DEFENSA) {
                entity.nextRetargetSec -= dtSec
                if (dist < retargetDistPx || entity.nextRetargetSec <= 0f) {
                    entity.targetX = random.nextInt((anchoRef - entity.viewSizePx).coerceAtLeast(10)).toFloat()
                    entity.targetY = random.nextInt((altoRef - entity.viewSizePx).coerceAtLeast(10)).toFloat()
                    entity.nextRetargetSec = 1.2f + random.nextFloat() * 1.8f
                }
            } else if (entity.tipo == TipoMosquito.EXPLOSIVO && dist < retargetDistPx) {
                // El explosivo terminó de cruzar la pantalla sin ser tocado: despawn seguro
                entity.isSquished = true
                devolverMosquitoAlPool(entity)
                continue
            }

            // 3. Steering suave, amortiguación exponencial y "Buzzing Wiggle"
            val ux: Float
            val uy: Float
            if (dist > 0.001f) {
                ux = dx / dist
                uy = dy / dist
            } else {
                ux = 0f
                uy = 0f
            }

            val desiredVx = ux * entity.speed
            val desiredVy = uy * entity.speed
            val turnBlend = 1f - exp(-5.5f * dtSec)
            entity.vx += (desiredVx - entity.vx) * turnBlend
            entity.vy += (desiredVy - entity.vy) * turnBlend

            val vMag = hypot(entity.vx.toDouble(), entity.vy.toDouble()).toFloat()
            if (vMag > 0.001f) {
                val targetMag = vMag + (entity.speed - vMag) * (1f - exp(-8f * dtSec))
                val magScale = targetMag / vMag
                entity.vx *= magScale
                entity.vy *= magScale
            }

            entity.posX += entity.vx * dtSec
            entity.posY += entity.vy * dtSec

            val vNorm = hypot(entity.vx.toDouble(), entity.vy.toDouble()).toFloat()
            val perpX: Float
            val perpY: Float
            if (vNorm > 0.001f) {
                perpX = -entity.vy / vNorm
                perpY = entity.vx / vNorm
            } else {
                perpX = 0f
                perpY = 1f
            }

            entity.buzzPhase += entity.buzzFreq * frameScale
            val wiggle = sin(entity.buzzPhase.toDouble()).toFloat() * entity.buzzAmp

            val renderX = entity.posX + perpX * wiggle
            val renderY = entity.posY + perpY * wiggle
            entity.renderX = renderX
            entity.renderY = renderY

            // Rotación suave por ángulo más corto
            val targetAngleDeg = Math.toDegrees(atan2(entity.vy.toDouble(), entity.vx.toDouble())).toFloat() + 90f
            val deltaDeg = ((targetAngleDeg - entity.currentAngleDeg + 540f).mod(360f)) - 180f
            entity.currentAngleDeg += deltaDeg * (1f - exp(-12f * dtSec))
            entity.iconView.rotation = entity.currentAngleDeg

            // Pop-in de spawn + aleteo sutil
            if (entity.aliveTimeMs >= entity.hitAnimUntilMs) {
                if (efectosActivos) {
                    entity.spawnProgress = (entity.spawnProgress + dtSec / 0.18f).coerceAtMost(1f)
                    val inv = 1f - entity.spawnProgress
                    val pop = 0.35f + 0.65f * (1f - inv * inv)
                    entity.wingPhase += dtSec * 38f
                    val wing = 1f + sin(entity.wingPhase.toDouble()).toFloat() * 0.045f
                    entity.view.scaleX = entity.baseScale * pop * wing
                    entity.view.scaleY = entity.baseScale * pop * (2f - wing)
                } else {
                    entity.spawnProgress = 1f
                    entity.view.scaleX = entity.baseScale
                    entity.view.scaleY = entity.baseScale
                }
            }

            entity.view.translationX = renderX
            entity.view.translationY = renderY

            // Pulso del badge de advertencia en mosquitos explosivos
            entity.warningBadgeView?.let { badge ->
                if (efectosActivos) {
                    val wave = (sin(entity.aliveTimeMs * 0.014) * 0.5 + 0.5).toFloat()
                    badge.alpha = 0.55f + 0.45f * wave
                    val s = 0.92f + 0.22f * wave
                    badge.scaleX = s
                    badge.scaleY = s
                } else {
                    badge.alpha = 1f
                    badge.scaleX = 1f
                    badge.scaleY = 1f
                }
            }

            // 4. Colisión y alerta de proximidad con Meowl en modo DEFENSA
            if (modoJuego == ModoJuego.DEFENSA && entity.tipo != TipoMosquito.EXPLOSIVO) {
                val mosqCenterX = renderX + entity.viewSizePx / 2f
                val mosqCenterY = renderY + entity.viewSizePx / 2f
                val dxM = mosqCenterX - meowlCenterX
                val dyM = mosqCenterY - meowlCenterY
                val distMeowlSq = dxM * dxM + dyM * dyM
                val radioTotal = meowlRadio + entity.sizePx * 0.30f

                if (distMeowlSq < radioTotal * radioTotal) {
                    entity.isSquished = true
                    devolverMosquitoAlPool(entity)
                    mostrarTextoFlotante(meowlCenterX - dpToPx(24), meowlCenterY - dpToPx(48), "¡Meowl herido!", COLOR_ESCAPE_RED)
                    perderVida(parpadearMeowl = true)
                } else if (distMeowlSq <= radioAlertaMeowlSq) {
                    hayMosquitoCercaMeowl = true
                }
            }
        }

        if (modoJuego == ModoJuego.DEFENSA && ivMeowl.visibility == View.VISIBLE) {
            val enFlashDanio = SystemClock.uptimeMillis() < meowlDamageFlashUntilMs
            if (!enFlashDanio) {
                if (hayMosquitoCercaMeowl) {
                    if (!meowlAlertaActiva) {
                        meowlAlertaActiva = true
                        if (efectosActivos) {
                            ivMeowl.clearColorFilter()
                            ivMeowl.setImageResource(R.drawable.ic_meowl_alert)
                        }
                    }
                    ivMeowl.rotation = if (efectosActivos) {
                        (sin(SystemClock.uptimeMillis() * 0.022) * 4.5).toFloat()
                    } else {
                        0f
                    }
                } else if (meowlAlertaActiva) {
                    resetearAlertaMeowl()
                }
            }
        }
    }

    // --- FIN DE PARTIDA Y PERSISTENCIA EN FIRESTORE ---
    private fun finalizarPartida(victoria: Boolean) {
        if (partidaTerminada) return
        partidaTerminada = true
        juegoActivo = false
        detenerBucles()
        if (venenoActivo) {
            ocultarGasVenenoso()
        }

        val estrellas = if (victoria && vidas > 0) {
            vidas.coerceIn(1, 3)
        } else {
            0
        }

        if (modoJuego == ModoJuego.INFINITO) {
            PrefsHelper.guardarRecordInfinitoLocal(this, puntaje.toLong())
        }

        val intentFin = Intent(this, GameOverActivity::class.java).apply {
            putExtra(EXTRA_PUNTAJE, puntaje)
            putExtra(EXTRA_ESTRELLAS, estrellas)
            putExtra(EXTRA_VICTORIA, victoria)
            putExtra(EXTRA_NIVEL_ID, nivelConfig.id)
            putExtra(EXTRA_MODO_JUEGO, modoJuego.name)
        }

        val lanzarFin = {
            if (!isFinishing && !isDestroyed) {
                startActivity(intentFin)
                AnimUtils.aplicarTransicionPantalla(this)
                finish()
            }
        }

        if (!PrefsHelper.isEfectosActivos(this)) {
            lanzarFin()
            return
        }

        val textoFin = when {
            victoria -> "¡VICTORIA!"
            modoJuego == ModoJuego.INFINITO -> "¡FIN DE LA ARENA!"
            else -> "¡DERROTA!"
        }
        mostrarBannerOleada(textoFin)

        finPartidaRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable {
            finPartidaRunnable = null
            lanzarFin()
        }
        finPartidaRunnable = runnable
        handler.postDelayed(runnable, 620L)
    }

    // --- MENÚ DE PAUSA ---
    private fun mostrarMenuPausa() {
        if (partidaTerminada || dialogPausa?.isShowing == true) return
        pausaManual = true
        juegoActivo = false
        detenerBucles()

        val pauseView = LayoutInflater.from(this).inflate(R.layout.layout_pause, null)
        val tvPausaContexto = pauseView.findViewById<TextView>(R.id.tvPausaContexto)
        tvPausaContexto?.text = if (modoJuego == ModoJuego.INFINITO) {
            "Arena Infinita · Oleada $oleadaInfinito · $puntaje pts"
        } else {
            "Nivel ${nivelConfig.id} · ${if (modoJuego == ModoJuego.ATAQUE) "Ataque" else "Defensa"} · $puntaje pts"
        }

        val dialog = DialogHelper.crearDialogoTarjeta(this, pauseView, cancelable = false)
        dialogPausa = dialog
        dialog.show()

        val btnReanudar = pauseView.findViewById<MaterialButton>(R.id.btnReanudar)
        val btnReiniciar = pauseView.findViewById<MaterialButton>(R.id.btnReiniciar)
        val btnAjustesPausa = pauseView.findViewById<MaterialButton>(R.id.btnAjustesPausa)
        val btnSalirHome = pauseView.findViewById<MaterialButton>(R.id.btnSalirHome)

        btnReanudar?.let { AnimUtils.aplicarFeedbackTactil(it) }
        btnReiniciar?.let { AnimUtils.aplicarFeedbackTactil(it) }
        btnAjustesPausa?.let { AnimUtils.aplicarFeedbackTactil(it) }
        btnSalirHome?.let { AnimUtils.aplicarFeedbackTactil(it) }

        btnReanudar?.setOnClickListener {
            pausaManual = false
            dialog.dismiss()
            dialogPausa = null
            if (!partidaTerminada) {
                iniciarBuclesDeJuego()
                if (venenoActivo) {
                    handler.postDelayed(venenoDismissRunnable, 1500L)
                }
            }
        }

        btnReiniciar?.setOnClickListener {
            DialogHelper.mostrarConfirmacion(
                context = this,
                titulo = "Reiniciar partida",
                mensaje = "¿Seguro que deseas reiniciar la partida? Perderás todo el puntaje y avance actual.",
                textoConfirmar = "Sí, reiniciar",
                iconoRes = R.drawable.ic_restart,
                colorAcentoRes = R.color.jungle_orange
            ) {
                pausaManual = false
                dialog.dismiss()
                dialogPausa = null
                recreate()
            }
        }

        btnAjustesPausa?.setOnClickListener {
            PrefsHelper.mostrarDialogoAjustes(this)
        }

        btnSalirHome?.setOnClickListener {
            DialogHelper.mostrarConfirmacion(
                context = this,
                titulo = "Salir al menú",
                mensaje = "¿Seguro que deseas salir al menú principal? Perderás el avance y recompensas de esta partida en curso.",
                textoConfirmar = "Sí, salir",
                iconoRes = R.drawable.ic_home,
                colorAcentoRes = R.color.jungle_crimson
            ) {
                pausaManual = false
                partidaTerminada = true
                dialog.dismiss()
                dialogPausa = null
                finish()
                AnimUtils.aplicarTransicionPantalla(this)
            }
        }
    }

    // --- CICLO DE VIDA SEGURO (SIN MEMORY LEAKS NI CRASHES) ---
    override fun onPause() {
        super.onPause()
        juegoActivo = false
        detenerBucles()
        if (partidaTerminada) {
            val pending = finPartidaRunnable
            if (pending != null && !isFinishing && !isDestroyed) {
                handler.removeCallbacks(pending)
                pending.run()
            }
        } else if (!pausaManual) {
            pausadoPorSistema = true
        }
    }

    override fun onResume() {
        super.onResume()
        if (!partidaTerminada && pausadoPorSistema && !pausaManual) {
            pausadoPorSistema = false
            mostrarMenuPausa()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        juegoActivo = false
        partidaTerminada = true
        finPartidaRunnable?.let { handler.removeCallbacks(it) }
        finPartidaRunnable = null
        floatingTextHideRunnables.values.forEach { handler.removeCallbacks(it) }
        floatingTextHideRunnables.clear()
        detenerBucles()
        cancelarOverlaysTransitorios()

        dialogPausa?.dismiss()
        dialogPausa = null

        overlayRaidCloud.animate().setListener(null)
        overlayRaidCloud.animate().cancel()
        overlayMatamoscas.animate().setListener(null)
        overlayMatamoscas.animate().cancel()
        overlayVeneno.animate().setListener(null)
        overlayVeneno.animate().cancel()
        tvAvisoVeneno.animate().setListener(null)
        tvAvisoVeneno.animate().cancel()
        overlayDanio.animate().setListener(null)
        overlayDanio.animate().cancel()
        ivMeowl.animate().setListener(null)
        ivMeowl.animate().cancel()
        tvPuntaje.animate().setListener(null)
        tvPuntaje.animate().cancel()
        tvTiempo.animate().setListener(null)
        tvTiempo.animate().cancel()
        tvMetaJuego.animate().setListener(null)
        tvMetaJuego.animate().cancel()
        AnimUtils.cancelarFeedbackTactil(btnRaid)
        AnimUtils.cancelarFeedbackTactil(btnMatamoscas)
        AnimUtils.cancelarFeedbackTactil(btnPausa)
        AnimUtils.cancelarShake(btnRaid)
        AnimUtils.cancelarShake(btnMatamoscas)
        btnRaid.animate().setListener(null)
        btnRaid.animate().cancel()
        btnMatamoscas.animate().setListener(null)
        btnMatamoscas.animate().cancel()
        btnPausa.animate().setListener(null)
        btnPausa.animate().cancel()
        for (heart in ivVidas) {
            AnimUtils.cancelarShake(heart)
            heart.animate().setListener(null)
            heart.animate().cancel()
        }
        tvBannerOleada.animate().setListener(null)
        tvBannerOleada.animate().cancel()
        contenedor.animate().setListener(null)
        contenedor.animate().cancel()
        contenedor.removeOnLayoutChangeListener(layoutChangeListener)
        ivMeowl.removeOnLayoutChangeListener(layoutChangeListener)
        for (i in 0 until layerMosquitos.childCount) {
            val child = layerMosquitos.getChildAt(i)
            child.animate().setListener(null)
            child.animate().cancel()
        }
        for (i in 0 until layerSplats.childCount) {
            val child = layerSplats.getChildAt(i)
            child.animate().setListener(null)
            child.animate().cancel()
        }
        for (i in 0 until layerEffects.childCount) {
            val child = layerEffects.getChildAt(i)
            child.animate().setListener(null)
            child.animate().cancel()
        }
        mosquitoList.clear()
        baseMosquitoPool.clear()
        explosiveMosquitoPool.clear()
        textViewPool.clear()
        splatViewPool.clear()
        tapRipplePool.clear()
        shockwavePool.clear()
    }
}

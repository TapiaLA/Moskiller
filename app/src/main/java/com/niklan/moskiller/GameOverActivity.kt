package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.BounceInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream

class GameOverActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ANIMAR_AVANCE = "ANIMAR_AVANCE"
        const val EXTRA_NIVEL_COMPLETADO = "NIVEL_COMPLETADO"
        private const val STATE_RECOMPENSA_OTORGADA = "state_recompensa_otorgada"
        private const val STATE_NUEVO_RECORD_LOCAL = "state_nuevo_record_local"
    }

    /** true cuando monedas/exp/récord/estrellas ya se guardaron; evita duplicarlos al recrear la Activity. */
    private var recompensaOtorgada = false
    private var esNuevoRecordLocalGuardado = false

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var soundManager: SoundManager
    private var avisoOfflineMostrado = false
    private var scoreAnimator: ValueAnimator? = null
    private var coinsAnimator: ValueAnimator? = null
    private var xpAnimator: ValueAnimator? = null
    private var newRecordAnimator: AnimatorSet? = null
    private var nextBtnPulseAnimator: AnimatorSet? = null
    private var nextBtnTouchAnimator: ObjectAnimator? = null
    private val starAnimators = mutableListOf<AnimatorSet>()
    private val animatedViews = mutableListOf<View>()
    /** Animaciones de entrada de una sola vez (fondo, flash, Meowl, título, botones). */
    private val introAnimators = mutableListOf<Animator>()
    /** Animaciones "idle" en bucle (respiración, bob, destellos). Se pausan en onPause. */
    private val loopAnimators = mutableListOf<Animator>()
    private var nuevoRecordMostrado = false
    private var shouldPulseNextButton = false
    private var estrellasMostradas = 0
    private var finalMonedas = 0
    private var finalExp = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game_over)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        soundManager = SoundManager.getInstance(this)

        // Recibimos el puntaje, estrellas, victoria y nivel de la partida
        val puntajeFinal = intent.getIntExtra(GameActivity.EXTRA_PUNTAJE, 0)
        val estrellasRecibidas = intent.getIntExtra(GameActivity.EXTRA_ESTRELLAS, -1)
        val victoria = intent.getBooleanExtra(GameActivity.EXTRA_VICTORIA, estrellasRecibidas > 0)
        val nivelId = intent.getIntExtra(GameActivity.EXTRA_NIVEL_ID, 1)
        val modoJuego = intent.getStringExtra(GameActivity.EXTRA_MODO_JUEGO)
        val monedasGanadas = puntajeFinal / 5 // Recompensa: 1 moneda por cada 5 puntos
        val expGanada = (puntajeFinal / 10).coerceAtLeast(1)

        val estrellasEfectivas = if (estrellasRecibidas >= 0) {
            estrellasRecibidas.coerceIn(0, 3)
        } else {
            when {
                !victoria -> 0
                puntajeFinal >= 200 -> 3
                puntajeFinal >= 100 -> 2
                else -> 1
            }
        }

        // Si la Activity se recrea (rotación, cambio de tema, muerte del proceso),
        // la recompensa ya se otorgó: solo se vuelve a pintar la UI.
        recompensaOtorgada = savedInstanceState?.getBoolean(STATE_RECOMPENSA_OTORGADA, false) ?: false
        val primeraVez = !recompensaOtorgada

        val esNuevoRecordLocal: Boolean
        if (primeraVez) {
            // Detectar récord local ANTES de sobrescribirlo en SharedPreferences
            val recordPrevioLocal = if (modoJuego == ModoJuego.INFINITO.name) {
                minOf(
                    getSharedPreferences("MoskillerPrefs", MODE_PRIVATE).getLong("puntaje_max_local", 0L),
                    PrefsHelper.getRecordInfinitoLocal(this)
                )
            } else {
                getSharedPreferences("MoskillerPrefs", MODE_PRIVATE).getLong("puntaje_max_local", 0L)
            }
            esNuevoRecordLocal = puntajeFinal > 0 && puntajeFinal.toLong() > recordPrevioLocal

            // Respaldo inmediato en SharedPreferences (progreso seguro incluso sin internet)
            PrefsHelper.sumarMonedasLocal(this, monedasGanadas.toLong())
            PrefsHelper.sumarExpLocal(this, expGanada.toLong())
            PrefsHelper.guardarPuntajeMaxLocal(this, puntajeFinal.toLong())

            if (victoria && estrellasEfectivas > 0 && nivelId > 0 && modoJuego != ModoJuego.INFINITO.name) {
                PrefsHelper.guardarEstrellasNivel(this, nivelId, estrellasEfectivas)
                val maxNivelId = RepositorioNiveles.niveles.maxOf { it.id }
                if (nivelId < maxNivelId) {
                    PrefsHelper.guardarAnimacionMeowl(this, desdeNivel = nivelId, haciaNivel = nivelId + 1)
                }
            }
            recompensaOtorgada = true
        } else {
            esNuevoRecordLocal = savedInstanceState?.getBoolean(STATE_NUEVO_RECORD_LOCAL, false) ?: false
        }
        esNuevoRecordLocalGuardado = esNuevoRecordLocal

        configurarUI(
            puntaje = puntajeFinal,
            monedas = monedasGanadas,
            exp = expGanada,
            victoria = victoria,
            estrellas = estrellasEfectivas,
            nivelId = nivelId,
            modoJuego = modoJuego,
            esNuevoRecordLocal = esNuevoRecordLocal
        )
        if (primeraVez) {
            guardarProgreso(puntajeFinal, monedasGanadas, expGanada, victoria, estrellasEfectivas, nivelId, modoJuego)
            if (victoria) soundManager.playVictory() else soundManager.playDefeat()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_RECOMPENSA_OTORGADA, recompensaOtorgada)
        outState.putBoolean(STATE_NUEVO_RECORD_LOCAL, esNuevoRecordLocalGuardado)
    }

    private fun configurarUI(
        puntaje: Int,
        monedas: Int,
        exp: Int,
        victoria: Boolean,
        estrellas: Int,
        nivelId: Int,
        modoJuego: String?,
        esNuevoRecordLocal: Boolean
    ) {
        finalMonedas = monedas
        finalExp = exp

        val ivMeowlResultado = findViewById<ImageView>(R.id.ivMeowlResultado)
        val tvEstado = findViewById<TextView>(R.id.tvEstadoPartida)
        val tvSubtitulo = findViewById<TextView>(R.id.tvSubtituloPartida)
        val layoutEstrellas = findViewById<LinearLayout>(R.id.layoutEstrellas)
        val estrellasViews = listOf(
            findViewById<ImageView>(R.id.ivEstrella1),
            findViewById<ImageView>(R.id.ivEstrella2),
            findViewById<ImageView>(R.id.ivEstrella3)
        )

        if (modoJuego == ModoJuego.INFINITO.name) {
            ivMeowlResultado.clearColorFilter()
            PrefsHelper.aplicarTinteSkinMeowl(this, ivMeowlResultado)
            tvEstado.text = "FIN DE LA ARENA"
            tvEstado.setTextColor(ContextCompat.getColor(this, R.color.mil_gold))
            tvEstado.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_flag_arena, 0, 0, 0)
            tvSubtitulo.text = "Modo Infinito finalizado"
            estrellasMostradas = when {
                puntaje >= 300 -> 3
                puntaje >= 150 -> 2
                puntaje > 0 -> 1
                else -> 0
            }
        } else if (victoria) {
            ivMeowlResultado.clearColorFilter()
            ivMeowlResultado.setImageResource(R.drawable.ic_meowl_victory)
            tvEstado.text = "¡VICTORIA!"
            tvEstado.setTextColor(ContextCompat.getColor(this, R.color.mil_green_light))
            tvEstado.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_trophy, 0, 0, 0)
            tvSubtitulo.text = "¡Nivel $nivelId completado con éxito!"
            estrellasMostradas = estrellas.coerceIn(0, 3)
        } else {
            ivMeowlResultado.clearColorFilter()
            ivMeowlResultado.setImageResource(R.drawable.ic_meowl_defeat)
            tvEstado.text = "DERROTA"
            tvEstado.setTextColor(ContextCompat.getColor(this, R.color.mil_red_light))
            tvEstado.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_defeat_badge, 0, 0, 0)
            tvSubtitulo.text = "Te quedaste sin vidas en el Nivel $nivelId"
            estrellasMostradas = 0
        }

        layoutEstrellas.contentDescription = "$estrellasMostradas de 3 estrellas"

        val tvResultadoFinal = findViewById<TextView>(R.id.tvResultadoFinal)
        val layoutRecompensas = findViewById<View>(R.id.layoutRecompensas)
        val tvMonedasGanadas = findViewById<TextView>(R.id.tvMonedasGanadas)
        val tvXpGanada = findViewById<TextView>(R.id.tvXpGanada)
        val btnReiniciar = findViewById<MaterialButton>(R.id.btnReiniciarJuego)
        val btnCompartir = findViewById<MaterialButton>(R.id.btnCompartir)
        val btnHome = findViewById<MaterialButton>(R.id.btnHomeGameOver)
        val btnSiguiente = findViewById<MaterialButton>(R.id.btnSiguienteNivel)
        val barraBotones = findViewById<LinearLayout>(R.id.barraBotones)
            ?: (btnReiniciar.parent as? LinearLayout)

        val celebracionActiva = victoria || (modoJuego == ModoJuego.INFINITO.name && puntaje > 0)
        shouldPulseNextButton = victoria || modoJuego == ModoJuego.INFINITO.name

        findViewById<ImageView>(R.id.ivFondoGameOver).setImageResource(
            if (celebracionActiva) R.drawable.bg_gameover_victoria else R.drawable.bg_gameover_derrota
        )

        aplicarAnimacionesEntrada(
            puntaje = puntaje,
            monedas = monedas,
            exp = exp,
            estrellasMostradas = estrellasMostradas,
            celebracionActiva = celebracionActiva,
            ivMeowlResultado = ivMeowlResultado,
            tvEstado = tvEstado,
            tvSubtitulo = tvSubtitulo,
            estrellasViews = estrellasViews,
            tvResultadoFinal = tvResultadoFinal,
            layoutRecompensas = layoutRecompensas,
            tvMonedasGanadas = tvMonedasGanadas,
            tvXpGanada = tvXpGanada,
            barraBotones = barraBotones
        )

        if (celebracionActiva) {
            findViewById<ConfettiOverlayView>(R.id.confettiOverlay).startBurst()
        }

        if (esNuevoRecordLocal) {
            // Aparece cuando el contador de puntos ya casi terminó (momento de "payoff")
            mostrarInsigniaNuevoRecord(delayMs = 1760L)
        }

        // --- BOTONES CIRCULARES ---
        AnimUtils.aplicarFeedbackTactil(btnReiniciar)
        AnimUtils.aplicarFeedbackTactil(btnCompartir)
        AnimUtils.aplicarFeedbackTactil(btnHome)
        aplicarFeedbackTactilBtnSiguiente(btnSiguiente)

        // Compartir Récord en Redes Sociales (Imagen + Texto)
        btnCompartir.setOnClickListener {
            compartirRécordProfesional(puntaje)
        }

        // Reiniciar: Vuelve a intentar el mismo nivel y modo
        btnReiniciar.setOnClickListener {
            val intentReiniciar = Intent(this, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_NIVEL_ID, nivelId)
                if (modoJuego != null) {
                    putExtra(GameActivity.EXTRA_MODO_JUEGO, modoJuego)
                }
            }
            navegarYFinalizar(intentReiniciar)
        }

        // Home: Regresa al mapa principal
        btnHome.setOnClickListener {
            val homeIntent = Intent(this, HomeActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            navegarYFinalizar(homeIntent)
        }

        // Siguiente: Si ganó en campaña, regresa a HomeActivity con ANIMAR_AVANCE = true para animar a Meowl
        if (!victoria && modoJuego != ModoJuego.INFINITO.name) {
            btnSiguiente.alpha = 0.45f
        } else {
            // Espera a que termine el pop-in de los botones antes de empezar a "respirar"
            iniciarPulsoSiguienteNivel(startDelayMs = 2470L)
        }

        btnSiguiente.setOnClickListener {
            if (modoJuego == ModoJuego.INFINITO.name) {
                val intentInfinito = Intent(this, GameActivity::class.java).apply {
                    putExtra(GameActivity.EXTRA_MODO_JUEGO, ModoJuego.INFINITO.name)
                }
                navegarYFinalizar(intentInfinito)
            } else if (victoria) {
                val homeIntent = Intent(this, HomeActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_ANIMAR_AVANCE, true)
                    putExtra(EXTRA_NIVEL_COMPLETADO, nivelId)
                }
                navegarYFinalizar(homeIntent)
            } else {
                AnimUtils.animarShakeError(btnSiguiente)
                Toast.makeText(
                    this,
                    "Completa el Nivel $nivelId para avanzar al siguiente.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun navegarYFinalizar(intent: Intent) {
        startActivity(intent)
        finish()
        AnimUtils.aplicarTransicionPantalla(this)
    }

    private fun cancelarAnimacionVista(view: View?) {
        view?.animate()?.setListener(null)?.setStartDelay(0L)?.cancel()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun aplicarFeedbackTactilBtnSiguiente(btnSiguiente: View) {
        val downInterpolator = DecelerateInterpolator()
        val upInterpolator = OvershootInterpolator(2.0f)
        var isPressedDown = false

        fun animarEscala(
            targetScale: Float,
            durationMs: Long,
            interpolator: TimeInterpolator,
            onComplete: (() -> Unit)? = null
        ) {
            nextBtnTouchAnimator?.cancel()
            nextBtnTouchAnimator = ObjectAnimator.ofPropertyValuesHolder(
                btnSiguiente,
                PropertyValuesHolder.ofFloat(View.SCALE_X, targetScale),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, targetScale)
            ).apply {
                duration = durationMs
                this.interpolator = interpolator
                addListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false

                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                        if (nextBtnTouchAnimator === animation) {
                            nextBtnTouchAnimator = null
                        }
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (nextBtnTouchAnimator === animation) {
                            nextBtnTouchAnimator = null
                        }
                        if (!cancelled) {
                            onComplete?.invoke()
                        }
                    }
                })
                start()
            }
        }

        btnSiguiente.setOnTouchListener { v, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                AnimUtils.vibrarPulsacion(v)
            }
            if (!PrefsHelper.isEfectosActivos(v.context)) {
                isPressedDown = false
                nextBtnTouchAnimator?.cancel()
                nextBtnTouchAnimator = null
                v.scaleX = 1f
                v.scaleY = 1f
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isPressedDown = true
                    nextBtnPulseAnimator?.pause()
                    animarEscala(0.93f, 80L, downInterpolator)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isPressedDown &&
                        (event.x < 0f || event.x > v.width || event.y < 0f || event.y > v.height)
                    ) {
                        isPressedDown = false
                        animarEscala(1.0f, 120L, upInterpolator) {
                            if (!isFinishing && !isDestroyed) {
                                nextBtnPulseAnimator?.resume()
                            }
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isPressedDown || v.scaleX != 1f || v.scaleY != 1f) {
                        isPressedDown = false
                        animarEscala(1.0f, 120L, upInterpolator) {
                            if (!isFinishing && !isDestroyed) {
                                nextBtnPulseAnimator?.resume()
                            }
                        }
                    } else {
                        isPressedDown = false
                        if (!isFinishing && !isDestroyed) {
                            nextBtnPulseAnimator?.resume()
                        }
                    }
                }
            }
            false
        }
    }

    private fun aplicarAnimacionesEntrada(
        puntaje: Int,
        monedas: Int,
        exp: Int,
        estrellasMostradas: Int,
        celebracionActiva: Boolean,
        ivMeowlResultado: ImageView,
        tvEstado: TextView,
        tvSubtitulo: TextView,
        estrellasViews: List<ImageView>,
        tvResultadoFinal: TextView,
        layoutRecompensas: View?,
        tvMonedasGanadas: TextView,
        tvXpGanada: TextView,
        barraBotones: LinearLayout?
    ) {
        scoreAnimator?.cancel()
        scoreAnimator = null
        coinsAnimator?.cancel()
        coinsAnimator = null
        xpAnimator?.cancel()
        xpAnimator = null
        starAnimators.forEach { it.cancel() }
        starAnimators.clear()
        animatedViews.forEach { cancelarAnimacionVista(it) }
        animatedViews.clear()
        cancelarAnimacionVista(tvMonedasGanadas)
        cancelarAnimacionVista(tvXpGanada)
        estrellasViews.forEach { cancelarAnimacionVista(it) }
        cancelarAnimadores(introAnimators)
        cancelarAnimadores(loopAnimators)

        if (!PrefsHelper.isEfectosActivos(this)) {
            tvResultadoFinal.text = "$puntaje"
            tvMonedasGanadas.text = "+$monedas Monedas"
            tvXpGanada.text = "+$exp XP"
            estrellasViews.forEachIndexed { index, starView ->
                starView.setImageResource(
                    if (index < estrellasMostradas) R.drawable.ic_star_filled else R.drawable.ic_star_empty
                )
                starView.alpha = 1f
                starView.scaleX = 1f
                starView.scaleY = 1f
                starView.rotation = 0f
            }
            return
        }

        // ================== COREOGRAFÍA (timeline en ms) ==================
        // Victoria: flash blanco → Meowl cae con rebote → título "slam" → estrellas una a una
        //           → contador de puntos → recompensas → botones pop-in → loops idle.
        // Derrota:  fondo frío → Meowl cae pesado → título se desploma → flash carmesí + screen shake
        //           → estrellas vacías → contador → botones → "hint" en Reiniciar.
        val esVictoria = celebracionActiva
        val tTitulo = 210L
        val tSubtitulo = 550L
        val tEstrellas = 730L
        val pasoEstrella = 300L
        val tPuntaje = 830L
        val tRecompensas = 1070L
        val tBotones = 1330L

        val ivFondo = findViewById<ImageView>(R.id.ivFondoGameOver)
        val vFlash = findViewById<View>(R.id.vFlashOverlay)
        val contenido = findViewById<View>(R.id.contenidoGameOver)

        animarFondo(ivFondo, esVictoria)
        if (esVictoria) {
            vFlash?.let { animarFlash(it, Color.WHITE, floatArrayOf(0.6f, 0f), 380L) }
        }
        animarMeowl(ivMeowlResultado, esVictoria)
        animarTitulo(tvEstado, esVictoria, tTitulo) {
            vibrarSuave(tvEstado)
            if (!esVictoria) {
                // Impacto de la derrota: "hit flash" doble + sacudida de cámara
                vFlash?.let {
                    animarFlash(
                        it,
                        ContextCompat.getColor(this, R.color.jungle_crimson),
                        floatArrayOf(0.45f, 0f, 0.2f, 0f),
                        520L
                    )
                }
                contenido?.let { sacudirPantalla(it) }
            }
        }

        // --- Contador de puntos (tick-up) con "pop" final ---
        tvResultadoFinal.text = "0"
        if (puntaje > 0) {
            scoreAnimator = ValueAnimator.ofInt(0, puntaje).apply {
                duration = (780L + puntaje * 4L).coerceIn(910L, 1950L)
                startDelay = tPuntaje
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener { anim ->
                    tvResultadoFinal.text = "${anim.animatedValue as Int}"
                }
                alTerminar {
                    AnimUtils.animarPulsoPop(tvResultadoFinal, peakScale = 1.14f, durationMs = 310L)
                    vibrarSuave(tvResultadoFinal)
                }
                start()
            }
        }

        tvMonedasGanadas.text = "+0 Monedas"
        if (monedas > 0) {
            coinsAnimator = ValueAnimator.ofInt(0, monedas).apply {
                duration = 840L
                startDelay = tRecompensas + 100L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    tvMonedasGanadas.text = "+${anim.animatedValue as Int} Monedas"
                }
                alTerminar { AnimUtils.animarPulsoPop(tvMonedasGanadas) }
                start()
            }
        }

        tvXpGanada.text = "+0 XP"
        if (exp > 0) {
            xpAnimator = ValueAnimator.ofInt(0, exp).apply {
                duration = 840L
                startDelay = tRecompensas + 210L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    tvXpGanada.text = "+${anim.animatedValue as Int} XP"
                }
                alTerminar { AnimUtils.animarPulsoPop(tvXpGanada) }
                start()
            }
        }

        // --- Fade-up escalonado del resto de la UI ---
        val offsetPx = dp(24f)
        val revealInterpolator = DecelerateInterpolator(1.8f)

        val entries = buildList<Pair<View, Long>> {
            add(tvSubtitulo to tSubtitulo)
            add(tvResultadoFinal to tPuntaje)
            findViewById<View>(R.id.tvEtiquetaPuntos)?.let { add(it to tPuntaje + 40L) }
            layoutRecompensas?.let { add(it to tRecompensas) }
            barraBotones?.let { add(it to tBotones) }
        }

        entries.forEach { (view, delay) ->
            animatedViews.add(view)
            view.alpha = 0f
            view.translationY = offsetPx
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delay)
                .setDuration(550L)
                .setInterpolator(revealInterpolator)
                .start()
        }

        // --- Estrellas: "stamp" con overshoot + háptica por cada una ---
        val starOvershoot = OvershootInterpolator(2.6f)
        val starFadeInterpolator = DecelerateInterpolator()

        estrellasViews.forEachIndexed { index, starView ->
            if (index < estrellasMostradas) {
                starView.setImageResource(R.drawable.ic_star_filled)
                starView.alpha = 0f
                starView.scaleX = 0.2f
                starView.scaleY = 0.2f
                starView.rotation = -22f
                starView.translationY = -dp(18f)

                val alphaAnim = ObjectAnimator.ofFloat(starView, View.ALPHA, 0f, 1f).apply {
                    duration = 180L
                    interpolator = starFadeInterpolator
                }
                val stampAnim = ObjectAnimator.ofPropertyValuesHolder(
                    starView,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.2f, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.2f, 1f),
                    PropertyValuesHolder.ofFloat(View.ROTATION, -22f, 0f),
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -dp(18f), 0f)
                ).apply {
                    duration = 520L
                    interpolator = starOvershoot
                }
                AnimatorSet().apply {
                    playTogether(alphaAnim, stampAnim)
                    startDelay = tEstrellas + index * pasoEstrella
                    alTerminar { vibrarSuave(starView) }
                    start()
                }.also { starAnimators.add(it) }

                // Destello idle: las estrellas "titilan" en ola, de vez en cuando
                val inicioTwinkle = tEstrellas + (estrellasMostradas - 1) * pasoEstrella + 910L + index * 290L
                ObjectAnimator.ofPropertyValuesHolder(
                    starView,
                    PropertyValuesHolder.ofKeyframe(
                        View.ROTATION,
                        *keyframes(0f to 0f, 0.06f to -12f, 0.12f to 9f, 0.18f to 0f, 1f to 0f)
                    ),
                    PropertyValuesHolder.ofKeyframe(
                        View.SCALE_X,
                        *keyframes(0f to 1f, 0.09f to 1.15f, 0.18f to 1f, 1f to 1f)
                    ),
                    PropertyValuesHolder.ofKeyframe(
                        View.SCALE_Y,
                        *keyframes(0f to 1f, 0.09f to 1.15f, 0.18f to 1f, 1f to 1f)
                    )
                ).apply {
                    duration = 4160L
                    startDelay = inicioTwinkle
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }.also { loopAnimators.add(it) }
            } else {
                starView.setImageResource(R.drawable.ic_star_empty)
                starView.alpha = 0f
                starView.scaleX = 1f
                starView.scaleY = 1f
                starView.rotation = 0f
                starView.translationY = -dp(10f)

                val caidaVacia = ObjectAnimator.ofPropertyValuesHolder(
                    starView,
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -dp(10f), 0f)
                ).apply {
                    duration = 470L
                    interpolator = starFadeInterpolator
                }
                AnimatorSet().apply {
                    play(caidaVacia)
                    startDelay = tEstrellas + index * 120L
                    start()
                }.also { starAnimators.add(it) }
            }
        }

        // --- Botones: pop-in uno por uno ---
        barraBotones?.let { barra ->
            for (i in 0 until barra.childCount) {
                val btn = barra.getChildAt(i)
                btn.scaleX = 0.4f
                btn.scaleY = 0.4f
                ObjectAnimator.ofPropertyValuesHolder(
                    btn,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.4f, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.4f, 1f)
                ).apply {
                    duration = 550L
                    startDelay = tBotones + i * 100L
                    interpolator = OvershootInterpolator(2.4f)
                    start()
                }.also { introAnimators.add(it) }
            }
        }

        // En derrota, el CTA principal es Reiniciar: un "wiggle" ocasional lo señala
        if (!esVictoria) {
            findViewById<View>(R.id.btnReiniciarJuego)?.let { btn ->
                ObjectAnimator.ofPropertyValuesHolder(
                    btn,
                    PropertyValuesHolder.ofKeyframe(
                        View.ROTATION,
                        *keyframes(
                            0f to 0f, 0.05f to -14f, 0.10f to 11f, 0.15f to -7f,
                            0.20f to 3f, 0.25f to 0f, 1f to 0f
                        )
                    )
                ).apply {
                    duration = 3640L
                    startDelay = tBotones + 1170L
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }.also { loopAnimators.add(it) }
            }
        }
    }

    // ================== HELPERS DE "GAME FEEL" ==================

    private fun dp(valor: Float): Float = valor * resources.displayMetrics.density

    private fun keyframes(vararg pares: Pair<Float, Float>): Array<Keyframe> =
        pares.map { (fraccion, valor) -> Keyframe.ofFloat(fraccion, valor) }.toTypedArray()

    /** Ejecuta [accion] solo si la animación terminó de forma natural y la pantalla sigue viva. */
    private fun <T : Animator> T.alTerminar(accion: () -> Unit): T {
        addListener(object : AnimatorListenerAdapter() {
            private var cancelled = false
            override fun onAnimationCancel(animation: Animator) {
                cancelled = true
            }

            override fun onAnimationEnd(animation: Animator) {
                if (!cancelled && !isFinishing && !isDestroyed) accion()
            }
        })
        return this
    }

    private fun cancelarAnimadores(lista: MutableList<Animator>) {
        lista.toList().forEach { it.cancel() }
        lista.clear()
    }

    private fun vibrarSuave(view: View) {
        if (isFinishing || isDestroyed || !PrefsHelper.isEfectosActivos(this)) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** Fondo con zoom-out de entrada; en victoria queda "respirando" (Ken Burns lento). */
    private fun animarFondo(ivFondo: ImageView, esVictoria: Boolean) {
        ivFondo.alpha = 0f
        ivFondo.scaleX = 1.15f
        ivFondo.scaleY = 1.15f
        ObjectAnimator.ofPropertyValuesHolder(
            ivFondo,
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1.15f, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.15f, 1f)
        ).apply {
            duration = 1430L
            interpolator = DecelerateInterpolator(2f)
            if (esVictoria) {
                alTerminar {
                    ObjectAnimator.ofPropertyValuesHolder(
                        ivFondo,
                        PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.05f),
                        PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.05f)
                    ).apply {
                        duration = 9100L
                        repeatCount = ValueAnimator.INFINITE
                        repeatMode = ValueAnimator.REVERSE
                        interpolator = AccelerateDecelerateInterpolator()
                        start()
                    }.also { loopAnimators.add(it) }
                }
            }
            start()
        }.also { introAnimators.add(it) }
    }

    private fun animarFlash(vFlash: View, color: Int, valoresAlpha: FloatArray, durationMs: Long) {
        vFlash.setBackgroundColor(color)
        ObjectAnimator.ofFloat(vFlash, View.ALPHA, *valoresAlpha).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            start()
        }.also { introAnimators.add(it) }
    }

    /** Screen shake amortiguado (sacudida de cámara) sobre el contenido. */
    private fun sacudirPantalla(contenido: View) {
        val a = dp(14f)
        ObjectAnimator.ofFloat(
            contenido, View.TRANSLATION_X,
            0f, -a, a * 0.85f, -a * 0.6f, a * 0.4f, -a * 0.2f, 0f
        ).apply {
            duration = 600L
            interpolator = DecelerateInterpolator()
            start()
        }.also { introAnimators.add(it) }
    }

    /**
     * Victoria: Meowl cae desde arriba con overshoot y queda flotando (bob idle).
     * Derrota: cae pesado con rebote y queda balanceándose, cabizbajo.
     */
    private fun animarMeowl(ivMeowl: ImageView, esVictoria: Boolean) {
        val caida = if (esVictoria) dp(120f) else dp(90f)
        ivMeowl.alpha = 0f
        ivMeowl.translationY = -caida

        val fade = ObjectAnimator.ofFloat(ivMeowl, View.ALPHA, 0f, 1f).apply { duration = 260L }
        val entrada = if (esVictoria) {
            ivMeowl.scaleX = 0.4f
            ivMeowl.scaleY = 0.4f
            ObjectAnimator.ofPropertyValuesHolder(
                ivMeowl,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -caida, 0f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 0.4f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.4f, 1f)
            ).apply {
                duration = 730L
                interpolator = OvershootInterpolator(1.8f)
            }
        } else {
            ivMeowl.rotation = -14f
            ObjectAnimator.ofPropertyValuesHolder(
                ivMeowl,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -caida, 0f),
                PropertyValuesHolder.ofFloat(View.ROTATION, -14f, 0f)
            ).apply {
                duration = 940L
                interpolator = BounceInterpolator()
            }
        }

        AnimatorSet().apply {
            playTogether(fade, entrada)
            alTerminar {
                val idle = if (esVictoria) {
                    ObjectAnimator.ofFloat(ivMeowl, View.TRANSLATION_Y, 0f, -dp(6f)).apply {
                        duration = 1690L
                    }
                } else {
                    ivMeowl.pivotX = ivMeowl.width / 2f
                    ivMeowl.pivotY = ivMeowl.height.toFloat()
                    ObjectAnimator.ofFloat(ivMeowl, View.ROTATION, -4f, 4f).apply {
                        duration = 3120L
                    }
                }
                idle.apply {
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    interpolator = AccelerateDecelerateInterpolator()
                    start()
                }.also { loopAnimators.add(it) }
            }
            start()
        }.also { introAnimators.add(it) }
    }

    /**
     * Victoria: "slam" (entra gigante y se asienta con overshoot), luego respira suave.
     * Derrota: se desploma desde arriba con aceleración (peso) → impacto.
     */
    private fun animarTitulo(tvEstado: TextView, esVictoria: Boolean, delayMs: Long, alImpactar: () -> Unit) {
        tvEstado.alpha = 0f
        val entrada = if (esVictoria) {
            tvEstado.scaleX = 2.2f
            tvEstado.scaleY = 2.2f
            ObjectAnimator.ofPropertyValuesHolder(
                tvEstado,
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 2.2f, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 2.2f, 1f)
            ).apply {
                duration = 600L
                interpolator = OvershootInterpolator(1.4f)
            }
        } else {
            tvEstado.translationY = -dp(48f)
            ObjectAnimator.ofPropertyValuesHolder(
                tvEstado,
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -dp(48f), 0f)
            ).apply {
                duration = 470L
                interpolator = AccelerateInterpolator(1.6f)
            }
        }

        entrada.apply {
            startDelay = delayMs
            alTerminar {
                alImpactar()
                if (esVictoria) {
                    ObjectAnimator.ofPropertyValuesHolder(
                        tvEstado,
                        PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.04f),
                        PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.04f)
                    ).apply {
                        duration = 1950L
                        startDelay = 780L
                        repeatCount = ValueAnimator.INFINITE
                        repeatMode = ValueAnimator.REVERSE
                        interpolator = AccelerateDecelerateInterpolator()
                        start()
                    }.also { loopAnimators.add(it) }
                }
            }
            start()
        }.also { introAnimators.add(it) }
    }

    private fun mostrarInsigniaNuevoRecord(delayMs: Long = 0L) {
        if (nuevoRecordMostrado || isFinishing || isDestroyed) return
        nuevoRecordMostrado = true
        val tvNuevoRecord = findViewById<TextView>(R.id.tvNuevoRecord) ?: return
        newRecordAnimator?.cancel()
        newRecordAnimator = null
        cancelarAnimacionVista(tvNuevoRecord)
        tvNuevoRecord.visibility = View.VISIBLE
        if (!PrefsHelper.isEfectosActivos(this)) {
            tvNuevoRecord.alpha = 1f
            tvNuevoRecord.scaleX = 1f
            tvNuevoRecord.scaleY = 1f
            return
        }
        tvNuevoRecord.alpha = 0f
        tvNuevoRecord.scaleX = 0.6f
        tvNuevoRecord.scaleY = 0.6f

        val alphaAnim = ObjectAnimator.ofFloat(tvNuevoRecord, View.ALPHA, 0f, 1f).apply {
            duration = 210L
            interpolator = DecelerateInterpolator()
        }
        val overshoot = OvershootInterpolator(2.2f)
        val scaleXAnim = ObjectAnimator.ofFloat(tvNuevoRecord, View.SCALE_X, 0.6f, 1f).apply {
            duration = 550L
            interpolator = overshoot
        }
        val scaleYAnim = ObjectAnimator.ofFloat(tvNuevoRecord, View.SCALE_Y, 0.6f, 1f).apply {
            duration = 550L
            interpolator = overshoot
        }
        newRecordAnimator = AnimatorSet().apply {
            playTogether(alphaAnim, scaleXAnim, scaleYAnim)
            startDelay = delayMs
            start()
        }
    }

    private fun iniciarPulsoSiguienteNivel(startDelayMs: Long = 840L) {
        if (!shouldPulseNextButton || isFinishing || isDestroyed) return
        val btnSiguiente = findViewById<MaterialButton>(R.id.btnSiguienteNivel) ?: return
        if (!PrefsHelper.isEfectosActivos(this)) {
            detenerPulsoSiguienteNivel()
            return
        }
        if (nextBtnPulseAnimator != null) return

        val scaleX = ObjectAnimator.ofFloat(btnSiguiente, View.SCALE_X, 1f, 1.07f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val scaleY = ObjectAnimator.ofFloat(btnSiguiente, View.SCALE_Y, 1f, 1.07f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        nextBtnPulseAnimator = AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 980L
            startDelay = startDelayMs
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun detenerPulsoSiguienteNivel() {
        nextBtnPulseAnimator?.cancel()
        nextBtnPulseAnimator = null
        nextBtnTouchAnimator?.cancel()
        nextBtnTouchAnimator = null
        findViewById<MaterialButton>(R.id.btnSiguienteNivel)?.let {
            it.scaleX = 1f
            it.scaleY = 1f
        }
    }

    private fun completarAnimacionesParaCaptura(puntaje: Int) {
        if (scoreAnimator?.isRunning == true) {
            scoreAnimator?.end()
        } else {
            scoreAnimator?.cancel()
        }
        scoreAnimator = null

        coinsAnimator?.cancel()
        coinsAnimator = null
        xpAnimator?.cancel()
        xpAnimator = null
        newRecordAnimator?.cancel()
        newRecordAnimator = null

        starAnimators.forEach { it.cancel() }
        starAnimators.clear()

        detenerPulsoSiguienteNivel()
        findViewById<ConfettiOverlayView>(R.id.confettiOverlay)?.stopAndClear()

        // Congela la escena en su "pose final" para que la captura salga limpia
        cancelarAnimadores(introAnimators)
        cancelarAnimadores(loopAnimators)
        findViewById<View>(R.id.vFlashOverlay)?.alpha = 0f
        findViewById<View>(R.id.contenidoGameOver)?.translationX = 0f
        listOfNotNull(
            findViewById<View>(R.id.ivFondoGameOver),
            findViewById<View>(R.id.ivMeowlResultado),
            findViewById<View>(R.id.tvEstadoPartida)
        ).forEach { v ->
            v.alpha = 1f
            v.translationY = 0f
            v.rotation = 0f
            v.scaleX = 1f
            v.scaleY = 1f
        }
        findViewById<LinearLayout>(R.id.barraBotones)?.let { barra ->
            for (i in 0 until barra.childCount) {
                barra.getChildAt(i).apply {
                    scaleX = 1f
                    scaleY = 1f
                    rotation = 0f
                }
            }
        }

        animatedViews.forEach { view ->
            cancelarAnimacionVista(view)
            view.alpha = 1f
            view.translationY = 0f
            view.scaleX = 1f
            view.scaleY = 1f
        }

        findViewById<View>(R.id.tvEtiquetaPuntos)?.apply {
            cancelarAnimacionVista(this)
            alpha = 1f
            translationY = 0f
            scaleX = 1f
            scaleY = 1f
        }

        findViewById<TextView>(R.id.tvResultadoFinal)?.text = "$puntaje"
        findViewById<TextView>(R.id.tvMonedasGanadas)?.apply {
            cancelarAnimacionVista(this)
            text = "+$finalMonedas Monedas"
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }
        findViewById<TextView>(R.id.tvXpGanada)?.apply {
            cancelarAnimacionVista(this)
            text = "+$finalExp XP"
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
        }

        val estrellasViews = listOf(
            findViewById<ImageView>(R.id.ivEstrella1),
            findViewById<ImageView>(R.id.ivEstrella2),
            findViewById<ImageView>(R.id.ivEstrella3)
        )
        estrellasViews.forEachIndexed { index, starView ->
            starView?.let {
                cancelarAnimacionVista(it)
                it.setImageResource(
                    if (index < estrellasMostradas) R.drawable.ic_star_filled else R.drawable.ic_star_empty
                )
                it.alpha = 1f
                it.scaleX = 1f
                it.scaleY = 1f
                it.rotation = 0f
                it.translationY = 0f
            }
        }

        findViewById<TextView>(R.id.tvNuevoRecord)?.let { badge ->
            cancelarAnimacionVista(badge)
            if (nuevoRecordMostrado) {
                badge.visibility = View.VISIBLE
                badge.alpha = 1f
                badge.scaleX = 1f
                badge.scaleY = 1f
            }
        }
    }

    private fun mostrarAvisoOfflineUnaVez() {
        if (avisoOfflineMostrado || isFinishing || isDestroyed) return
        avisoOfflineMostrado = true
        Toast.makeText(
            this,
            "Modo sin conexión: progreso guardado localmente",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun guardarProgreso(
        puntaje: Int,
        monedas: Int,
        exp: Int,
        victoria: Boolean,
        estrellas: Int,
        nivelId: Int,
        modoJuego: String?
    ) {
        if (!PrefsHelper.hayConexionInternet(this)) {
            mostrarAvisoOfflineUnaVez()
        }

        val userId = try {
            auth.currentUser?.uid
        } catch (_: Throwable) {
            null
        } ?: return

        try {
            val docRef = db.collection("jugadores").document(userId)

            docRef.get()
                .addOnSuccessListener { doc ->
                    val updates = hashMapOf<String, Any>(
                        "monedas" to FieldValue.increment(monedas.toLong()),
                        "experiencia" to FieldValue.increment(exp.toLong())
                    )

                    val recordActual = doc.getLong("puntaje_maximo") ?: 0L
                    if (puntaje > recordActual) {
                        updates["puntaje_maximo"] = puntaje
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(this, "¡Nuevo Récord Personal!", Toast.LENGTH_SHORT).show()
                            mostrarInsigniaNuevoRecord()
                        }
                    }

                    if (modoJuego == ModoJuego.INFINITO.name) {
                        val recordInfinitoActual = doc.getLong("recordInfinito") ?: 0L
                        if (puntaje > recordInfinitoActual) {
                            updates["recordInfinito"] = puntaje
                            if (!isFinishing && !isDestroyed) {
                                mostrarInsigniaNuevoRecord()
                            }
                        }
                    }

                    if (victoria && estrellas > 0 && nivelId > 0 && modoJuego != ModoJuego.INFINITO.name) {
                        val estrellasMap = doc.get("estrellas_por_nivel") as? Map<*, *>
                        val estrellasNube = (estrellasMap?.get(nivelId.toString()) as? Number)?.toInt() ?: 0
                        if (estrellas > estrellasNube) {
                            updates["estrellas_por_nivel.$nivelId"] = estrellas
                        }
                    }

                    docRef.update(updates)
                        .addOnFailureListener {
                            if (!isFinishing && !isDestroyed) {
                                mostrarAvisoOfflineUnaVez()
                            }
                        }
                }
                .addOnFailureListener {
                    if (!isFinishing && !isDestroyed) {
                        mostrarAvisoOfflineUnaVez()
                    }
                }
        } catch (_: Throwable) {
            mostrarAvisoOfflineUnaVez()
        }
    }

    // --- FUNCIONES DE COMPARTIR RÉCORD (GDD 1.5) ---

    private fun compartirRécordProfesional(puntaje: Int) {
        completarAnimacionesParaCaptura(puntaje)
        val rootLayout = findViewById<View>(android.R.id.content)
        val ivLogoCompartir = findViewById<ImageView>(R.id.ivLogoCompartir)
        val barraBotones = findViewById<View>(R.id.barraBotones)

        ivLogoCompartir?.visibility = View.VISIBLE
        barraBotones?.visibility = View.INVISIBLE
        if (rootLayout.width > 0 && rootLayout.height > 0) {
            rootLayout.measure(
                View.MeasureSpec.makeMeasureSpec(rootLayout.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(rootLayout.height, View.MeasureSpec.EXACTLY)
            )
            rootLayout.layout(rootLayout.left, rootLayout.top, rootLayout.right, rootLayout.bottom)
        }
        val bitmap = capturarPantalla(rootLayout)
        ivLogoCompartir?.visibility = View.GONE
        barraBotones?.visibility = View.VISIBLE

        Thread {
            try {
                val cachePath = File(externalCacheDir, "images")
                cachePath.mkdirs()
                val file = File(cachePath, "record_moskiller.png")
                FileOutputStream(file).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }

                val contentUri: Uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_TEXT, "¡Mira mi récord de $puntaje puntos en Moskiller! 🦟💥 \nDesarrollado por Niklan Studios y Leslye Hernandez Jimenez.")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        startActivity(Intent.createChooser(shareIntent, "Presume tu récord"))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Error al compartir", Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                bitmap.recycle()
            }
        }.start()
    }

    private fun capturarPantalla(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        return bitmap
    }

    override fun onResume() {
        super.onResume()
        findViewById<ConfettiOverlayView>(R.id.confettiOverlay)?.resume()
        loopAnimators.forEach { it.resume() }
        if (shouldPulseNextButton && !isFinishing && !isDestroyed) {
            iniciarPulsoSiguienteNivel()
        }
    }

    override fun onPause() {
        findViewById<ConfettiOverlayView>(R.id.confettiOverlay)?.pause()
        loopAnimators.forEach { it.pause() }
        detenerPulsoSiguienteNivel()
        super.onPause()
    }

    override fun onDestroy() {
        scoreAnimator?.cancel()
        scoreAnimator = null
        coinsAnimator?.cancel()
        coinsAnimator = null
        xpAnimator?.cancel()
        xpAnimator = null
        newRecordAnimator?.cancel()
        newRecordAnimator = null
        detenerPulsoSiguienteNivel()
        starAnimators.forEach { it.cancel() }
        starAnimators.clear()
        cancelarAnimadores(introAnimators)
        cancelarAnimadores(loopAnimators)
        animatedViews.forEach { cancelarAnimacionVista(it) }
        animatedViews.clear()
        cancelarAnimacionVista(findViewById(R.id.tvEtiquetaPuntos))
        cancelarAnimacionVista(findViewById(R.id.tvNuevoRecord))
        cancelarAnimacionVista(findViewById(R.id.tvMonedasGanadas))
        cancelarAnimacionVista(findViewById(R.id.tvXpGanada))
        cancelarAnimacionVista(findViewById(R.id.ivEstrella1))
        cancelarAnimacionVista(findViewById(R.id.ivEstrella2))
        cancelarAnimacionVista(findViewById(R.id.ivEstrella3))

        val btnReiniciar = findViewById<View>(R.id.btnReiniciarJuego)
        val btnCompartir = findViewById<View>(R.id.btnCompartir)
        val btnHome = findViewById<View>(R.id.btnHomeGameOver)
        val btnSiguiente = findViewById<View>(R.id.btnSiguienteNivel)
        listOfNotNull(btnReiniciar, btnCompartir, btnHome, btnSiguiente).forEach { btn ->
            cancelarAnimacionVista(btn)
            AnimUtils.cancelarFeedbackTactil(btn)
        }
        btnSiguiente?.let { AnimUtils.cancelarShake(it) }

        findViewById<ConfettiOverlayView>(R.id.confettiOverlay)?.stopAndClear()
        super.onDestroy()
    }
}

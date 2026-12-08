package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions

class HomeActivity : AppCompatActivity() {

    private enum class HomeTab { TIENDA, MAPA, COMPETITIVO }

    private data class NodoNivelUI(
        val nivelId: Int,
        val estacion: LinearLayout,
        val boton: ImageButton,
        val starsRow: LinearLayout
    )

    private data class SkinCardHolder(
        val card: MaterialCardView,
        val ivPreview: ImageView,
        val tvNombre: TextView,
        val tvDesc: TextView,
        val tvRareza: TextView,
        val btnAccion: MaterialButton
    )

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var soundManager: SoundManager
    private var perfilListener: ListenerRegistration? = null
    private var avisoOfflineMostrado = false
    private var lastLeaderboardFetchMs: Long = 0L
    private val skinCardHolders = mutableMapOf<String, SkinCardHolder>()

    // Estado del jugador sincronizado
    private var monedasActuales: Long = 0L
    private var recordInfinitoActual: Long = 0L
    private var stockRaid: Long = 3L
    private var stockMatamoscas: Long = 1L
    private var aliasActual: String = ""
    private var skinMeowlEquipada: String = PrefsHelper.SKIN_MEOWL_CLASICO
    private val skinsMeowlDesbloqueadas = mutableSetOf(PrefsHelper.SKIN_MEOWL_CLASICO)
    private val estrellasPorNivel = mutableMapOf<Int, Int>()
    private val estrellasPreviasPorNivel = mutableMapOf<Int, Int>()
    private val paseReclamados = mutableSetOf<String>()

    // Estado de navegación y mapa
    private var isActivityResumed = false
    private var tabActual: HomeTab = HomeTab.MAPA
    private var mapaScrolleadoInicial = false
    private var meowlPosicionado = false
    private var animandoMeowl = false
    private var animandoDesbloqueoNivel6 = false
    private var meowlIdleAnimator: ObjectAnimator? = null
    private var meowlWalkAnimator: AnimatorSet? = null
    private var meowlMoveAnimator: AnimatorSet? = null
    private var nodoActivoPulseAnimator: AnimatorSet? = null
    private var nodoActivoPulseId: Int = -1
    private var cofreBounceAnimator: AnimatorSet? = null
    private var monedasPulseAnimator: AnimatorSet? = null
    private val activeSkinAnimators = mutableMapOf<View, AnimatorSet>()

    // Vistas barra superior y pestañas
    private lateinit var ivAvatar: ImageView
    private lateinit var tvAliasHeader: TextView
    private lateinit var tvNivelUsuario: TextView
    private lateinit var tvHomeMonedas: TextView
    private lateinit var pbXpHeader: ProgressBar

    private lateinit var tabTienda: View
    private lateinit var tabMapa: View
    private lateinit var tabCompetitivo: View

    private lateinit var navTienda: LinearLayout
    private lateinit var navMapa: LinearLayout
    private lateinit var navCompetitivo: LinearLayout
    private lateinit var ivNavTienda: ImageView
    private lateinit var ivNavMapa: ImageView
    private lateinit var ivNavCompetitivo: ImageView
    private lateinit var tvNavTienda: TextView
    private lateinit var tvNavMapa: TextView
    private lateinit var tvNavCompetitivo: TextView

    // Vistas Pestaña MAPA
    private lateinit var scrollMapa: ScrollView
    private lateinit var mapaCanvas: View
    private lateinit var ivMeowlMapa: ImageView
    private lateinit var ivNivel6Cubierta: ImageView
    private lateinit var ivCofrePase: ImageView
    private lateinit var tvPaseEstrellas: TextView
    private lateinit var nodosMapa: List<NodoNivelUI>

    // Vistas Pestaña COMPETITIVO
    private lateinit var tvRecordInfinito: TextView
    private lateinit var tilNombreJugador: TextInputLayout
    private lateinit var etNombreJugador: TextInputEditText
    private lateinit var rvTopJugadores: RecyclerView
    private lateinit var pbLeaderboard: MetalLoadingBarView
    private lateinit var tvEmptyLeaderboard: TextView
    private lateinit var leaderboardAdapter: LeaderboardAdapter

    // Vistas Pestaña TIENDA
    private lateinit var tvStockRaid: TextView
    private lateinit var tvStockMatamoscas: TextView
    private lateinit var layoutSkinsContainer: LinearLayout
    private var tvSkinsTitulo: TextView? = null

    private val catalogoSkinsMeowl = MeowlSkins.CATALOGO

    private val hitosPaseMensual = listOf(
        RecompensaPaseInfo("tier_3", 3, 50L, "Cofre de Bronce"),
        RecompensaPaseInfo("tier_6", 6, 100L, "Cofre de Plata"),
        RecompensaPaseInfo("tier_12", 12, 200L, "Cofre de Oro"),
        RecompensaPaseInfo("tier_18", 18, 500L, "Cofre Legendario")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        soundManager = SoundManager.getInstance(this)

        cargarProgresoLocal()
        enlazarVistas()
        aplicarDatosLocalesIniciales()
        configurarBarraSuperior()
        configurarNavegacionInferior()
        configurarMapa()
        configurarCompetitivo()
        configurarTienda()

        seleccionarTab(HomeTab.MAPA)
    }

    override fun onStart() {
        super.onStart()
        cargarDatosPerfil()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        isActivityResumed = true
        sincronizarEstrellasLocales()
        actualizarVisualesMapa()
        actualizarSkinsMeowlUI()

        val animarDesdeExtra = intent.getBooleanExtra(GameOverActivity.EXTRA_ANIMAR_AVANCE, false)
        val nivelCompletadoExtra = intent.getIntExtra(GameOverActivity.EXTRA_NIVEL_COMPLETADO, -1)
        val animacionPrefs = PrefsHelper.consumirAnimacionMeowl(this)

        val animacionPendiente: Pair<Int, Int>? = when {
            animarDesdeExtra -> {
                intent.removeExtra(GameOverActivity.EXTRA_ANIMAR_AVANCE)
                intent.removeExtra(GameOverActivity.EXTRA_NIVEL_COMPLETADO)
                val maxNivel = RepositorioNiveles.niveles.maxOf { it.id }
                when {
                    animacionPrefs != null -> animacionPrefs
                    nivelCompletadoExtra in 1 until maxNivel -> Pair(nivelCompletadoExtra, nivelCompletadoExtra + 1)
                    else -> null
                }
            }
            animacionPrefs != null -> animacionPrefs
            else -> null
        }

        if (animacionPendiente != null) {
            seleccionarTab(HomeTab.MAPA)
            mapaCanvas.post {
                if (isFinishing || isDestroyed) return@post
                animarMeowlEntreNiveles(animacionPendiente.first, animacionPendiente.second)
            }
        } else {
            if (meowlPosicionado) {
                mapaCanvas.post {
                    if (isFinishing || isDestroyed) return@post
                    posicionarMeowlEnNivel(obtenerUltimoNivelDesbloqueado(), animar = false)
                }
            }
            iniciarMeowlIdle()
            actualizarPulsoNodoActivo()
        }

        if (tabActual == HomeTab.COMPETITIVO) {
            cargarTopJugadores()
        }
    }

    override fun onPause() {
        isActivityResumed = false
        super.onPause()
        detenerMeowlIdle(cancelar = false)
        detenerPulsoNodoActivo(cancelar = false)
        detenerAnimacionCofrePase(cancelar = false)
        meowlWalkAnimator?.cancel()
        meowlWalkAnimator = null
        meowlMoveAnimator?.cancel()
        meowlMoveAnimator = null
        monedasPulseAnimator?.cancel()
        monedasPulseAnimator = null
        tvHomeMonedas.scaleX = 1f
        tvHomeMonedas.scaleY = 1f
        activeSkinAnimators.values.toList().forEach { it.cancel() }
        activeSkinAnimators.clear()
        ivNivel6Cubierta.animate().setListener(null)
        ivNivel6Cubierta.animate().cancel()
        animandoDesbloqueoNivel6 = false
        tvStockRaid.animate().setListener(null)
        tvStockRaid.animate().cancel()
        tvStockRaid.scaleX = 1f
        tvStockRaid.scaleY = 1f
        tvStockMatamoscas.animate().setListener(null)
        tvStockMatamoscas.animate().cancel()
        tvStockMatamoscas.scaleX = 1f
        tvStockMatamoscas.scaleY = 1f
    }

    override fun onStop() {
        super.onStop()
        perfilListener?.remove()
        perfilListener = null
    }

    override fun onDestroy() {
        detenerMeowlIdle(cancelar = true)
        detenerPulsoNodoActivo(cancelar = true)
        detenerAnimacionCofrePase(cancelar = true)
        meowlWalkAnimator?.cancel()
        meowlWalkAnimator = null
        meowlMoveAnimator?.cancel()
        meowlMoveAnimator = null
        ivMeowlMapa.animate().cancel()
        monedasPulseAnimator?.cancel()
        monedasPulseAnimator = null
        ivNivel6Cubierta.animate().setListener(null)
        ivNivel6Cubierta.animate().cancel()
        AnimUtils.cancelarShake(ivNivel6Cubierta)
        ivAvatar.animate().cancel()
        tvStockRaid.animate().setListener(null)
        tvStockRaid.animate().cancel()
        tvStockMatamoscas.animate().setListener(null)
        tvStockMatamoscas.animate().cancel()
        AnimUtils.cancelarShake(tvHomeMonedas)
        AnimUtils.cancelarShake(tilNombreJugador)
        for (holder in skinCardHolders.values) {
            holder.ivPreview.animate().cancel()
            holder.btnAccion.animate().cancel()
            AnimUtils.cancelarFeedbackTactil(holder.btnAccion)
            AnimUtils.cancelarShake(holder.btnAccion)
        }
        activeSkinAnimators.values.toList().forEach { it.cancel() }
        activeSkinAnimators.clear()
        for (nodo in nodosMapa) {
            AnimUtils.cancelarFeedbackTactil(nodo.boton)
            AnimUtils.cancelarShake(nodo.boton)
            for (i in 0 until nodo.starsRow.childCount) {
                nodo.starsRow.getChildAt(i)?.animate()?.cancel()
            }
        }
        findViewById<View>(R.id.btnSettings)?.let { AnimUtils.cancelarFeedbackTactil(it) }
        findViewById<View>(R.id.btnLogout)?.let { AnimUtils.cancelarFeedbackTactil(it) }
        findViewById<View>(R.id.btnPaseMensual)?.let { AnimUtils.cancelarFeedbackTactil(it) }
        findViewById<View>(R.id.btnJugarInfinito)?.let { AnimUtils.cancelarFeedbackTactil(it) }
        findViewById<View>(R.id.btnGuardarNombre)?.let { AnimUtils.cancelarFeedbackTactil(it) }
        findViewById<View>(R.id.btnRefrescarTop)?.let { AnimUtils.cancelarFeedbackTactil(it) }
        findViewById<View>(R.id.btnComprarRaid)?.let {
            AnimUtils.cancelarFeedbackTactil(it)
            AnimUtils.cancelarShake(it)
        }
        findViewById<View>(R.id.btnComprarMatamoscas)?.let {
            AnimUtils.cancelarFeedbackTactil(it)
            AnimUtils.cancelarShake(it)
        }
        tabTienda.animate().cancel()
        tabMapa.animate().cancel()
        tabCompetitivo.animate().cancel()
        ivNavTienda.animate().cancel()
        ivNavMapa.animate().cancel()
        ivNavCompetitivo.animate().cancel()
        for (i in 0 until rvTopJugadores.childCount) {
            rvTopJugadores.getChildAt(i)?.animate()?.cancel()
        }
        super.onDestroy()
    }

    private fun cargarProgresoLocal() {
        sincronizarEstrellasLocales()
        estrellasPreviasPorNivel.clear()
        estrellasPreviasPorNivel.putAll(estrellasPorNivel)
        paseReclamados.addAll(PrefsHelper.obtenerRecompensasPaseReclamadas(this))
        aliasActual = PrefsHelper.getNombreJugador(this)
        skinMeowlEquipada = PrefsHelper.getSkinMeowlEquipada(this)
        skinsMeowlDesbloqueadas.addAll(PrefsHelper.getSkinsMeowlDesbloqueadas(this))
        monedasActuales = PrefsHelper.getMonedasLocal(this)
        recordInfinitoActual = PrefsHelper.getRecordInfinitoLocal(this)
        stockRaid = PrefsHelper.getStockHerramientaLocal(this, "raid").toLong()
        stockMatamoscas = PrefsHelper.getStockHerramientaLocal(this, "matamoscas").toLong()
    }

    private fun aplicarDatosLocalesIniciales() {
        val expLocal = PrefsHelper.getExpLocal(this)
        tvNivelUsuario.text = "Nivel: 1 (Exp: $expLocal/100)"
        pbXpHeader.progress = expLocal.coerceIn(0L, 100L).toInt()
        tvHomeMonedas.text = "$monedasActuales"
        tvRecordInfinito.text = "Récord Personal: $recordInfinitoActual pts"
        tvStockRaid.text = "En inventario: $stockRaid"
        tvStockMatamoscas.text = "En inventario: $stockMatamoscas"
    }

    private fun mostrarAvisoOfflineUnaVez() {
        if (avisoOfflineMostrado || isFinishing || isDestroyed) return
        avisoOfflineMostrado = true
        Toast.makeText(this, "Modo sin conexión: progreso guardado localmente", Toast.LENGTH_LONG).show()
    }

    private fun sincronizarEstrellasLocales() {
        for (nivel in RepositorioNiveles.niveles) {
            val local = PrefsHelper.obtenerEstrellasNivel(this, nivel.id)
            val actual = estrellasPorNivel[nivel.id] ?: 0
            estrellasPorNivel[nivel.id] = maxOf(local, actual)
        }
    }

    private fun enlazarVistas() {
        ivAvatar = findViewById(R.id.ivAvatar)
        tvAliasHeader = findViewById(R.id.tvAliasHeader)
        tvNivelUsuario = findViewById(R.id.tvNivelUsuario)
        tvHomeMonedas = findViewById(R.id.tvHomeMonedas)
        pbXpHeader = findViewById(R.id.pbXpHeader)

        tabTienda = findViewById(R.id.tabTienda)
        tabMapa = findViewById(R.id.tabMapa)
        tabCompetitivo = findViewById(R.id.tabCompetitivo)

        navTienda = findViewById(R.id.navTienda)
        navMapa = findViewById(R.id.navMapa)
        navCompetitivo = findViewById(R.id.navCompetitivo)

        ivNavTienda = findViewById(R.id.ivNavTienda)
        ivNavMapa = findViewById(R.id.ivNavMapa)
        ivNavCompetitivo = findViewById(R.id.ivNavCompetitivo)
        tvNavTienda = findViewById(R.id.tvNavTienda)
        tvNavMapa = findViewById(R.id.tvNavMapa)
        tvNavCompetitivo = findViewById(R.id.tvNavCompetitivo)

        // Mapa
        scrollMapa = findViewById(R.id.scrollMapa)
        mapaCanvas = findViewById(R.id.mapaCanvas)
        ivMeowlMapa = findViewById(R.id.ivMeowlMapa)
        ivNivel6Cubierta = findViewById(R.id.ivNivel6Cubierta)
        ivCofrePase = findViewById(R.id.ivCofrePase)
        tvPaseEstrellas = findViewById(R.id.tvPaseEstrellas)

        nodosMapa = listOf(
            NodoNivelUI(1, findViewById(R.id.estacionNivel1), findViewById(R.id.btnNivel1), findViewById(R.id.starsNivel1)),
            NodoNivelUI(2, findViewById(R.id.estacionNivel2), findViewById(R.id.btnNivel2), findViewById(R.id.starsNivel2)),
            NodoNivelUI(3, findViewById(R.id.estacionNivel3), findViewById(R.id.btnNivel3), findViewById(R.id.starsNivel3)),
            NodoNivelUI(4, findViewById(R.id.estacionNivel4), findViewById(R.id.btnNivel4), findViewById(R.id.starsNivel4)),
            NodoNivelUI(5, findViewById(R.id.estacionNivel5), findViewById(R.id.btnNivel5), findViewById(R.id.starsNivel5)),
            NodoNivelUI(6, findViewById(R.id.estacionNivel6), findViewById(R.id.btnNivel6), findViewById(R.id.starsNivel6))
        )

        // Competitivo
        tvRecordInfinito = findViewById(R.id.tvRecordInfinito)
        tilNombreJugador = findViewById(R.id.tilNombreJugador)
        etNombreJugador = findViewById(R.id.etNombreJugador)
        rvTopJugadores = findViewById(R.id.rvTopJugadores)
        pbLeaderboard = findViewById(R.id.pbLeaderboard)
        tvEmptyLeaderboard = findViewById(R.id.tvEmptyLeaderboard)

        // Tienda
        tvStockRaid = findViewById(R.id.tvStockRaid)
        tvStockMatamoscas = findViewById(R.id.tvStockMatamoscas)
        layoutSkinsContainer = findViewById(R.id.layoutSkinsContainer)
        tvSkinsTitulo = findViewById(R.id.tvSkinsTitulo)
    }

    private fun configurarBarraSuperior() {
        actualizarAvatarYSkin()

        ContextCompat.getDrawable(this, R.drawable.ic_coin)?.mutate()?.let { coinDrawable ->
            val sizePx = dpToPx(16)
            coinDrawable.setBounds(0, 0, sizePx, sizePx)
            androidx.core.graphics.drawable.DrawableCompat.setTint(
                coinDrawable,
                ContextCompat.getColor(this, R.color.mil_metal_dark)
            )
            tvHomeMonedas.setCompoundDrawablesRelative(coinDrawable, null, null, null)
        }

        ContextCompat.getDrawable(this, R.drawable.ic_xp)?.mutate()?.let { xpDrawable ->
            val sizePx = dpToPx(14)
            xpDrawable.setBounds(0, 0, sizePx, sizePx)
            tvNivelUsuario.setCompoundDrawablesRelative(xpDrawable, null, null, null)
        }

        // Pastilla de monedas: acceso directo a la Tienda
        findViewById<View>(R.id.layoutMonedasPill).setOnClickListener {
            seleccionarTab(HomeTab.TIENDA)
        }

        val btnSettings = findViewById<ImageButton>(R.id.btnSettings)
        AnimUtils.aplicarFeedbackTactil(btnSettings)
        btnSettings.setOnClickListener {
            PrefsHelper.mostrarDialogoAjustes(
                context = this,
                onDismiss = {
                    if (tabActual == HomeTab.MAPA && isActivityResumed) {
                        iniciarMeowlIdle()
                        actualizarPulsoNodoActivo()
                        actualizarAnimacionCofrePase()
                    }
                },
                onLogoutRequested = { ejecutarCerrarSesion() }
            )
        }

        val btnLogout = findViewById<ImageButton>(R.id.btnLogout)
        AnimUtils.aplicarFeedbackTactil(btnLogout)
        btnLogout.setOnClickListener {
            DialogHelper.mostrarConfirmacion(
                context = this,
                titulo = "Cerrar sesión",
                mensaje = "¿Seguro que deseas cerrar sesión? Se desconectará tu cuenta actual y volverás al inicio.",
                textoConfirmar = "Sí, cerrar sesión",
                iconoRes = R.drawable.ic_logout,
                colorAcentoRes = R.color.jungle_terracotta,
                onConfirmar = { ejecutarCerrarSesion() }
            )
        }
    }

    private fun ejecutarCerrarSesion() {
        try {
            auth.signOut()
        } catch (_: Throwable) {}
        startActivity(Intent(this, MainActivity::class.java))
        AnimUtils.aplicarTransicionPantalla(this)
        finish()
        Toast.makeText(this, "Sesión cerrada", Toast.LENGTH_SHORT).show()
    }

    // --- 1. NAVEGACIÓN INFERIOR ESTILO CLASH ROYALE ---
    private fun configurarNavegacionInferior() {
        navTienda.setOnClickListener { seleccionarTab(HomeTab.TIENDA) }
        navMapa.setOnClickListener { seleccionarTab(HomeTab.MAPA) }
        navCompetitivo.setOnClickListener {
            seleccionarTab(HomeTab.COMPETITIVO)
            cargarTopJugadores()
        }
    }

    private fun seleccionarTab(tab: HomeTab) {
        val cambioDeTab = tabActual != tab
        tabActual = tab

        tabTienda.animate().cancel()
        tabMapa.animate().cancel()
        tabCompetitivo.animate().cancel()

        tabTienda.visibility = if (tab == HomeTab.TIENDA) View.VISIBLE else View.GONE
        tabMapa.visibility = if (tab == HomeTab.MAPA) View.VISIBLE else View.GONE
        tabCompetitivo.visibility = if (tab == HomeTab.COMPETITIVO) View.VISIBLE else View.GONE

        val vistaActiva = when (tab) {
            HomeTab.TIENDA -> tabTienda
            HomeTab.MAPA -> tabMapa
            HomeTab.COMPETITIVO -> tabCompetitivo
        }

        if (cambioDeTab && PrefsHelper.isEfectosActivos(this)) {
            vistaActiva.alpha = 0f
            vistaActiva.translationY = dpToPx(10).toFloat()
            vistaActiva.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator(2.0f))
                .start()
        } else {
            vistaActiva.alpha = 1f
            vistaActiva.translationY = 0f
        }

        estilizarBotonNav(navTienda, ivNavTienda, tvNavTienda, tab == HomeTab.TIENDA)
        estilizarBotonNav(navMapa, ivNavMapa, tvNavMapa, tab == HomeTab.MAPA)
        estilizarBotonNav(navCompetitivo, ivNavCompetitivo, tvNavCompetitivo, tab == HomeTab.COMPETITIVO)

        if (tab != HomeTab.MAPA) {
            detenerMeowlIdle(cancelar = false)
            detenerPulsoNodoActivo(cancelar = false)
            detenerAnimacionCofrePase(cancelar = false)
        } else if (isActivityResumed) {
            iniciarMeowlIdle()
            actualizarPulsoNodoActivo()
            actualizarAnimacionCofrePase()
        }
    }

    private fun estilizarBotonNav(
        container: LinearLayout,
        icon: ImageView,
        label: TextView,
        activo: Boolean
    ) {
        val colorActivo = ContextCompat.getColor(this, R.color.mil_gold)
        val colorInactivo = ContextCompat.getColor(this, R.color.mil_text_muted)

        // El fondo bg_nav_tab es un selector: borde dorado brillante cuando está seleccionado
        container.isSelected = activo
        ImageViewCompat.setImageTintList(
            icon,
            android.content.res.ColorStateList.valueOf(if (activo) colorActivo else colorInactivo)
        )
        label.setTextColor(if (activo) colorActivo else colorInactivo)

        val target = if (activo) 1.12f else 1.0f
        if (icon.scaleX == target && icon.scaleY == target) {
            icon.animate().cancel()
            return
        }
        icon.animate().cancel()
        if (PrefsHelper.isEfectosActivos(this)) {
            val interpolator = if (activo) OvershootInterpolator(2.2f) else DecelerateInterpolator()
            icon.animate()
                .scaleX(target)
                .scaleY(target)
                .setDuration(230L)
                .setInterpolator(interpolator)
                .start()
        } else {
            icon.scaleX = target
            icon.scaleY = target
        }
    }

    // --- 2. PESTAÑA MAPA ---
    private fun configurarMapa() {
        for (nodo in nodosMapa) {
            val config = RepositorioNiveles.obtenerNivel(nodo.nivelId)
            AnimUtils.aplicarFeedbackTactil(nodo.boton)
            nodo.boton.setOnClickListener {
                if (estaNivelDesbloqueado(config.id)) {
                    mostrarPanelResumenNivel(config)
                } else {
                    AnimUtils.animarShakeError(nodo.boton)
                    val req = config.id - 1
                    Toast.makeText(
                        this,
                        "Completa el Nivel $req para desbloquear el Nivel ${config.id}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        ivNivel6Cubierta.setOnClickListener {
            AnimUtils.animarShakeError(ivNivel6Cubierta)
            Toast.makeText(
                this,
                "¡Nivel Especial oculto! Completa el Nivel 5 para despejar la selva.",
                Toast.LENGTH_SHORT
            ).show()
        }

        val btnPaseMensual = findViewById<MaterialCardView>(R.id.btnPaseMensual)
        AnimUtils.aplicarFeedbackTactil(btnPaseMensual)
        btnPaseMensual.setOnClickListener {
            mostrarDialogoPaseMensual()
        }

        actualizarVisualesMapa()

        // Iniciar scrolleado abajo en el Nivel 1 y posicionar a Meowl tras el primer layout
        mapaCanvas.post {
            if (isFinishing || isDestroyed) return@post
            if (!mapaScrolleadoInicial) {
                scrollMapa.fullScroll(View.FOCUS_DOWN)
                mapaScrolleadoInicial = true
            }
            if (!meowlPosicionado) {
                posicionarMeowlEnNivel(obtenerUltimoNivelDesbloqueado(), animar = false)
                meowlPosicionado = true
            }
        }
    }

    private fun estaNivelDesbloqueado(nivelId: Int): Boolean {
        if (nivelId <= 1) return true
        return (estrellasPorNivel[nivelId - 1] ?: 0) > 0
    }

    private fun obtenerUltimoNivelDesbloqueado(): Int {
        var ultimo = 1
        for (nivel in RepositorioNiveles.niveles) {
            if (estaNivelDesbloqueado(nivel.id)) {
                ultimo = nivel.id
            }
        }
        return ultimo
    }

    private fun actualizarVisualesMapa() {
        val totalEstrellas = estrellasPorNivel.values.sum()
        val maxEstrellas = RepositorioNiveles.niveles.size * 3
        tvPaseEstrellas.text = "★ $totalEstrellas/$maxEstrellas"

        for (nodo in nodosMapa) {
            val config = RepositorioNiveles.obtenerNivel(nodo.nivelId)
            val estrellas = estrellasPorNivel[config.id] ?: 0
            val estrellasPrevias = estrellasPreviasPorNivel[config.id] ?: 0
            val desbloqueado = estaNivelDesbloqueado(config.id)

            when {
                estrellas > 0 -> {
                    // Nivel completado: verde + ícono según modo + 1 a 3 estrellas doradas debajo
                    nodo.boton.setBackgroundResource(R.drawable.bg_node_completed)
                    val iconCompleted = when {
                        config.esEspecial -> R.drawable.ic_crown
                        config.modo == ModoJuego.ATAQUE -> R.drawable.ic_sword
                        else -> R.drawable.ic_shield
                    }
                    nodo.boton.setImageResource(iconCompleted)
                    nodo.boton.alpha = 1.0f
                    renderizarEstrellasNodo(nodo.starsRow, estrellas, estrellasPrevias)
                    estrellasPreviasPorNivel[config.id] = estrellas
                }
                desbloqueado -> {
                    // Nivel desbloqueado pendiente: Especial, Naranja ATAQUE o Carmesí DEFENSA
                    when {
                        config.esEspecial -> {
                            nodo.boton.setBackgroundResource(R.drawable.bg_node_special)
                            nodo.boton.setImageResource(R.drawable.ic_crown)
                        }
                        config.modo == ModoJuego.ATAQUE -> {
                            nodo.boton.setBackgroundResource(R.drawable.bg_node_attack)
                            nodo.boton.setImageResource(R.drawable.ic_sword)
                        }
                        else -> {
                            nodo.boton.setBackgroundResource(R.drawable.bg_node_defense)
                            nodo.boton.setImageResource(R.drawable.ic_shield)
                        }
                    }
                    nodo.boton.alpha = 1.0f
                    nodo.starsRow.visibility = View.INVISIBLE
                    estrellasPreviasPorNivel[config.id] = 0
                }
                else -> {
                    // Nivel bloqueado
                    nodo.boton.setBackgroundResource(R.drawable.bg_node_locked)
                    nodo.boton.setImageResource(R.drawable.ic_lock)
                    nodo.boton.alpha = 0.85f
                    nodo.starsRow.visibility = View.INVISIBLE
                    estrellasPreviasPorNivel[config.id] = 0
                }
            }

            val estadoDesc = when {
                estrellas > 0 -> "Completado con $estrellas estrellas"
                desbloqueado -> "Disponible"
                else -> "Bloqueado"
            }
            nodo.boton.contentDescription = "Nivel ${config.id}, modo ${config.modo.name}, $estadoDesc"
        }

        // Nivel 6 especial: parcialmente cubierto por arbusto/nube hasta pasar el nivel 5
        val nivel6Desbloqueado = estaNivelDesbloqueado(6)
        if (nivel6Desbloqueado) {
            if (ivNivel6Cubierta.visibility == View.VISIBLE && !animandoDesbloqueoNivel6) {
                if (PrefsHelper.isEfectosActivos(this)) {
                    animandoDesbloqueoNivel6 = true
                    ivNivel6Cubierta.isClickable = false
                    AnimUtils.cancelarShake(ivNivel6Cubierta)
                    ivNivel6Cubierta.animate().cancel()
                    ivNivel6Cubierta.animate()
                        .alpha(0f)
                        .scaleX(1.35f)
                        .scaleY(1.35f)
                        .translationY(-dpToPx(28).toFloat())
                        .setDuration(720L)
                        .setInterpolator(DecelerateInterpolator())
                        .withEndAction {
                            animandoDesbloqueoNivel6 = false
                            if (!isFinishing && !isDestroyed) {
                                ivNivel6Cubierta.visibility = View.GONE
                            }
                        }
                        .start()
                } else {
                    ivNivel6Cubierta.animate().cancel()
                    animandoDesbloqueoNivel6 = false
                    ivNivel6Cubierta.isClickable = false
                    ivNivel6Cubierta.alpha = 0f
                    ivNivel6Cubierta.scaleX = 1f
                    ivNivel6Cubierta.scaleY = 1f
                    ivNivel6Cubierta.translationY = -dpToPx(10).toFloat()
                    ivNivel6Cubierta.visibility = View.GONE
                }
            }
        } else {
            ivNivel6Cubierta.animate().cancel()
            animandoDesbloqueoNivel6 = false
            ivNivel6Cubierta.isClickable = true
            ivNivel6Cubierta.alpha = 0.94f
            ivNivel6Cubierta.scaleX = 1f
            ivNivel6Cubierta.scaleY = 1f
            ivNivel6Cubierta.translationY = -dpToPx(10).toFloat()
            ivNivel6Cubierta.visibility = View.VISIBLE
        }

        actualizarPulsoNodoActivo()
        actualizarAnimacionCofrePase()
    }

    private fun renderizarEstrellasNodo(starsRow: LinearLayout, estrellas: Int, estrellasPrevias: Int) {
        starsRow.visibility = View.VISIBLE
        if (starsRow.childCount == 0) {
            val sizePx = dpToPx(18)
            val marginPx = dpToPx(2)

            for (i in 1..3) {
                val star = ImageView(this).apply {
                    setImageResource(if (i <= estrellas) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                        marginStart = marginPx
                        marginEnd = marginPx
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                starsRow.addView(star)
            }
        }

        val efectosActivos = PrefsHelper.isEfectosActivos(this)
        val hayEstrellasNuevas = estrellas > estrellasPrevias
        for (i in 1..3) {
            val star = starsRow.getChildAt(i - 1) as? ImageView ?: continue
            val ganada = i <= estrellas
            star.setImageResource(if (ganada) R.drawable.ic_star_filled else R.drawable.ic_star_empty)

            if (efectosActivos && hayEstrellasNuevas && ganada && i > estrellasPrevias) {
                star.animate().setStartDelay(0L)
                star.animate().cancel()
                star.scaleX = 0f
                star.scaleY = 0f
                star.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(i * 140L)
                    .setDuration(340L)
                    .setInterpolator(OvershootInterpolator(2.2f))
                    .start()
            } else if (!efectosActivos) {
                star.animate().setStartDelay(0L)
                star.animate().cancel()
                star.scaleX = 1f
                star.scaleY = 1f
            }
        }
    }

    private fun actualizarPulsoNodoActivo() {
        val nivelActivoId = obtenerUltimoNivelDesbloqueado()
        for (nodo in nodosMapa) {
            if (nodo.nivelId != nivelActivoId) {
                nodo.estacion.scaleX = 1f
                nodo.estacion.scaleY = 1f
            }
        }
        if (!PrefsHelper.isEfectosActivos(this) || animandoMeowl || isFinishing || isDestroyed) {
            detenerPulsoNodoActivo(cancelar = true)
            return
        }
        if (!isActivityResumed || tabActual != HomeTab.MAPA) {
            detenerPulsoNodoActivo(cancelar = false)
            return
        }
        val existing = nodoActivoPulseAnimator
        if (existing != null && nodoActivoPulseId == nivelActivoId) {
            if (existing.isPaused) {
                existing.resume()
            } else if (!existing.isRunning) {
                existing.start()
            }
            return
        }
        detenerPulsoNodoActivo(cancelar = true)
        val estacionActiva = nodosMapa.find { it.nivelId == nivelActivoId }?.estacion ?: return
        nodoActivoPulseId = nivelActivoId
        val scaleX = ObjectAnimator.ofFloat(estacionActiva, View.SCALE_X, 1.0f, 1.05f, 1.0f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }
        val scaleY = ObjectAnimator.ofFloat(estacionActiva, View.SCALE_Y, 1.0f, 1.05f, 1.0f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }
        nodoActivoPulseAnimator = AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 1690L
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun detenerPulsoNodoActivo(cancelar: Boolean = false) {
        nodoActivoPulseAnimator?.let { anim ->
            if (cancelar) {
                anim.cancel()
                nodoActivoPulseAnimator = null
                nodoActivoPulseId = -1
            } else if (anim.isRunning) {
                anim.pause()
            }
        }
        for (nodo in nodosMapa) {
            nodo.estacion.scaleX = 1f
            nodo.estacion.scaleY = 1f
        }
    }

    private fun calcularPosicionMeowlParaNivel(nivelId: Int): Pair<Float, Float> {
        val nodo = nodosMapa.find { it.nivelId == nivelId } ?: nodosMapa.first()
        val meowlW = if (ivMeowlMapa.width > 0) ivMeowlMapa.width else dpToPx(54)
        val meowlH = if (ivMeowlMapa.height > 0) ivMeowlMapa.height else dpToPx(54)
        val estacion = nodo.estacion
        val canvasW = if (mapaCanvas.width > 0) mapaCanvas.width else resources.displayMetrics.widthPixels

        // Colocar a Meowl a la derecha si el nodo está en la mitad izquierda, o a la izquierda si está en la derecha
        val nodoCentroX = estacion.x + estacion.width / 2f
        val offsetX = if (nodoCentroX < canvasW / 2f) {
            estacion.x + estacion.width + dpToPx(4)
        } else {
            estacion.x - meowlW - dpToPx(4)
        }
        val clampedX = offsetX.coerceIn(dpToPx(6).toFloat(), (canvasW - meowlW - dpToPx(6)).toFloat())
        val targetY = (estacion.y + (nodo.boton.height / 2f) - (meowlH / 2f))
            .coerceAtLeast(dpToPx(8).toFloat())

        return Pair(clampedX, targetY)
    }

    private fun posicionarMeowlEnNivel(nivelId: Int, animar: Boolean) {
        val (targetX, targetY) = calcularPosicionMeowlParaNivel(nivelId)
        val debeAnimar = animar && PrefsHelper.isEfectosActivos(this)
        if (!debeAnimar) {
            meowlMoveAnimator?.cancel()
            meowlMoveAnimator = null
            ivMeowlMapa.translationX = targetX
            ivMeowlMapa.translationY = targetY
            ivMeowlMapa.scaleX = 1f
            ivMeowlMapa.scaleY = 1f
            return
        }

        val animX = ObjectAnimator.ofFloat(ivMeowlMapa, "translationX", ivMeowlMapa.translationX, targetX)
        val animY = ObjectAnimator.ofFloat(ivMeowlMapa, "translationY", ivMeowlMapa.translationY, targetY)
        val hopY = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleY", 1f, 1.18f, 0.92f, 1f)
        val hopX = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleX", 1f, 0.92f, 1.12f, 1f)

        meowlMoveAnimator?.cancel()
        meowlMoveAnimator = AnimatorSet().apply {
            playTogether(animX, animY, hopX, hopY)
            duration = 1100L
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun iniciarMeowlIdle() {
        if (!PrefsHelper.isEfectosActivos(this) || animandoMeowl || isFinishing || isDestroyed) {
            detenerMeowlIdle(cancelar = true)
            return
        }
        if (!isActivityResumed || tabActual != HomeTab.MAPA) {
            detenerMeowlIdle(cancelar = false)
            return
        }
        val existing = meowlIdleAnimator
        if (existing != null) {
            if (existing.isPaused) {
                existing.resume()
            } else if (!existing.isRunning) {
                existing.start()
            }
            return
        }
        meowlIdleAnimator = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleY", 1.0f, 1.05f).apply {
            duration = 1430L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun detenerMeowlIdle(cancelar: Boolean = false) {
        meowlIdleAnimator?.let { anim ->
            if (cancelar) {
                anim.cancel()
                meowlIdleAnimator = null
            } else if (anim.isRunning) {
                anim.pause()
            }
        }
        ivMeowlMapa.scaleX = 1.0f
        ivMeowlMapa.scaleY = 1.0f
    }

    private fun animarMeowlEntreNiveles(desdeNivel: Int, haciaNivel: Int) {
        meowlWalkAnimator?.cancel()
        meowlWalkAnimator = null
        detenerMeowlIdle(cancelar = true)
        detenerPulsoNodoActivo(cancelar = true)
        val (startX, startY) = calcularPosicionMeowlParaNivel(desdeNivel)
        val (endX, endY) = calcularPosicionMeowlParaNivel(haciaNivel)

        val scrollTargetY = (endY - dpToPx(180)).toInt().coerceAtLeast(0)
        meowlPosicionado = true

        if (!PrefsHelper.isEfectosActivos(this)) {
            animandoMeowl = false
            ivMeowlMapa.translationX = endX
            ivMeowlMapa.translationY = endY
            ivMeowlMapa.scaleX = 1f
            ivMeowlMapa.scaleY = 1f
            scrollMapa.scrollTo(0, scrollTargetY)
            Toast.makeText(
                this,
                "¡Nivel $haciaNivel desbloqueado! Toca el nodo cuando estés listo.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        ivMeowlMapa.translationX = startX
        ivMeowlMapa.translationY = startY

        // Hacer scroll suave para que el jugador vea a Meowl caminar al nuevo nodo
        scrollMapa.smoothScrollTo(0, scrollTargetY)

        val animX = ObjectAnimator.ofFloat(ivMeowlMapa, "translationX", startX, endX)
        val animY = ObjectAnimator.ofFloat(ivMeowlMapa, "translationY", startY, endY)
        val hopScaleY = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleY", 1f, 1.22f, 0.9f, 1.15f, 1f)
        val hopScaleX = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleX", 1f, 0.9f, 1.15f, 0.95f, 1f)

        animandoMeowl = true
        meowlWalkAnimator = AnimatorSet().apply {
            playTogether(animX, animY, hopScaleX, hopScaleY)
            duration = 1300L
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                    animandoMeowl = false
                    meowlWalkAnimator = null
                    ivMeowlMapa.scaleX = 1f
                    ivMeowlMapa.scaleY = 1f
                    if (isActivityResumed && !isFinishing && !isDestroyed) {
                        iniciarMeowlIdle()
                        actualizarPulsoNodoActivo()
                    }
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    animandoMeowl = false
                    meowlWalkAnimator = null
                    ivMeowlMapa.scaleX = 1f
                    ivMeowlMapa.scaleY = 1f
                    if (isActivityResumed && !isFinishing && !isDestroyed) {
                        iniciarMeowlIdle()
                        actualizarPulsoNodoActivo()
                    }
                }
            })
            start()
        }

        Toast.makeText(
            this,
            "¡Nivel $haciaNivel desbloqueado! Toca el nodo cuando estés listo.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun mostrarPanelResumenNivel(config: NivelConfig) {
        val estrellas = estrellasPorNivel[config.id] ?: 0
        MapaDialogsHelper.mostrarResumenNivel(
            context = this,
            config = config,
            estrellasActuales = estrellas
        ) {
            val intentJuego = Intent(this, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_NIVEL_ID, config.id)
                putExtra(GameActivity.EXTRA_MODO_JUEGO, config.modo.name)
            }
            startActivity(intentJuego)
            AnimUtils.aplicarTransicionPantalla(this)
        }
    }

    // --- PASE MENSUAL (COFRE DE RECOMPENSAS POR ESTRELLAS) ---
    private fun hayRecompensaPaseDisponible(): Boolean {
        val totalEstrellas = estrellasPorNivel.values.sum()
        return hitosPaseMensual.any { hito ->
            totalEstrellas >= hito.estrellasRequeridas && !paseReclamados.contains(hito.id)
        }
    }

    private fun actualizarAnimacionCofrePase() {
        if (!hayRecompensaPaseDisponible() || !PrefsHelper.isEfectosActivos(this) || isFinishing || isDestroyed) {
            detenerAnimacionCofrePase(cancelar = true)
            return
        }
        if (!isActivityResumed || tabActual != HomeTab.MAPA) {
            detenerAnimacionCofrePase(cancelar = false)
            return
        }
        val existing = cofreBounceAnimator
        if (existing != null) {
            if (existing.isPaused) {
                existing.resume()
            } else if (!existing.isRunning) {
                existing.start()
            }
            return
        }
        val scaleX = ObjectAnimator.ofFloat(
            ivCofrePase, View.SCALE_X,
            1f, 1.14f, 1.08f, 1.14f, 1f, 1f, 1f, 1f
        ).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }
        val scaleY = ObjectAnimator.ofFloat(
            ivCofrePase, View.SCALE_Y,
            1f, 1.14f, 1.08f, 1.14f, 1f, 1f, 1f, 1f
        ).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }
        val rot = ObjectAnimator.ofFloat(
            ivCofrePase, View.ROTATION,
            0f, -8f, 8f, -5f, 4f, 0f, 0f, 0f
        ).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
        }
        cofreBounceAnimator = AnimatorSet().apply {
            playTogether(scaleX, scaleY, rot)
            duration = 2600L
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun detenerAnimacionCofrePase(cancelar: Boolean = false) {
        cofreBounceAnimator?.let { anim ->
            if (cancelar) {
                anim.cancel()
                cofreBounceAnimator = null
            } else if (anim.isRunning) {
                anim.pause()
            }
        }
        ivCofrePase.scaleX = 1f
        ivCofrePase.scaleY = 1f
        ivCofrePase.rotation = 0f
    }

    private fun mostrarDialogoPaseMensual() {
        val totalEstrellas = estrellasPorNivel.values.sum()
        val maxEstrellas = RepositorioNiveles.niveles.size * 3
        MapaDialogsHelper.mostrarPaseMensual(
            context = this,
            totalEstrellas = totalEstrellas,
            maxEstrellas = maxEstrellas,
            hitos = hitosPaseMensual,
            reclamados = paseReclamados
        ) { hito ->
            reclamarRecompensaPase(hito)
            actualizarAnimacionCofrePase()
        }
    }

    private fun reclamarRecompensaPase(hito: RecompensaPaseInfo) {
        if (paseReclamados.contains(hito.id)) return
        paseReclamados.add(hito.id)
        PrefsHelper.marcarRecompensaPaseReclamada(this, hito.id)
        monedasActuales += hito.monedasRecompensa
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "$monedasActuales"
        animarPulsoMonedas()
        soundManager.playCoin()

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                val docRef = db.collection("jugadores").document(userId)
                // Transacción idempotente: si el hito ya está reclamado en la nube, no se suman monedas otra vez
                db.runTransaction { transaction ->
                    val snapshot = transaction.get(docRef)
                    val reclamadosNube = (snapshot.get("pase_reclamados") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    if (!reclamadosNube.contains(hito.id)) {
                        transaction.update(
                            docRef,
                            mapOf(
                                "monedas" to FieldValue.increment(hito.monedasRecompensa),
                                "pase_reclamados" to FieldValue.arrayUnion(hito.id)
                            )
                        )
                    }
                    null
                }.addOnFailureListener {
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    try {
                        docRef.set(
                            mapOf("pase_reclamados" to paseReclamados.toList()),
                            SetOptions.merge()
                        ).addOnFailureListener { mostrarAvisoOfflineUnaVez() }
                    } catch (_: Throwable) {
                        mostrarAvisoOfflineUnaVez()
                    }
                }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        } else {
            mostrarAvisoOfflineUnaVez()
        }

        Toast.makeText(
            this,
            "🎉 ¡Reclamaste +${hito.monedasRecompensa} monedas del ${hito.titulo}!",
            Toast.LENGTH_SHORT
        ).show()
    }

    // --- 3. PESTAÑA COMPETITIVO (MODO INFINITO, ALIAS Y TOP 10) ---
    private fun configurarCompetitivo() {
        val btnJugarInfinito = findViewById<MaterialButton>(R.id.btnJugarInfinito)
        AnimUtils.aplicarFeedbackTactil(btnJugarInfinito)
        btnJugarInfinito.setOnClickListener {
            val intentInfinito = Intent(this, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_MODO_JUEGO, ModoJuego.INFINITO.name)
            }
            startActivity(intentInfinito)
            AnimUtils.aplicarTransicionPantalla(this)
        }

        if (aliasActual.isNotBlank()) {
            etNombreJugador.setText(aliasActual)
            tvAliasHeader.text = aliasActual
        }

        etNombreJugador.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                tilNombreJugador.error = null
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val btnGuardarNombre = findViewById<MaterialButton>(R.id.btnGuardarNombre)
        AnimUtils.aplicarFeedbackTactil(btnGuardarNombre)
        btnGuardarNombre.setOnClickListener {
            validarYGuardarAlias()
        }

        leaderboardAdapter = LeaderboardAdapter(auth.currentUser?.uid)
        rvTopJugadores.layoutManager = LinearLayoutManager(this)
        rvTopJugadores.adapter = leaderboardAdapter

        val btnRefrescarTop = findViewById<MaterialButton>(R.id.btnRefrescarTop)
        AnimUtils.aplicarFeedbackTactil(btnRefrescarTop)
        btnRefrescarTop.setOnClickListener {
            cargarTopJugadores(forzar = true)
        }
    }

    private fun validarYGuardarAlias() {
        val raw = etNombreJugador.text?.toString()?.trim() ?: ""

        // Validación estricta: no vacío, 3 a 15 caracteres, solo letras, números y espacios
        val regexValido = Regex("^[a-zA-Z0-9áéíóúÁÉÍÓÚñÑüÜ ]+$")
        val mensajeError = when {
            raw.isEmpty() -> "El nombre de jugador no puede estar vacío."
            raw.length < 3 || raw.length > 15 -> "Debe tener entre 3 y 15 caracteres."
            !regexValido.matches(raw) -> "Solo se permiten letras, números y espacios."
            else -> null
        }

        if (mensajeError != null) {
            tilNombreJugador.error = mensajeError
            AnimUtils.animarShakeError(tilNombreJugador)
            return
        }

        tilNombreJugador.error = null
        aliasActual = raw
        PrefsHelper.setNombreJugador(this, raw)
        tvAliasHeader.text = raw

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                db.collection("jugadores").document(userId)
                    .set(mapOf("nombre_jugador" to raw), SetOptions.merge())
                    .addOnSuccessListener {
                        Toast.makeText(this, "Alias guardado: $raw", Toast.LENGTH_SHORT).show()
                        cargarTopJugadores(forzar = true)
                    }
                    .addOnFailureListener {
                        mostrarAvisoOfflineUnaVez()
                    }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        } else {
            mostrarAvisoOfflineUnaVez()
        }
    }

    private fun cargarTopJugadores(forzar: Boolean = false) {
        if (!forzar && System.currentTimeMillis() - lastLeaderboardFetchMs < 30_000L && leaderboardAdapter.itemCount > 0) {
            return
        }

        pbLeaderboard.visibility = View.VISIBLE
        tvEmptyLeaderboard.visibility = View.GONE

        if (!PrefsHelper.hayConexionInternet(this)) {
            pbLeaderboard.visibility = View.GONE
            tvEmptyLeaderboard.text = "Modo sin conexión: el Top 10 requiere internet. Tu progreso sigue guardado localmente."
            tvEmptyLeaderboard.visibility = View.VISIBLE
            return
        }

        try {
            db.collection("jugadores")
                .orderBy("recordInfinito", Query.Direction.DESCENDING)
                .limit(10)
                .get()
                .addOnSuccessListener { querySnapshot ->
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    lastLeaderboardFetchMs = System.currentTimeMillis()
                    pbLeaderboard.visibility = View.GONE
                    val lista = querySnapshot.documents.mapNotNull { doc ->
                        val record = doc.getLong("recordInfinito") ?: 0L
                        if (record <= 0L) return@mapNotNull null
                        val aliasDoc = doc.getString("nombre_jugador")?.takeIf { it.isNotBlank() }
                            ?: "Cazador #${doc.id.take(4).uppercase()}"
                        val skinDoc = doc.getString("skin_meowl_equipada") ?: PrefsHelper.SKIN_MEOWL_CLASICO
                        TopJugadorItem(doc.id, aliasDoc, record, skinDoc)
                    }

                    if (lista.isEmpty()) {
                        tvEmptyLeaderboard.text = "Aún no hay récords registrados. ¡Sé el primero en jugar Modo Infinito!"
                        tvEmptyLeaderboard.visibility = View.VISIBLE
                        leaderboardAdapter.submitList(emptyList())
                    } else {
                        tvEmptyLeaderboard.visibility = View.GONE
                        if (leaderboardAdapter.currentList.isEmpty()) {
                            leaderboardAdapter.resetAnimations()
                        }
                        leaderboardAdapter.submitList(lista)
                    }
                }
                .addOnFailureListener {
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    pbLeaderboard.visibility = View.GONE
                    tvEmptyLeaderboard.text = "Modo sin conexión: el Top 10 requiere internet. Tu progreso sigue guardado localmente."
                    tvEmptyLeaderboard.visibility = View.VISIBLE
                }
        } catch (_: Throwable) {
            pbLeaderboard.visibility = View.GONE
            tvEmptyLeaderboard.text = "Modo sin conexión: progreso guardado localmente."
            tvEmptyLeaderboard.visibility = View.VISIBLE
        }
    }

    // --- 4. PESTAÑA TIENDA (CONSUMIBLES Y SKINS DE MEOWL CON CONFIRMACIÓN PREVIA) ---
    private fun configurarTienda() {
        val btnComprarRaid = findViewById<MaterialButton>(R.id.btnComprarRaid)
        AnimUtils.aplicarFeedbackTactil(btnComprarRaid)
        btnComprarRaid.setOnClickListener {
            confirmarCompraHerramienta("raid", "Spray RAID (+1 carga)", 15L, btnComprarRaid)
        }

        val btnComprarMatamoscas = findViewById<MaterialButton>(R.id.btnComprarMatamoscas)
        AnimUtils.aplicarFeedbackTactil(btnComprarMatamoscas)
        btnComprarMatamoscas.setOnClickListener {
            confirmarCompraHerramienta("matamoscas", "Matamoscas (+1 carga)", 30L, btnComprarMatamoscas)
        }

        actualizarSkinsMeowlUI()
    }

    private fun confirmarCompraHerramienta(
        item: String,
        nombreVisible: String,
        costo: Long,
        btnClicked: View
    ) {
        if (monedasActuales < costo) {
            AnimUtils.animarShakeError(tvHomeMonedas)
            AnimUtils.animarShakeError(btnClicked)
            Toast.makeText(this, "❌ Monedas insuficientes. ¡Juega para ganar más!", Toast.LENGTH_SHORT).show()
            return
        }

        val (iconoItemRes, descripcionItem) = if (item == "raid") {
            R.drawable.ic_raid_spray to "Elimina todos los mosquitos en pantalla"
        } else {
            R.drawable.ic_matamoscas to "Golpe masivo con doble puntuación"
        }
        DialogHelper.mostrarConfirmacionCompra(
            context = this,
            titulo = "Confirmar compra",
            nombreItem = nombreVisible,
            descripcionItem = descripcionItem,
            iconoItemRes = iconoItemRes,
            costo = costo,
            saldoActual = monedasActuales,
            usarMarcoAvatar = false,
            onConfirmar = { comprarHerramienta(item, costo) }
        )
    }

    private fun comprarHerramienta(item: String, costo: Long) {
        if (monedasActuales < costo) {
            AnimUtils.animarShakeError(tvHomeMonedas)
            Toast.makeText(this, "❌ Monedas insuficientes. ¡Juega para ganar más!", Toast.LENGTH_SHORT).show()
            return
        }

        // Actualización local inmediata para modo offline y respuesta instantánea
        monedasActuales -= costo
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "$monedasActuales"
        animarPulsoMonedas()
        if (item == "raid") {
            stockRaid++
            PrefsHelper.setStockHerramientaLocal(this, "raid", stockRaid.toInt())
            tvStockRaid.text = "En inventario: $stockRaid"
            AnimUtils.animarPulsoPop(tvStockRaid)
        } else {
            stockMatamoscas++
            PrefsHelper.setStockHerramientaLocal(this, "matamoscas", stockMatamoscas.toInt())
            tvStockMatamoscas.text = "En inventario: $stockMatamoscas"
            AnimUtils.animarPulsoPop(tvStockMatamoscas)
        }
        soundManager.playCoin()

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                val docRef = db.collection("jugadores").document(userId)
                // Transacción: valida el saldo real en la nube antes de descontar
                db.runTransaction { transaction ->
                    val snapshot = transaction.get(docRef)
                    val saldoNube = (snapshot.get("monedas") as? Number)?.toLong() ?: 0L
                    if (saldoNube < costo) {
                        throw FondosInsuficientesException(saldoNube)
                    }
                    transaction.update(
                        docRef,
                        mapOf(
                            "monedas" to saldoNube - costo,
                            "inventario_herramientas.$item" to FieldValue.increment(1)
                        )
                    )
                    null
                }.addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    Toast.makeText(this, "¡Compra exitosa! Carga agregada a tu inventario.", Toast.LENGTH_SHORT).show()
                }.addOnFailureListener { error ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    val fondos = extraerFondosInsuficientes(error)
                    if (fondos != null) {
                        revertirCompraHerramienta(item, fondos.saldoNube)
                    } else {
                        mostrarAvisoOfflineUnaVez()
                    }
                }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        } else {
            mostrarAvisoOfflineUnaVez()
        }
    }

    private fun actualizarSkinsMeowlUI() {
        if (skinCardHolders.isEmpty()) {
            val inflater = LayoutInflater.from(this)
            for (skin in catalogoSkinsMeowl) {
                val itemView = inflater.inflate(R.layout.item_skin_meowl, layoutSkinsContainer, false)
                val ivPreview = itemView.findViewById<ImageView>(R.id.ivSkinPreview)
                val tvNombre = itemView.findViewById<TextView>(R.id.tvSkinNombre)
                val tvDesc = itemView.findViewById<TextView>(R.id.tvSkinDescripcion)
                val tvRareza = itemView.findViewById<TextView>(R.id.tvSkinRareza)
                val btnAccion = itemView.findViewById<MaterialButton>(R.id.btnAccionSkin)
                val card = itemView.findViewById<MaterialCardView>(R.id.cardSkinItem)

                tvNombre.text = skin.nombre
                tvDesc.text = skin.descripcion
                tvRareza.text = "★ ${skin.rareza.etiqueta.uppercase()}"
                tvRareza.setTextColor(skin.rareza.color)
                tvRareza.backgroundTintList = ColorStateList.valueOf(
                    Color.argb(46, Color.red(skin.rareza.color), Color.green(skin.rareza.color), Color.blue(skin.rareza.color))
                )
                PrefsHelper.aplicarTinteSkinMeowl(this, ivPreview, skin.id)
                MeowlSkins.aplicarMarco(ivPreview, skin.id)
                AnimUtils.aplicarFeedbackTactil(btnAccion)

                skinCardHolders[skin.id] = SkinCardHolder(card, ivPreview, tvNombre, tvDesc, tvRareza, btnAccion)
                layoutSkinsContainer.addView(itemView)
            }
        }

        val totalPropias = catalogoSkinsMeowl.count { skinsMeowlDesbloqueadas.contains(it.id) }
        tvSkinsTitulo?.text = "SKINS PARA MEOWL · $totalPropias/${catalogoSkinsMeowl.size}"

        for (skin in catalogoSkinsMeowl) {
            val holder = skinCardHolders[skin.id] ?: continue
            val btnAccion = holder.btnAccion
            val card = holder.card

            val esPropia = skinsMeowlDesbloqueadas.contains(skin.id)
            val estaEquipada = skinMeowlEquipada == skin.id

            when {
                estaEquipada -> {
                    btnAccion.text = "Equipado ✓"
                    btnAccion.icon = null
                    btnAccion.isEnabled = false
                    btnAccion.animate().cancel()
                    btnAccion.scaleX = 1f
                    btnAccion.scaleY = 1f
                    btnAccion.backgroundTintList = null
                    btnAccion.setBackgroundResource(R.drawable.mil_shop_btn_equipped)
                    btnAccion.setTextColor(ContextCompat.getColor(this, R.color.mil_gold))
                    btnAccion.setOnClickListener(null)
                    card.strokeColor = ContextCompat.getColor(this, R.color.mil_gold)
                    card.strokeWidth = dpToPx(2)
                }
                esPropia -> {
                    btnAccion.text = "Equipar"
                    btnAccion.icon = null
                    btnAccion.isEnabled = true
                    btnAccion.backgroundTintList = null
                    btnAccion.setBackgroundResource(R.drawable.mil_shop_btn_metal)
                    btnAccion.setTextColor(ContextCompat.getColor(this, R.color.mil_text))
                    card.strokeColor = skin.rareza.color
                    card.strokeWidth = dpToPx(1)
                    btnAccion.setOnClickListener {
                        equiparSkinMeowl(skin)
                    }
                }
                else -> {
                    btnAccion.text = "${skin.costo}"
                    btnAccion.setIconResource(R.drawable.ic_coin)
                    btnAccion.iconSize = dpToPx(16)
                    btnAccion.iconTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.mil_gold))
                    btnAccion.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                    btnAccion.isEnabled = true
                    btnAccion.backgroundTintList = null
                    btnAccion.setBackgroundResource(R.drawable.bg_btn_metal_green)
                    btnAccion.setTextColor(ContextCompat.getColor(this, R.color.mil_text))
                    card.strokeColor = ColorUtils.setAlphaComponent(skin.rareza.color, 110)
                    card.strokeWidth = dpToPx(1)
                    btnAccion.setOnClickListener {
                        confirmarCompraSkinMeowl(skin, btnAccion)
                    }
                }
            }
        }
    }

    private fun confirmarCompraSkinMeowl(skin: MeowlSkins.Skin, btnClicked: View) {
        if (monedasActuales < skin.costo) {
            AnimUtils.animarShakeError(tvHomeMonedas)
            AnimUtils.animarShakeError(btnClicked)
            Toast.makeText(
                this,
                "❌ Monedas insuficientes (necesitas ${skin.costo} monedas).",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        DialogHelper.mostrarConfirmacionCompra(
            context = this,
            titulo = "Confirmar compra de skin",
            nombreItem = skin.nombre,
            descripcionItem = "${skin.descripcion} · ${skin.rareza.etiqueta}",
            iconoItemRes = PrefsHelper.getMeowlSkinDrawableRes(skin.id),
            costo = skin.costo,
            saldoActual = monedasActuales,
            usarMarcoAvatar = true,
            marcoAvatarRes = skin.rareza.marcoRes,
            onConfirmar = { comprarSkinMeowl(skin) }
        )
    }

    private fun comprarSkinMeowl(skin: MeowlSkins.Skin) {
        if (monedasActuales < skin.costo) {
            AnimUtils.animarShakeError(tvHomeMonedas)
            Toast.makeText(
                this,
                "❌ Monedas insuficientes (necesitas ${skin.costo} monedas).",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // Estado previo para poder revertir si la nube rechaza la compra
        val skinEquipadaPrevia = skinMeowlEquipada

        // Actualización local inmediata (funciona incluso en modo sin conexión)
        monedasActuales -= skin.costo
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "$monedasActuales"
        animarPulsoMonedas()
        skinsMeowlDesbloqueadas.add(skin.id)
        skinMeowlEquipada = skin.id
        PrefsHelper.desbloquearSkinMeowl(this, skin.id)
        PrefsHelper.setSkinMeowlEquipada(this, skin.id)
        actualizarAvatarYSkin()
        actualizarSkinsMeowlUI()
        animarPopWobbleSkin(ivAvatar)
        skinCardHolders[skin.id]?.ivPreview?.let { animarPopWobbleSkin(it) }
        soundManager.playCoin()

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                val docRef = db.collection("jugadores").document(userId)
                // Transacción: valida el saldo real en la nube antes de descontar
                db.runTransaction { transaction ->
                    val snapshot = transaction.get(docRef)
                    val skinsNube = (snapshot.get("skins_meowl_desbloqueadas") as? List<*>)
                        ?.filterIsInstance<String>()
                        .orEmpty()
                    if (skinsNube.contains(skin.id)) {
                        // Ya era suya en la nube: solo se equipa, sin cobrar de nuevo
                        transaction.update(docRef, "skin_meowl_equipada", skin.id)
                        return@runTransaction null
                    }
                    val saldoNube = (snapshot.get("monedas") as? Number)?.toLong() ?: 0L
                    if (saldoNube < skin.costo) {
                        throw FondosInsuficientesException(saldoNube)
                    }
                    transaction.update(
                        docRef,
                        mapOf(
                            "monedas" to saldoNube - skin.costo,
                            "skins_meowl_desbloqueadas" to FieldValue.arrayUnion(skin.id),
                            "skin_meowl_equipada" to skin.id
                        )
                    )
                    null
                }.addOnSuccessListener {
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    Toast.makeText(this, "✨ ¡${skin.nombre} comprada y equipada!", Toast.LENGTH_SHORT).show()
                }.addOnFailureListener { error ->
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    val fondos = extraerFondosInsuficientes(error)
                    if (fondos != null) {
                        revertirCompraSkin(skin, skinEquipadaPrevia, fondos.saldoNube)
                    } else {
                        mostrarAvisoOfflineUnaVez()
                    }
                }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        } else {
            mostrarAvisoOfflineUnaVez()
        }
    }

    // --- REVERSIÓN DE COMPRAS RECHAZADAS POR LA NUBE (SALDO INSUFICIENTE) ---
    private fun extraerFondosInsuficientes(error: Throwable?): FondosInsuficientesException? {
        var actual = error
        while (actual != null) {
            if (actual is FondosInsuficientesException) return actual
            actual = actual.cause
        }
        return null
    }

    private fun sincronizarSaldoConNube(saldoNube: Long) {
        monedasActuales = saldoNube.coerceAtLeast(0L)
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "$monedasActuales"
        AnimUtils.animarShakeError(tvHomeMonedas)
        Toast.makeText(
            this,
            "❌ Saldo insuficiente en la nube; se sincronizó tu saldo.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun revertirCompraHerramienta(item: String, saldoNube: Long) {
        if (item == "raid") {
            stockRaid = (stockRaid - 1).coerceAtLeast(0L)
            PrefsHelper.setStockHerramientaLocal(this, "raid", stockRaid.toInt())
            tvStockRaid.text = "En inventario: $stockRaid"
        } else {
            stockMatamoscas = (stockMatamoscas - 1).coerceAtLeast(0L)
            PrefsHelper.setStockHerramientaLocal(this, "matamoscas", stockMatamoscas.toInt())
            tvStockMatamoscas.text = "En inventario: $stockMatamoscas"
        }
        sincronizarSaldoConNube(saldoNube)
    }

    private fun revertirCompraSkin(skin: MeowlSkins.Skin, skinEquipadaPrevia: String, saldoNube: Long) {
        skinsMeowlDesbloqueadas.remove(skin.id)
        skinMeowlEquipada = skinEquipadaPrevia
        // guardarPerfilLocalBatch reescribe el set completo de skins, lo que elimina la skin revertida
        PrefsHelper.guardarPerfilLocalBatch(
            context = this,
            monedas = saldoNube,
            exp = PrefsHelper.getExpLocal(this),
            recordInfinito = recordInfinitoActual,
            stockRaid = stockRaid.toInt(),
            stockMatamoscas = stockMatamoscas.toInt(),
            nombreJugador = null,
            estrellasPorNivel = estrellasPorNivel,
            paseReclamados = paseReclamados,
            skinsDesbloqueadas = skinsMeowlDesbloqueadas,
            skinEquipada = skinEquipadaPrevia
        )
        actualizarAvatarYSkin()
        actualizarSkinsMeowlUI()
        sincronizarSaldoConNube(saldoNube)
    }

    private fun equiparSkinMeowl(skin: MeowlSkins.Skin) {
        skinMeowlEquipada = skin.id
        PrefsHelper.setSkinMeowlEquipada(this, skin.id)
        actualizarAvatarYSkin()
        actualizarSkinsMeowlUI()
        animarPopWobbleSkin(ivAvatar)
        skinCardHolders[skin.id]?.ivPreview?.let { animarPopWobbleSkin(it) }

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                db.collection("jugadores").document(userId)
                    .set(mapOf("skin_meowl_equipada" to skin.id), SetOptions.merge())
                    .addOnFailureListener { mostrarAvisoOfflineUnaVez() }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        }
        Toast.makeText(this, "${skin.nombre} equipada", Toast.LENGTH_SHORT).show()
    }

    private fun actualizarAvatarYSkin() {
        PrefsHelper.aplicarTinteSkinMeowl(this, ivAvatar, skinMeowlEquipada)
        MeowlSkins.aplicarMarco(ivAvatar, skinMeowlEquipada)
        PrefsHelper.aplicarTinteSkinMeowl(this, ivMeowlMapa, skinMeowlEquipada)
    }

    // --- SINCRONIZACIÓN REACTIVA CON CLOUD FIRESTORE (jugadores/{uid}) ---
    private fun cargarDatosPerfil() {
        if (!PrefsHelper.hayConexionInternet(this)) {
            mostrarAvisoOfflineUnaVez()
        }

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null } ?: return

        try {
            perfilListener?.remove()
            perfilListener = db.collection("jugadores").document(userId)
                .addSnapshotListener { snapshot, e ->
                    if (isFinishing || isDestroyed) return@addSnapshotListener
                    if (e != null) {
                        mostrarAvisoOfflineUnaVez()
                        return@addSnapshotListener
                    }
                    if (snapshot == null || !snapshot.exists()) return@addSnapshotListener

                    val nivel = snapshot.getLong("nivel") ?: 1L
                    val exp = snapshot.getLong("experiencia") ?: 0L
                    monedasActuales = snapshot.getLong("monedas") ?: monedasActuales
                    recordInfinitoActual = maxOf(
                        snapshot.getLong("recordInfinito") ?: 0L,
                        PrefsHelper.getRecordInfinitoLocal(this)
                    )

                    tvNivelUsuario.text = "Nivel: $nivel (Exp: $exp/100)"
                    pbXpHeader.progress = exp.coerceIn(0L, 100L).toInt()
                    tvHomeMonedas.text = "$monedasActuales"
                    tvRecordInfinito.text = "Récord Personal: $recordInfinitoActual pts"

                    // Alias sincronizado
                    val nombreNube = snapshot.getString("nombre_jugador")
                    if (!nombreNube.isNullOrBlank()) {
                        aliasActual = nombreNube
                        tvAliasHeader.text = nombreNube
                        if (!etNombreJugador.hasFocus() && etNombreJugador.text.isNullOrBlank()) {
                            etNombreJugador.setText(nombreNube)
                        }
                    } else if (aliasActual.isBlank()) {
                        tvAliasHeader.text = "Cazador #${userId.take(4).uppercase()}"
                    }

                    // Stock de consumibles
                    val inventario = snapshot.get("inventario_herramientas") as? Map<*, *>
                    stockRaid = (inventario?.get("raid") as? Number)?.toLong() ?: stockRaid
                    stockMatamoscas = (inventario?.get("matamoscas") as? Number)?.toLong() ?: stockMatamoscas
                    tvStockRaid.text = "En inventario: $stockRaid"
                    tvStockMatamoscas.text = "En inventario: $stockMatamoscas"

                    // Estrellas por nivel (sincronizadas entre Firestore y SharedPreferences)
                    val estrellasMap = snapshot.get("estrellas_por_nivel") as? Map<*, *>
                    if (estrellasMap != null) {
                        for (nivelCfg in RepositorioNiveles.niveles) {
                            val nube = (estrellasMap[nivelCfg.id.toString()] as? Number)?.toInt() ?: 0
                            val local = PrefsHelper.obtenerEstrellasNivel(this, nivelCfg.id)
                            estrellasPorNivel[nivelCfg.id] = maxOf(nube, local)
                        }
                    }

                    // Recompensas del Pase Mensual reclamadas
                    val paseNube = snapshot.get("pase_reclamados") as? List<*>
                    paseNube?.filterIsInstance<String>()?.forEach {
                        paseReclamados.add(it)
                    }

                    // Skins de Meowl desbloqueadas y equipada
                    val skinsNube = snapshot.get("skins_meowl_desbloqueadas") as? List<*>
                    skinsNube?.filterIsInstance<String>()?.forEach {
                        skinsMeowlDesbloqueadas.add(it)
                    }
                    val skinEquipadaNube = snapshot.getString("skin_meowl_equipada")
                    if (!skinEquipadaNube.isNullOrBlank()) {
                        skinMeowlEquipada = skinEquipadaNube
                    }

                    PrefsHelper.guardarPerfilLocalBatch(
                        context = this,
                        monedas = monedasActuales,
                        exp = exp,
                        recordInfinito = recordInfinitoActual,
                        stockRaid = stockRaid.toInt(),
                        stockMatamoscas = stockMatamoscas.toInt(),
                        nombreJugador = nombreNube?.takeIf { it.isNotBlank() },
                        estrellasPorNivel = estrellasPorNivel,
                        paseReclamados = paseReclamados,
                        skinsDesbloqueadas = skinsMeowlDesbloqueadas,
                        skinEquipada = skinEquipadaNube?.takeIf { it.isNotBlank() }
                    )

                    actualizarVisualesMapa()
                    if (meowlPosicionado && !animandoMeowl) {
                        mapaCanvas.post {
                            if (isFinishing || isDestroyed) return@post
                            if (!animandoMeowl) {
                                posicionarMeowlEnNivel(obtenerUltimoNivelDesbloqueado(), animar = false)
                            }
                        }
                    }
                    actualizarAvatarYSkin()
                    actualizarSkinsMeowlUI()
                }
        } catch (_: Throwable) {
            mostrarAvisoOfflineUnaVez()
        }
    }

    private fun animarPopWobbleSkin(view: View) {
        view.animate().cancel()
        activeSkinAnimators.remove(view)?.cancel()
        if (!PrefsHelper.isEfectosActivos(this)) {
            view.scaleX = 1f
            view.scaleY = 1f
            view.rotation = 0f
            return
        }
        view.scaleX = 1f
        view.scaleY = 1f
        view.rotation = 0f
        val scaleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.22f, 1f)
        val scaleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 1.22f, 1f)
        val rotation = ObjectAnimator.ofFloat(view, View.ROTATION, 0f, -8f, 8f, 0f)
        val set = AnimatorSet().apply {
            playTogether(scaleX, scaleY, rotation)
            duration = 420L
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    view.rotation = 0f
                    activeSkinAnimators.remove(view)
                }

                override fun onAnimationCancel(animation: Animator) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    view.rotation = 0f
                    activeSkinAnimators.remove(view)
                }
            })
            start()
        }
        activeSkinAnimators[view] = set
    }

    private fun animarPulsoMonedas() {
        if (!PrefsHelper.isEfectosActivos(this)) {
            monedasPulseAnimator?.cancel()
            monedasPulseAnimator = null
            tvHomeMonedas.scaleX = 1.0f
            tvHomeMonedas.scaleY = 1.0f
            return
        }
        monedasPulseAnimator?.cancel()
        tvHomeMonedas.scaleX = 1.0f
        tvHomeMonedas.scaleY = 1.0f
        val scaleX = ObjectAnimator.ofFloat(tvHomeMonedas, View.SCALE_X, 1.0f, 1.16f, 1.0f)
        val scaleY = ObjectAnimator.ofFloat(tvHomeMonedas, View.SCALE_Y, 1.0f, 1.16f, 1.0f)
        monedasPulseAnimator = AnimatorSet().apply {
            playTogether(scaleX, scaleY)
            duration = 180L
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}

/** Se lanza dentro de una transacción de compra cuando el saldo real en Firestore no alcanza. */
private class FondosInsuficientesException(val saldoNube: Long) :
    Exception("Saldo insuficiente en la nube: $saldoNube")

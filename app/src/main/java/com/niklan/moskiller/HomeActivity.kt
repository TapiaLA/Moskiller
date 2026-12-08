package com.niklan.moskiller

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.niklan.moskiller.GameJuice.aplicarReboteTactil

class HomeActivity : AppCompatActivity() {

    private enum class HomeTab { TIENDA, MAPA, COMPETITIVO }

    private data class NodoNivelUI(
        val nivelId: Int,
        val estacion: LinearLayout,
        val boton: ImageButton,
        val starsRow: LinearLayout
    )

    private data class SkinMeowlConfig(
        val id: String,
        val nombre: String,
        val descripcion: String,
        val costo: Long
    )

    private data class RecompensaPase(
        val id: String,
        val estrellasRequeridas: Int,
        val monedasRecompensa: Long,
        val titulo: String
    )

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var soundManager: SoundManager
    private var perfilListener: ListenerRegistration? = null
    private var avisoOfflineMostrado = false

    // Estado del jugador sincronizado
    private var monedasActuales: Long = 0L
    private var recordInfinitoActual: Long = 0L
    private var stockRaid: Long = 3L
    private var stockMatamoscas: Long = 1L
    private var aliasActual: String = ""
    private var skinMeowlEquipada: String = PrefsHelper.SKIN_MEOWL_CLASICO
    private val skinsMeowlDesbloqueadas = mutableSetOf(PrefsHelper.SKIN_MEOWL_CLASICO)
    private val estrellasPorNivel = mutableMapOf<Int, Int>()
    private val paseReclamados = mutableSetOf<String>()

    // Estado de navegación y mapa
    private var tabActual: HomeTab = HomeTab.MAPA
    private var mapaScrolleadoInicial = false
    private var meowlPosicionado = false
    private var animandoMeowl = false

    // Animadores continuos del mapa (cancelados en onPause y onDestroy)
    private var pulsoNodoAnimator: AnimatorSet? = null
    private var nodoPulsandoActual: View? = null
    private var flotacionMeowlAnimator: ObjectAnimator? = null

    // Vistas barra superior y pestañas
    private lateinit var ivAvatar: ImageView
    private lateinit var tvAliasHeader: TextView
    private lateinit var tvNivelUsuario: TextView
    private lateinit var tvHomeMonedas: TextView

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
    private lateinit var tvPaseEstrellas: TextView
    private lateinit var nodosMapa: List<NodoNivelUI>

    // Vistas Pestaña COMPETITIVO
    private lateinit var tvRecordInfinito: TextView
    private lateinit var tilNombreJugador: TextInputLayout
    private lateinit var etNombreJugador: TextInputEditText
    private lateinit var rvTopJugadores: RecyclerView
    private lateinit var pbLeaderboard: ProgressBar
    private lateinit var tvEmptyLeaderboard: TextView
    private lateinit var leaderboardAdapter: LeaderboardAdapter

    // Vistas Pestaña TIENDA
    private lateinit var tvStockRaid: TextView
    private lateinit var tvStockMatamoscas: TextView
    private lateinit var layoutSkinsContainer: LinearLayout

    private val catalogoSkinsMeowl = listOf(
        SkinMeowlConfig(
            id = PrefsHelper.SKIN_MEOWL_CLASICO,
            nombre = "Meowl Clásico",
            descripcion = "Guardián original de las praderas",
            costo = 0L
        ),
        SkinMeowlConfig(
            id = PrefsHelper.SKIN_MEOWL_SELVA,
            nombre = "Meowl Explorador",
            descripcion = "Camuflaje verde de la selva profunda",
            costo = 40L
        ),
        SkinMeowlConfig(
            id = PrefsHelper.SKIN_MEOWL_DORADO,
            nombre = "Meowl Dorado",
            descripcion = "Plumaje bañado en oro del templo",
            costo = 80L
        ),
        SkinMeowlConfig(
            id = PrefsHelper.SKIN_MEOWL_NEON,
            nombre = "Meowl Neón",
            descripcion = "Brillo cian del río encantado",
            costo = 120L
        )
    )

    private val hitosPaseMensual = listOf(
        RecompensaPase("tier_3", 3, 50L, "Cofre de Bronce"),
        RecompensaPase("tier_6", 6, 100L, "Cofre de Plata"),
        RecompensaPase("tier_12", 12, 200L, "Cofre de Oro"),
        RecompensaPase("tier_18", 18, 500L, "Cofre Legendario")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        soundManager = SoundManager(this)

        cargarProgresoLocal()
        enlazarVistas()
        aplicarDatosLocalesIniciales()
        configurarBarraSuperior()
        configurarNavegacionInferior()
        configurarMapa()
        configurarCompetitivo()
        configurarTienda()

        seleccionarTab(HomeTab.MAPA)
        cargarDatosPerfil()
        cargarTopJugadores()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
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
                animarMeowlEntreNiveles(animacionPendiente.first, animacionPendiente.second)
            }
        } else if (meowlPosicionado) {
            mapaCanvas.post {
                posicionarMeowlEnNivel(obtenerUltimoNivelDesbloqueado(), animar = false)
            }
        }

        if (tabActual == HomeTab.COMPETITIVO) {
            cargarTopJugadores()
        }
    }

    override fun onPause() {
        super.onPause()
        detenerAnimacionesContinuas()
    }

    override fun onDestroy() {
        super.onDestroy()
        detenerAnimacionesContinuas()
        perfilListener?.remove()
        perfilListener = null
        soundManager.release()
    }

    private fun detenerAnimacionesContinuas() {
        pulsoNodoAnimator?.cancel()
        pulsoNodoAnimator = null
        nodoPulsandoActual?.apply {
            scaleX = 1.0f
            scaleY = 1.0f
        }
        nodoPulsandoActual = null

        flotacionMeowlAnimator?.cancel()
        flotacionMeowlAnimator = null
    }

    private fun iniciarAnimacionesContinuasMapa() {
        if (isFinishing || isDestroyed || animandoMeowl || tabActual != HomeTab.MAPA) return
        detenerAnimacionesContinuas()

        val nivelActivoId = obtenerUltimoNivelDesbloqueado()
        val nodoActivo = nodosMapa.find { it.nivelId == nivelActivoId }?.boton
        if (nodoActivo != null) {
            nodoPulsandoActual = nodoActivo
            pulsoNodoAnimator = GameJuice.crearPulsoNodoActivo(nodoActivo).also { it.start() }
        }

        if (meowlPosicionado) {
            val baseY = ivMeowlMapa.translationY
            flotacionMeowlAnimator = GameJuice.crearFlotacionMeowl(
                target = ivMeowlMapa,
                baseY = baseY,
                amplitudPx = dpToPx(5).toFloat()
            ).also { it.start() }
        }
    }

    private fun cargarProgresoLocal() {
        sincronizarEstrellasLocales()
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
        tvHomeMonedas.text = "💰 $monedasActuales"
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
    }

    private fun configurarBarraSuperior() {
        actualizarAvatarYSkin()

        val btnSettings = findViewById<ImageButton>(R.id.btnSettings)
        btnSettings.aplicarReboteTactil()
        btnSettings.setOnClickListener {
            PrefsHelper.mostrarDialogoAjustes(
                context = this,
                onLogoutRequested = { ejecutarCerrarSesion() }
            )
        }

        val btnLogout = findViewById<ImageButton>(R.id.btnLogout)
        btnLogout.aplicarReboteTactil()
        btnLogout.setOnClickListener {
            GameJuice.mostrarDialogoConfirmacion(
                context = this,
                titulo = "Cerrar sesión",
                mensaje = "¿Seguro que deseas cerrar sesión? Se desconectará tu cuenta actual y volverás al inicio.",
                textoConfirmar = "Sí, cerrar sesión",
                estilo = EstiloConfirmacion.PELIGRO
            ) {
                ejecutarCerrarSesion()
            }
        }
    }

    private fun ejecutarCerrarSesion() {
        try {
            auth.signOut()
        } catch (_: Throwable) {}
        startActivity(Intent(this, MainActivity::class.java))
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
        tabActual = tab
        tabTienda.visibility = if (tab == HomeTab.TIENDA) View.VISIBLE else View.GONE
        tabMapa.visibility = if (tab == HomeTab.MAPA) View.VISIBLE else View.GONE
        tabCompetitivo.visibility = if (tab == HomeTab.COMPETITIVO) View.VISIBLE else View.GONE

        estilizarBotonNav(navTienda, ivNavTienda, tvNavTienda, tab == HomeTab.TIENDA)
        estilizarBotonNav(navMapa, ivNavMapa, tvNavMapa, tab == HomeTab.MAPA)
        estilizarBotonNav(navCompetitivo, ivNavCompetitivo, tvNavCompetitivo, tab == HomeTab.COMPETITIVO)

        if (tab == HomeTab.MAPA && meowlPosicionado && !animandoMeowl) {
            mapaCanvas.post { iniciarAnimacionesContinuasMapa() }
        } else if (tab != HomeTab.MAPA) {
            detenerAnimacionesContinuas()
        }
    }

    private fun estilizarBotonNav(
        container: LinearLayout,
        icon: ImageView,
        label: TextView,
        activo: Boolean
    ) {
        val colorActivo = ContextCompat.getColor(this, R.color.jungle_lime)
        val colorInactivo = ContextCompat.getColor(this, R.color.jungle_muted_text)
        val bgActivo = ContextCompat.getColor(this, R.color.jungle_navy_card)
        val bgInactivo = ContextCompat.getColor(this, R.color.jungle_navy)

        container.setBackgroundColor(if (activo) bgActivo else bgInactivo)
        ImageViewCompat.setImageTintList(
            icon,
            android.content.res.ColorStateList.valueOf(if (activo) colorActivo else colorInactivo)
        )
        label.setTextColor(if (activo) colorActivo else colorInactivo)
        icon.scaleX = if (activo) 1.12f else 1.0f
        icon.scaleY = if (activo) 1.12f else 1.0f
    }

    // --- 2. PESTAÑA MAPA ---
    private fun configurarMapa() {
        for (nodo in nodosMapa) {
            val config = RepositorioNiveles.obtenerNivel(nodo.nivelId)
            nodo.boton.aplicarReboteTactil()
            nodo.boton.setOnClickListener {
                if (estaNivelDesbloqueado(config.id)) {
                    mostrarPanelResumenNivel(config)
                } else {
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
            Toast.makeText(
                this,
                "¡Nivel Especial oculto! Completa el Nivel 5 para despejar la selva.",
                Toast.LENGTH_SHORT
            ).show()
        }

        val btnPase = findViewById<MaterialCardView>(R.id.btnPaseMensual)
        btnPase.aplicarReboteTactil()
        btnPase.setOnClickListener {
            mostrarDialogoPaseMensual()
        }

        actualizarVisualesMapa()

        // Iniciar scrolleado abajo en el Nivel 1 y posicionar a Meowl tras el primer layout
        mapaCanvas.post {
            if (!mapaScrolleadoInicial) {
                scrollMapa.fullScroll(View.FOCUS_DOWN)
                mapaScrolleadoInicial = true
            }
            if (!meowlPosicionado) {
                meowlPosicionado = true
                posicionarMeowlEnNivel(obtenerUltimoNivelDesbloqueado(), animar = false)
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
            val desbloqueado = estaNivelDesbloqueado(config.id)

            when {
                estrellas > 0 -> {
                    // Nivel completado: verde + ícono según modo + 1 a 3 estrellas doradas debajo
                    nodo.boton.setBackgroundResource(R.drawable.bg_node_completed)
                    nodo.boton.setImageResource(
                        if (config.modo == ModoJuego.ATAQUE) R.drawable.ic_sword else R.drawable.ic_shield
                    )
                    nodo.boton.alpha = 1.0f
                    renderizarEstrellasNodo(nodo.starsRow, estrellas)
                }
                desbloqueado -> {
                    // Nivel desbloqueado pendiente: Naranja ATAQUE o Carmesí DEFENSA
                    if (config.modo == ModoJuego.ATAQUE) {
                        nodo.boton.setBackgroundResource(R.drawable.bg_node_attack)
                        nodo.boton.setImageResource(R.drawable.ic_sword)
                    } else {
                        nodo.boton.setBackgroundResource(R.drawable.bg_node_defense)
                        nodo.boton.setImageResource(R.drawable.ic_shield)
                    }
                    nodo.boton.alpha = 1.0f
                    nodo.starsRow.visibility = View.INVISIBLE
                }
                else -> {
                    // Nivel bloqueado
                    nodo.boton.setBackgroundResource(R.drawable.bg_node_locked)
                    nodo.boton.setImageResource(R.drawable.ic_lock)
                    nodo.boton.alpha = 0.85f
                    nodo.starsRow.visibility = View.INVISIBLE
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
            if (ivNivel6Cubierta.visibility == View.VISIBLE) {
                ivNivel6Cubierta.animate()
                    .alpha(0f)
                    .setDuration(450L)
                    .withEndAction { ivNivel6Cubierta.visibility = View.GONE }
            }
        } else {
            ivNivel6Cubierta.alpha = 0.94f
            ivNivel6Cubierta.visibility = View.VISIBLE
        }
    }

    private fun renderizarEstrellasNodo(starsRow: LinearLayout, estrellas: Int) {
        starsRow.removeAllViews()
        starsRow.visibility = View.VISIBLE
        starsRow.setBackgroundResource(R.drawable.bg_stars_pill)
        starsRow.setPadding(dpToPx(6), dpToPx(2), dpToPx(6), dpToPx(2))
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

    private fun calcularPosicionMeowlParaNivel(nivelId: Int): Pair<Float, Float> {
        val nodo = nodosMapa.find { it.nivelId == nivelId } ?: nodosMapa.first()
        val meowlW = if (ivMeowlMapa.width > 0) ivMeowlMapa.width else dpToPx(64)
        val meowlH = if (ivMeowlMapa.height > 0) ivMeowlMapa.height else dpToPx(64)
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
        detenerAnimacionesContinuas()
        val (targetX, targetY) = calcularPosicionMeowlParaNivel(nivelId)
        if (!animar) {
            ivMeowlMapa.translationX = targetX
            ivMeowlMapa.translationY = targetY
            iniciarAnimacionesContinuasMapa()
            return
        }

        val animX = ObjectAnimator.ofFloat(ivMeowlMapa, "translationX", ivMeowlMapa.translationX, targetX)
        val animY = ObjectAnimator.ofFloat(ivMeowlMapa, "translationY", ivMeowlMapa.translationY, targetY)
        val hopY = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleY", 1f, 1.18f, 0.92f, 1f)
        val hopX = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleX", 1f, 0.92f, 1.12f, 1f)

        AnimatorSet().apply {
            playTogether(animX, animY, hopX, hopY)
            duration = 850L
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    iniciarAnimacionesContinuasMapa()
                }
            })
            start()
        }
    }

    private fun animarMeowlEntreNiveles(desdeNivel: Int, haciaNivel: Int) {
        detenerAnimacionesContinuas()
        val (startX, startY) = calcularPosicionMeowlParaNivel(desdeNivel)
        val (endX, endY) = calcularPosicionMeowlParaNivel(haciaNivel)

        ivMeowlMapa.translationX = startX
        ivMeowlMapa.translationY = startY
        meowlPosicionado = true

        // Hacer scroll suave para que el jugador vea a Meowl caminar al nuevo nodo
        val scrollTargetY = (endY - dpToPx(180)).toInt().coerceAtLeast(0)
        scrollMapa.smoothScrollTo(0, scrollTargetY)

        val animX = ObjectAnimator.ofFloat(ivMeowlMapa, "translationX", startX, endX)
        val animY = ObjectAnimator.ofFloat(ivMeowlMapa, "translationY", startY, endY)
        val hopScaleY = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleY", 1f, 1.22f, 0.9f, 1.15f, 1f)
        val hopScaleX = ObjectAnimator.ofFloat(ivMeowlMapa, "scaleX", 1f, 0.9f, 1.15f, 0.95f, 1f)

        animandoMeowl = true
        AnimatorSet().apply {
            playTogether(animX, animY, hopScaleX, hopScaleY)
            duration = 1000L
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    animandoMeowl = false
                    iniciarAnimacionesContinuasMapa()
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
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_level_preview, null)
        val estrellas = estrellasPorNivel[config.id] ?: 0

        val header = view.findViewById<LinearLayout>(R.id.headerNivelModal)
        val ivModo = view.findViewById<ImageView>(R.id.ivModoModal)
        val tvTitulo = view.findViewById<TextView>(R.id.tvTituloNivelModal)
        val tvSubtitulo = view.findViewById<TextView>(R.id.tvSubtituloModoModal)
        val layoutEstrellas = view.findViewById<LinearLayout>(R.id.layoutEstrellasModal)
        val tvDesc = view.findViewById<TextView>(R.id.tvDescripcionNivelModal)
        val tvChipMeta = view.findViewById<TextView>(R.id.tvChipMeta)
        val tvChipDuracion = view.findViewById<TextView>(R.id.tvChipDuracion)
        val layoutChipsMosquitos = view.findViewById<LinearLayout>(R.id.layoutChipsMosquitos)
        val btnCerrar = view.findViewById<Button>(R.id.btnCerrarNivelModal)
        val btnJugar = view.findViewById<Button>(R.id.btnJugarNivelModal)

        tvTitulo.text = if (config.esEspecial) "★ NIVEL ${config.id}" else "NIVEL ${config.id}"
        tvChipMeta.text = "🎯 ${config.metaBajas} bajas"
        tvChipDuracion.text = "⏱️ ${config.duracionSegundos}s"

        if (config.modo == ModoJuego.ATAQUE) {
            header.setBackgroundResource(R.drawable.bg_modal_header_orange)
            ivModo.setImageResource(R.drawable.ic_sword)
            tvSubtitulo.text = if (config.esEspecial) "ESPECIAL · MODO ATAQUE" else "MODO ATAQUE"
            tvDesc.text = "Elimina los mosquitos en vuelo antes de que el tiempo llegue a cero."
            btnJugar.setBackgroundResource(R.drawable.btn_arcade_orange)
        } else {
            header.setBackgroundResource(R.drawable.bg_modal_header_crimson)
            ivModo.setImageResource(R.drawable.ic_shield)
            tvSubtitulo.text = if (config.esEspecial) "ESPECIAL · MODO DEFENSA" else "MODO DEFENSA"
            tvDesc.text = "Protege a Meowl en el centro del mapa. ¡Evita que los mosquitos la alcancen!"
            btnJugar.setBackgroundResource(R.drawable.btn_arcade_crimson)
        }

        // Estrellas vectoriales en cabecera
        val starPx = dpToPx(20)
        for (i in 1..3) {
            val ivStar = ImageView(this).apply {
                setImageResource(if (i <= estrellas) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
                layoutParams = LinearLayout.LayoutParams(starPx, starPx).apply {
                    marginStart = dpToPx(2)
                }
            }
            layoutEstrellas.addView(ivStar)
        }

        // Chips visuales para cada tipo de mosquito permitido
        for (tipo in config.tiposPermitidos) {
            val (etiqueta, colorTexto) = when (tipo) {
                TipoMosquito.BASE -> Pair("Base", R.color.jungle_cream)
                TipoMosquito.BLINDADO -> Pair("Blindado", R.color.jungle_sand)
                TipoMosquito.VENENOSO -> Pair("Venenoso", R.color.jungle_lime)
                TipoMosquito.EXPLOSIVO -> Pair("Explosivo", R.color.jungle_crimson)
            }
            val chip = TextView(this).apply {
                text = etiqueta
                setTextColor(ContextCompat.getColor(this@HomeActivity, colorTexto))
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_stat_chip)
                setPadding(dpToPx(9), dpToPx(5), dpToPx(9), dpToPx(5))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dpToPx(6)
                }
            }
            layoutChipsMosquitos.addView(chip)
        }

        btnCerrar.aplicarReboteTactil()
        btnJugar.aplicarReboteTactil()

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()

        btnCerrar.setOnClickListener { dialog.dismiss() }
        btnJugar.setOnClickListener {
            dialog.dismiss()
            val intentJuego = Intent(this, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_NIVEL_ID, config.id)
                putExtra(GameActivity.EXTRA_MODO_JUEGO, config.modo.name)
            }
            startActivity(intentJuego)
        }

        GameJuice.mostrarDialogoConJuice(dialog, view)
    }

    // --- PASE MENSUAL (MODAL PERSONALIZADO DE COFRE Y RECOMPENSAS POR ESTRELLAS) ---
    private fun mostrarDialogoPaseMensual() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_monthly_pass, null)
        val totalEstrellas = estrellasPorNivel.values.sum()
        val maxEstrellas = RepositorioNiveles.niveles.size * 3

        val tvProgreso = view.findViewById<TextView>(R.id.tvProgresoPase)
        val pbPase = view.findViewById<ProgressBar>(R.id.pbPaseMensual)
        val layoutHitos = view.findViewById<LinearLayout>(R.id.layoutHitosPase)
        val btnCerrar = view.findViewById<Button>(R.id.btnCerrarPase)

        tvProgreso.text = "★ $totalEstrellas / $maxEstrellas Estrellas acumuladas"
        pbPase.max = maxEstrellas
        pbPase.progress = totalEstrellas.coerceAtMost(maxEstrellas)

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()

        btnCerrar.aplicarReboteTactil()
        btnCerrar.setOnClickListener { dialog.dismiss() }

        for (hito in hitosPaseMensual) {
            val yaReclamado = paseReclamados.contains(hito.id)
            val alcanzable = totalEstrellas >= hito.estrellasRequeridas

            val fila = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_stat_chip)
                setPadding(dpToPx(12), dpToPx(10), dpToPx(10), dpToPx(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dpToPx(8)
                }
            }

            val colTexto = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvHitoTitulo = TextView(this).apply {
                text = "${hito.titulo} (★ ${hito.estrellasRequeridas})"
                setTextColor(ContextCompat.getColor(this@HomeActivity, R.color.jungle_cream))
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            val tvHitoPremio = TextView(this).apply {
                text = "💰 +${hito.monedasRecompensa} Monedas gratis"
                setTextColor(ContextCompat.getColor(this@HomeActivity, R.color.jungle_lime))
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }

            colTexto.addView(tvHitoTitulo)
            colTexto.addView(tvHitoPremio)

            val btnReclamar = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dpToPx(48)
                )
                minWidth = dpToPx(98)
                setPadding(dpToPx(10), 0, dpToPx(10), dpToPx(4))
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                when {
                    yaReclamado -> {
                        text = "Reclamado ✓"
                        isEnabled = false
                        setBackgroundResource(R.drawable.btn_arcade_green)
                        setTextColor(Color.WHITE)
                    }
                    alcanzable -> {
                        text = "RECLAMAR"
                        isEnabled = true
                        setBackgroundResource(R.drawable.btn_arcade_orange)
                        setTextColor(Color.WHITE)
                        aplicarReboteTactil()
                        setOnClickListener {
                            reclamarRecompensaPase(hito)
                            text = "Reclamado ✓"
                            isEnabled = false
                            setBackgroundResource(R.drawable.btn_arcade_green)
                        }
                    }
                    else -> {
                        text = "Faltan ${hito.estrellasRequeridas - totalEstrellas}★"
                        isEnabled = false
                        setBackgroundResource(R.drawable.btn_arcade_slate)
                        setTextColor(ContextCompat.getColor(this@HomeActivity, R.color.jungle_muted_text))
                    }
                }
            }

            fila.addView(colTexto)
            fila.addView(btnReclamar)
            layoutHitos.addView(fila)
        }

        GameJuice.mostrarDialogoConJuice(dialog, view)
    }

    private fun reclamarRecompensaPase(hito: RecompensaPase) {
        if (paseReclamados.contains(hito.id)) return
        paseReclamados.add(hito.id)
        PrefsHelper.marcarRecompensaPaseReclamada(this, hito.id)
        monedasActuales += hito.monedasRecompensa
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "💰 $monedasActuales"
        soundManager.playCoin()

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                val docRef = db.collection("jugadores").document(userId)
                docRef.update(
                    mapOf(
                        "monedas" to FieldValue.increment(hito.monedasRecompensa),
                        "pase_reclamados" to FieldValue.arrayUnion(hito.id)
                    )
                ).addOnFailureListener {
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
        val btnInfinito = findViewById<Button>(R.id.btnJugarInfinito)
        btnInfinito.aplicarReboteTactil()
        btnInfinito.setOnClickListener {
            val intentInfinito = Intent(this, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_MODO_JUEGO, ModoJuego.INFINITO.name)
            }
            startActivity(intentInfinito)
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

        val btnGuardar = findViewById<Button>(R.id.btnGuardarNombre)
        btnGuardar.aplicarReboteTactil()
        btnGuardar.setOnClickListener {
            validarYGuardarAlias()
        }

        leaderboardAdapter = LeaderboardAdapter(auth.currentUser?.uid)
        rvTopJugadores.layoutManager = LinearLayoutManager(this)
        rvTopJugadores.adapter = leaderboardAdapter

        val btnRefrescar = findViewById<Button>(R.id.btnRefrescarTop)
        btnRefrescar.aplicarReboteTactil()
        btnRefrescar.setOnClickListener {
            cargarTopJugadores()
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
                        cargarTopJugadores()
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

    private fun cargarTopJugadores() {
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
                    pbLeaderboard.visibility = View.GONE
                    val lista = querySnapshot.documents.mapNotNull { doc ->
                        val record = doc.getLong("recordInfinito") ?: 0L
                        if (record <= 0L) return@mapNotNull null
                        val aliasDoc = doc.getString("nombre_jugador")?.takeIf { it.isNotBlank() }
                            ?: "Cazador #${doc.id.take(4).uppercase()}"
                        TopJugadorItem(doc.id, aliasDoc, record)
                    }

                    if (lista.isEmpty()) {
                        tvEmptyLeaderboard.text = "Aún no hay récords registrados. ¡Sé el primero en jugar Modo Infinito!"
                        tvEmptyLeaderboard.visibility = View.VISIBLE
                        leaderboardAdapter.submitList(emptyList())
                    } else {
                        tvEmptyLeaderboard.visibility = View.GONE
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

    // --- 4. PESTAÑA TIENDA (CONSUMIBLES Y SKINS DE MEOWL CON CONFIRMACIÓN ESTILIZADA) ---
    private fun configurarTienda() {
        val btnRaid = findViewById<Button>(R.id.btnComprarRaid)
        btnRaid.aplicarReboteTactil()
        btnRaid.setOnClickListener {
            confirmarCompraHerramienta("raid", "Spray RAID (+1 carga)", 15L)
        }

        val btnMatamoscas = findViewById<Button>(R.id.btnComprarMatamoscas)
        btnMatamoscas.aplicarReboteTactil()
        btnMatamoscas.setOnClickListener {
            confirmarCompraHerramienta("matamoscas", "Matamoscas (+1 carga)", 30L)
        }

        actualizarSkinsMeowlUI()
    }

    private fun confirmarCompraHerramienta(item: String, nombreVisible: String, costo: Long) {
        if (monedasActuales < costo) {
            Toast.makeText(this, "❌ Monedas insuficientes. ¡Juega para ganar más!", Toast.LENGTH_SHORT).show()
            return
        }

        val saldoRestante = monedasActuales - costo
        GameJuice.mostrarDialogoConfirmacion(
            context = this,
            titulo = "Confirmar compra",
            mensaje = "¿Seguro que deseas comprar $nombreVisible por $costo monedas?",
            textoConfirmar = "Sí, comprar",
            estilo = EstiloConfirmacion.COMPRA,
            chipDestacado = "💰 Saldo restante: $saldoRestante monedas"
        ) {
            comprarHerramienta(item, costo)
        }
    }

    private fun comprarHerramienta(item: String, costo: Long) {
        if (monedasActuales < costo) {
            Toast.makeText(this, "❌ Monedas insuficientes. ¡Juega para ganar más!", Toast.LENGTH_SHORT).show()
            return
        }

        // Actualización local inmediata para modo offline y respuesta instantánea
        monedasActuales -= costo
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "💰 $monedasActuales"
        if (item == "raid") {
            stockRaid++
            PrefsHelper.setStockHerramientaLocal(this, "raid", stockRaid.toInt())
            tvStockRaid.text = "En inventario: $stockRaid"
        } else {
            stockMatamoscas++
            PrefsHelper.setStockHerramientaLocal(this, "matamoscas", stockMatamoscas.toInt())
            tvStockMatamoscas.text = "En inventario: $stockMatamoscas"
        }
        soundManager.playCoin()

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                val docRef = db.collection("jugadores").document(userId)
                docRef.update(
                    "monedas", FieldValue.increment(-costo),
                    "inventario_herramientas.$item", FieldValue.increment(1)
                ).addOnSuccessListener {
                    Toast.makeText(this, "¡Compra exitosa! Carga agregada a tu inventario.", Toast.LENGTH_SHORT).show()
                }.addOnFailureListener {
                    mostrarAvisoOfflineUnaVez()
                }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        } else {
            mostrarAvisoOfflineUnaVez()
        }
    }

    private fun actualizarSkinsMeowlUI() {
        layoutSkinsContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)

        for (skin in catalogoSkinsMeowl) {
            val itemView = inflater.inflate(R.layout.item_skin_meowl, layoutSkinsContainer, false)
            val ivPreview = itemView.findViewById<ImageView>(R.id.ivSkinPreview)
            val tvNombre = itemView.findViewById<TextView>(R.id.tvSkinNombre)
            val tvDesc = itemView.findViewById<TextView>(R.id.tvSkinDescripcion)
            val btnAccion = itemView.findViewById<Button>(R.id.btnAccionSkin)
            val card = itemView.findViewById<MaterialCardView>(R.id.cardSkinItem)

            tvNombre.text = skin.nombre
            tvDesc.text = skin.descripcion
            PrefsHelper.aplicarSkinMeowl(this, ivPreview, skin.id)

            val esPropia = skinsMeowlDesbloqueadas.contains(skin.id)
            val estaEquipada = skinMeowlEquipada == skin.id

            when {
                estaEquipada -> {
                    btnAccion.text = "Equipado ✓"
                    btnAccion.isEnabled = false
                    btnAccion.setBackgroundResource(R.drawable.btn_arcade_green)
                    btnAccion.setTextColor(Color.WHITE)
                    card.strokeColor = ContextCompat.getColor(this, R.color.jungle_lime)
                    card.strokeWidth = dpToPx(2)
                }
                esPropia -> {
                    btnAccion.text = "EQUIPAR"
                    btnAccion.isEnabled = true
                    btnAccion.setBackgroundResource(R.drawable.btn_arcade_cyan)
                    btnAccion.setTextColor(ContextCompat.getColor(this, R.color.jungle_navy))
                    card.strokeColor = ContextCompat.getColor(this, R.color.jungle_meadow)
                    card.strokeWidth = dpToPx(2)
                    btnAccion.aplicarReboteTactil()
                    btnAccion.setOnClickListener {
                        equiparSkinMeowl(skin)
                    }
                }
                else -> {
                    btnAccion.text = "💰 ${skin.costo}"
                    btnAccion.isEnabled = true
                    btnAccion.setBackgroundResource(R.drawable.btn_arcade_orange)
                    btnAccion.setTextColor(Color.WHITE)
                    card.strokeColor = ContextCompat.getColor(this, R.color.jungle_slate)
                    card.strokeWidth = dpToPx(2)
                    btnAccion.aplicarReboteTactil()
                    btnAccion.setOnClickListener {
                        confirmarCompraSkinMeowl(skin)
                    }
                }
            }

            layoutSkinsContainer.addView(itemView)
        }
    }

    private fun confirmarCompraSkinMeowl(skin: SkinMeowlConfig) {
        if (monedasActuales < skin.costo) {
            Toast.makeText(
                this,
                "❌ Monedas insuficientes (necesitas ${skin.costo} monedas).",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val saldoRestante = monedasActuales - skin.costo
        GameJuice.mostrarDialogoConfirmacion(
            context = this,
            titulo = "Confirmar compra de skin",
            mensaje = "¿Seguro que deseas comprar ${skin.nombre} por ${skin.costo} monedas?",
            textoConfirmar = "Sí, comprar",
            estilo = EstiloConfirmacion.COMPRA,
            chipDestacado = "💰 Saldo restante: $saldoRestante monedas"
        ) {
            comprarSkinMeowl(skin)
        }
    }

    private fun comprarSkinMeowl(skin: SkinMeowlConfig) {
        if (monedasActuales < skin.costo) {
            Toast.makeText(
                this,
                "❌ Monedas insuficientes (necesitas ${skin.costo} monedas).",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // Actualización local inmediata (funciona incluso en modo sin conexión)
        monedasActuales -= skin.costo
        PrefsHelper.setMonedasLocal(this, monedasActuales)
        tvHomeMonedas.text = "💰 $monedasActuales"
        skinsMeowlDesbloqueadas.add(skin.id)
        skinMeowlEquipada = skin.id
        PrefsHelper.desbloquearSkinMeowl(this, skin.id)
        PrefsHelper.setSkinMeowlEquipada(this, skin.id)
        actualizarAvatarYSkin()
        actualizarSkinsMeowlUI()
        soundManager.playCoin()

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null }
        if (userId != null) {
            try {
                val docRef = db.collection("jugadores").document(userId)
                docRef.update(
                    mapOf(
                        "monedas" to FieldValue.increment(-skin.costo),
                        "skins_meowl_desbloqueadas" to FieldValue.arrayUnion(skin.id),
                        "skin_meowl_equipada" to skin.id
                    )
                ).addOnSuccessListener {
                    Toast.makeText(this, "✨ ¡${skin.nombre} comprada y equipada!", Toast.LENGTH_SHORT).show()
                }.addOnFailureListener {
                    mostrarAvisoOfflineUnaVez()
                }
            } catch (_: Throwable) {
                mostrarAvisoOfflineUnaVez()
            }
        } else {
            mostrarAvisoOfflineUnaVez()
        }
    }

    private fun equiparSkinMeowl(skin: SkinMeowlConfig) {
        skinMeowlEquipada = skin.id
        PrefsHelper.setSkinMeowlEquipada(this, skin.id)
        actualizarAvatarYSkin()
        actualizarSkinsMeowlUI()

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
        PrefsHelper.aplicarSkinMeowl(this, ivAvatar, skinMeowlEquipada)
        PrefsHelper.aplicarSkinMeowl(this, ivMeowlMapa, skinMeowlEquipada)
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

                    PrefsHelper.setMonedasLocal(this, monedasActuales)
                    PrefsHelper.setExpLocal(this, exp)
                    PrefsHelper.guardarRecordInfinitoLocal(this, recordInfinitoActual)

                    tvNivelUsuario.text = "Nivel: $nivel (Exp: $exp/100)"
                    tvHomeMonedas.text = "💰 $monedasActuales"
                    tvRecordInfinito.text = "Récord Personal: $recordInfinitoActual pts"

                    // Alias sincronizado
                    val nombreNube = snapshot.getString("nombre_jugador")
                    if (!nombreNube.isNullOrBlank()) {
                        aliasActual = nombreNube
                        PrefsHelper.setNombreJugador(this, nombreNube)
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
                    PrefsHelper.setStockHerramientaLocal(this, "raid", stockRaid.toInt())
                    PrefsHelper.setStockHerramientaLocal(this, "matamoscas", stockMatamoscas.toInt())
                    tvStockRaid.text = "En inventario: $stockRaid"
                    tvStockMatamoscas.text = "En inventario: $stockMatamoscas"

                    // Estrellas por nivel (sincronizadas entre Firestore y SharedPreferences)
                    val estrellasMap = snapshot.get("estrellas_por_nivel") as? Map<*, *>
                    if (estrellasMap != null) {
                        for (nivelCfg in RepositorioNiveles.niveles) {
                            val nube = (estrellasMap[nivelCfg.id.toString()] as? Number)?.toInt() ?: 0
                            val local = PrefsHelper.obtenerEstrellasNivel(this, nivelCfg.id)
                            val mejor = maxOf(nube, local)
                            estrellasPorNivel[nivelCfg.id] = mejor
                            if (mejor > local) {
                                PrefsHelper.guardarEstrellasNivel(this, nivelCfg.id, mejor)
                            }
                        }
                    }

                    // Recompensas del Pase Mensual reclamadas
                    val paseNube = snapshot.get("pase_reclamados") as? List<*>
                    paseNube?.filterIsInstance<String>()?.forEach {
                        paseReclamados.add(it)
                        PrefsHelper.marcarRecompensaPaseReclamada(this, it)
                    }

                    // Skins de Meowl desbloqueadas y equipada
                    val skinsNube = snapshot.get("skins_meowl_desbloqueadas") as? List<*>
                    skinsNube?.filterIsInstance<String>()?.forEach {
                        skinsMeowlDesbloqueadas.add(it)
                        PrefsHelper.desbloquearSkinMeowl(this, it)
                    }
                    val skinEquipadaNube = snapshot.getString("skin_meowl_equipada")
                    if (!skinEquipadaNube.isNullOrBlank()) {
                        skinMeowlEquipada = skinEquipadaNube
                        PrefsHelper.setSkinMeowlEquipada(this, skinEquipadaNube)
                    }

                    actualizarVisualesMapa()
                    if (meowlPosicionado && !animandoMeowl) {
                        mapaCanvas.post {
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

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}

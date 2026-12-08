package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PorterDuff
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.niklan.moskiller.GameJuice.aplicarReboteTactil
import java.util.Random
import kotlin.math.atan2
import kotlin.math.cos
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
        var wingPhase: Float = 0f,
        var hitAnimUntilMs: Long = 0L,
        var isSquished: Boolean = false,
        val spawnTime: Long = System.currentTimeMillis()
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
    private lateinit var ivFondoCombate: ImageView
    private lateinit var tvPuntaje: TextView
    private lateinit var tvTiempo: TextView
    private lateinit var tvMetaJuego: TextView
    private lateinit var layoutVidas: LinearLayout
    private lateinit var ivVidas: List<ImageView>
    private lateinit var contenedor: FrameLayout
    private lateinit var ivMeowl: ImageView
    private lateinit var overlayRaidCloud: ImageView
    private lateinit var overlayVeneno: FrameLayout
    private lateinit var overlayDanio: View

    private lateinit var btnRaid: Button
    private lateinit var btnMatamoscas: Button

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
    private val mosquitoList = mutableListOf<MosquitoEntity>()

    private var vibrator: Vibrator? = null
    private lateinit var soundManager: SoundManager
    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private var avisoOfflineMostrado = false

    // Loop de físicas de vuelo continuo (~50 FPS = 20ms)
    private val flightTickRunnable = object : Runnable {
        override fun run() {
            if (juegoActivo && !partidaTerminada) {
                actualizarFisicasMosquitos()
                handler.postDelayed(this, 20L)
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
                Toast.makeText(
                    this@GameActivity,
                    "¡Oleada $oleadaInfinito! Mayor velocidad",
                    Toast.LENGTH_SHORT
                ).show()
            }

            handler.postDelayed(this, 1000L)
        }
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
        soundManager = SoundManager(this)
        inicializarVibrador()
        cargarConfiguracionNivel()
        enlazarVistas()

        // Cargar inventario local inmediato como respaldo offline
        cantRaid = PrefsHelper.getStockHerramientaLocal(this, "raid")
        cantMatamoscas = PrefsHelper.getStockHerramientaLocal(this, "matamoscas")
        actualizarBotonHerramientas()

        configurarOverlayVeneno()
        configurarHerramientas()
        cargarInventarioFirebase()

        // Escenario ilustrado: día en niveles 1-5, noche en Nivel 6 Especial y Modo Infinito
        val esEscenarioNoche = (modoJuego == ModoJuego.INFINITO) || nivelConfig.esEspecial || (nivelConfig.id == 6)
        ivFondoCombate.setImageResource(
            if (esEscenarioNoche) R.drawable.bg_combate_noche else R.drawable.bg_combate_dia
        )

        // Configuración inicial del HUD según el modo
        actualizarHUDVidas()
        actualizarHUDMeta()
        tvPuntaje.text = "Puntos: $puntaje"

        if (modoJuego == ModoJuego.DEFENSA) {
            ivMeowl.visibility = View.VISIBLE
            PrefsHelper.aplicarSkinMeowl(this, ivMeowl)
        } else {
            ivMeowl.visibility = View.GONE
        }

        val btnPausa = findViewById<ImageButton>(R.id.btnPausa)
        btnPausa.aplicarReboteTactil()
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
        ivFondoCombate = findViewById(R.id.ivFondoCombate)
        tvPuntaje = findViewById(R.id.tvPuntajeJuego)
        tvTiempo = findViewById(R.id.tvTiempo)
        tvMetaJuego = findViewById(R.id.tvMetaJuego)
        layoutVidas = findViewById(R.id.layoutVidas)
        ivVidas = listOf(
            findViewById(R.id.ivVida1),
            findViewById(R.id.ivVida2),
            findViewById(R.id.ivVida3)
        )
        contenedor = findViewById(R.id.contenedorJuego)
        ivMeowl = findViewById(R.id.ivMeowl)
        overlayRaidCloud = findViewById(R.id.overlayRaidCloud)
        overlayVeneno = findViewById(R.id.overlayVeneno)
        overlayDanio = findViewById(R.id.overlayDanio)

        btnRaid = findViewById(R.id.btnRaid)
        btnMatamoscas = findViewById(R.id.btnMatamoscas)
    }

    private fun iniciarBuclesDeJuego() {
        detenerBucles()
        juegoActivo = true

        if (modoJuego == ModoJuego.INFINITO) {
            tvTiempo.text = "Tiempo: ${segundosInfinito}s"
            handler.postDelayed(infinitoTickRunnable, 1000L)
        } else {
            iniciarTemporizador(milisegundosRestantes)
        }

        handler.postDelayed(spawnRunnable, 700L)
        handler.post(flightTickRunnable)
    }

    private fun detenerBucles() {
        timer?.cancel()
        timer = null
        handler.removeCallbacksAndMessages(null)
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
        overlayDanio.animate().cancel()
        overlayDanio.visibility = View.VISIBLE
        overlayDanio.alpha = 0.65f
        overlayDanio.animate()
            .alpha(0f)
            .setDuration(320L)
            .withEndAction {
                overlayDanio.visibility = View.GONE
            }

        if (parpadearMeowl && ivMeowl.visibility == View.VISIBLE) {
            ivMeowl.setColorFilter(Color.argb(150, 255, 23, 68), PorterDuff.Mode.SRC_ATOP)
            ivMeowl.animate().cancel()
            ivMeowl.animate()
                .scaleX(0.86f)
                .scaleY(0.86f)
                .setDuration(90L)
                .withEndAction {
                    ivMeowl.clearColorFilter()
                    ivMeowl.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(120L)
                }
        }
    }

    private fun ejecutarScreenShake() {
        if (!PrefsHelper.isEfectosActivos(this)) return
        contenedor.animate().cancel()
        contenedor.animate()
            .translationX(25f)
            .setDuration(50)
            .withEndAction {
                contenedor.animate()
                    .translationX(-25f)
                    .setDuration(50)
                    .withEndAction {
                        contenedor.animate().translationX(0f).setDuration(50)
                    }
            }
    }

    // --- GESTIÓN DE GAS VENENOSO (DESLIZAR PARA LIMPIAR MÁS RÁPIDO) ---
    @SuppressLint("ClickableViewAccessibility")
    private fun configurarOverlayVeneno() {
        val distanciaParaLimpiar = dpToPx(180).toFloat()

        overlayVeneno.setOnTouchListener { _, event ->
            if (!venenoActivo) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    ultimoTouchX = event.x
                    ultimoTouchY = event.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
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
        overlayVeneno.animate().cancel()

        venenoActivo = true
        venenoSwipeAcumulado = 0f
        overlayVeneno.visibility = View.VISIBLE
        overlayVeneno.alpha = 0.88f
        vibrarImpacto(110)
        soundManager.playPoison()

        handler.postDelayed(venenoDismissRunnable, DURACION_VENENO_MS)
    }

    private fun ocultarGasVenenoso() {
        if (!venenoActivo) return
        venenoActivo = false
        overlayVeneno.animate().cancel()
        overlayVeneno.animate()
            .alpha(0f)
            .setDuration(220L)
            .withEndAction {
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
        btnRaid.text = "💨 RAID ($cantRaid)"
        btnMatamoscas.text = "⚡ MATAMOSCAS ($cantMatamoscas)"
    }

    private fun configurarHerramientas() {
        btnRaid.aplicarReboteTactil()
        btnMatamoscas.aplicarReboteTactil()

        btnRaid.setOnClickListener {
            if (!juegoActivo || partidaTerminada) return@setOnClickListener
            if (cantRaid > 0) {
                usarRaidPoder()
            } else {
                Toast.makeText(this, "¡Sin cargas de RAID! Cómpralas en la tienda.", Toast.LENGTH_SHORT).show()
            }
        }

        btnMatamoscas.setOnClickListener {
            if (!juegoActivo || partidaTerminada) return@setOnClickListener
            if (cantMatamoscas > 0) {
                usarMatamoscasPoder()
            } else {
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
        overlayRaidCloud.animate().cancel()
        overlayRaidCloud.visibility = View.VISIBLE
        overlayRaidCloud.alpha = 0f
        overlayRaidCloud.scaleX = 0.5f
        overlayRaidCloud.scaleY = 0.5f

        overlayRaidCloud.animate()
            .alpha(0.85f)
            .scaleX(1.2f)
            .scaleY(1.2f)
            .setDuration(400)
            .withEndAction {
                overlayRaidCloud.animate()
                    .alpha(0f)
                    .setDuration(400)
                    .withEndAction {
                        overlayRaidCloud.visibility = View.GONE
                    }
            }

        // Elimina de forma segura a todos los mosquitos activos
        val copiados = ArrayList(mosquitoList)
        for (entity in copiados) {
            if (!entity.isSquished) {
                val bonus = if (entity.tipo == TipoMosquito.BLINDADO) 30 else 10
                aplastarMosquito(entity, puntosBonus = bonus, contarBaja = true)
            }
        }
    }

    private fun usarMatamoscasPoder() {
        cantMatamoscas--
        actualizarBotonHerramientas()
        descontarHerramientaFirebase("matamoscas")
        vibrarImpacto(150)
        ejecutarScreenShake()

        // Elimina mosquitos en pantalla con doble puntuación
        val copiados = ArrayList(mosquitoList)
        for (entity in copiados) {
            if (!entity.isSquished) {
                val bonus = if (entity.tipo == TipoMosquito.BLINDADO) 40 else 20
                aplastarMosquito(entity, puntosBonus = bonus, contarBaja = true)
            }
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
            }

            override fun onFinish() {
                milisegundosRestantes = 0L
                tvTiempo.text = "Tiempo: 0s"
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
        val anchoRef = if (contenedor.width > 0) contenedor.width else resources.displayMetrics.widthPixels
        val altoRef = if (contenedor.height > 0) contenedor.height else (resources.displayMetrics.heightPixels * 0.75f).toInt()

        // Tamaños en dp >= 48dp (cumplimiento estricto Ley de Fitts y nitidez de sprites ilustrados)
        val tamanoDp = when (tipo) {
            TipoMosquito.BLINDADO -> random.nextInt(10) + 84 // Más grande e imponente: 84dp - 93dp
            TipoMosquito.EXPLOSIVO -> random.nextInt(10) + 70 // 70dp - 79dp
            TipoMosquito.VENENOSO -> random.nextInt(10) + 66 // 66dp - 75dp
            TipoMosquito.BASE -> random.nextInt(12) + 62 // 62dp - 73dp
        }
        val tamanoPx = dpToPx(tamanoDp)

        val vistaPair = construirVistaMosquito(tipo, tamanoPx)
        val rootView = vistaPair.first
        val iconView = vistaPair.second

        var startX = 0f
        var startY = 0f
        val borde = random.nextInt(4)
        when (borde) {
            0 -> { startY = -tamanoPx.toFloat(); startX = random.nextInt(anchoRef.coerceAtLeast(1)).toFloat() }
            1 -> { startY = altoRef.toFloat(); startX = random.nextInt(anchoRef.coerceAtLeast(1)).toFloat() }
            2 -> { startX = -tamanoPx.toFloat(); startY = random.nextInt(altoRef.coerceAtLeast(1)).toFloat() }
            3 -> { startX = anchoRef.toFloat(); startY = random.nextInt(altoRef.coerceAtLeast(1)).toFloat() }
        }

        rootView.translationX = startX
        rootView.translationY = startY

        // Objetivo inicial según modo y tipo
        val (targetX, targetY) = calcularObjetivoInicial(tipo, borde, anchoRef, altoRef, tamanoPx)

        // Orientación horizontal inicial (sprites miran a la izquierda por defecto: vx > 0 -> scaleX = -1f)
        val dxInicial = targetX - startX
        iconView.scaleX = if (dxInicial > 0f) -1f else 1f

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
        val speed = (baseSpeed + random.nextFloat() * 4.5f) * factorTipo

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
            speed = speed,
            buzzPhase = random.nextFloat() * 6.28f,
            buzzFreq = 0.25f + random.nextFloat() * 0.2f,
            buzzAmp = if (modoJuego == ModoJuego.DEFENSA) 8f + random.nextFloat() * 10f else 14f + random.nextFloat() * 16f,
            sizePx = tamanoPx,
            wingPhase = random.nextFloat() * 6.28f
        )

        rootView.setOnClickListener {
            if (juegoActivo && !partidaTerminada && !entity.isSquished) {
                manejarToqueMosquito(entity)
            }
        }

        mosquitoList.add(entity)
        contenedor.addView(rootView)
    }

    private fun construirVistaMosquito(tipo: TipoMosquito, tamanoPx: Int): Pair<View, ImageView> {
        val params = FrameLayout.LayoutParams(tamanoPx, tamanoPx)

        if (tipo == TipoMosquito.EXPLOSIVO) {
            val container = FrameLayout(this).apply {
                layoutParams = params
                setBackgroundResource(R.drawable.bg_explosive_warning)
                val pad = dpToPx(5)
                setPadding(pad, pad, pad, pad)
                contentDescription = "Mosquito explosivo peligroso"
            }

            val icon = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageResource(R.drawable.sprite_mosquito_explosivo)
                clearColorFilter()
            }

            val badgeSize = dpToPx(20)
            val warningBadge = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.END)
                setImageResource(R.drawable.ic_warning_badge)
            }

            container.addView(icon)
            container.addView(warningBadge)
            return Pair(container, icon)
        }

        val iconView = ImageView(this).apply {
            layoutParams = params
            scaleType = ImageView.ScaleType.FIT_CENTER
            clearColorFilter()
            when (tipo) {
                TipoMosquito.BLINDADO -> {
                    setImageResource(R.drawable.sprite_mosquito_blindado)
                    contentDescription = "Mosquito blindado"
                }
                TipoMosquito.VENENOSO -> {
                    setImageResource(R.drawable.sprite_mosquito_venenoso)
                    contentDescription = "Mosquito venenoso"
                }
                TipoMosquito.BASE -> {
                    setImageResource(R.drawable.sprite_mosquito_base)
                    contentDescription = "Mosquito"
                }
                else -> {
                    setImageResource(R.drawable.sprite_mosquito_base)
                }
            }
        }
        return Pair(iconView, iconView)
    }

    private fun calcularObjetivoInicial(
        tipo: TipoMosquito,
        bordeOrigen: Int,
        anchoRef: Int,
        altoRef: Int,
        tamanoPx: Int
    ): Pair<Float, Float> {
        if (modoJuego == ModoJuego.DEFENSA && tipo != TipoMosquito.EXPLOSIVO) {
            val centroX = (anchoRef / 2f) - (tamanoPx / 2f)
            val centroY = (altoRef / 2f) - (tamanoPx / 2f)
            return Pair(centroX, centroY)
        }

        // En DEFENSA, el EXPLOSIVO cruza por un lateral para que el jugador pueda dejarlo pasar
        if (modoJuego == ModoJuego.DEFENSA && tipo == TipoMosquito.EXPLOSIVO) {
            val margen = dpToPx(24)
            return when (bordeOrigen) {
                0 -> Pair(if (random.nextBoolean()) margen.toFloat() else (anchoRef - tamanoPx - margen).toFloat(), altoRef.toFloat() + tamanoPx)
                1 -> Pair(if (random.nextBoolean()) margen.toFloat() else (anchoRef - tamanoPx - margen).toFloat(), -tamanoPx.toFloat())
                2 -> Pair(anchoRef.toFloat() + tamanoPx, if (random.nextBoolean()) margen.toFloat() else (altoRef - tamanoPx - margen).toFloat())
                else -> Pair(-tamanoPx.toFloat(), if (random.nextBoolean()) margen.toFloat() else (altoRef - tamanoPx - margen).toFloat())
            }
        }

        val tx = random.nextInt((anchoRef - tamanoPx).coerceAtLeast(10)).toFloat()
        val ty = random.nextInt((altoRef - tamanoPx).coerceAtLeast(10)).toFloat()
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
                    // Preservar orientación horizontal actual durante el rebote y destello breve (sin tinte permanente)
                    val dirX = if (entity.iconView.scaleX < 0f) -1f else 1f
                    entity.hitAnimUntilMs = System.currentTimeMillis() + 200L
                    entity.view.animate().cancel()
                    entity.view.animate()
                        .scaleX(dirX * 1.22f)
                        .scaleY(0.82f)
                        .setDuration(75L)
                        .withEndAction {
                            entity.view.animate()
                                .scaleX(dirX)
                                .scaleY(1.0f)
                                .setDuration(95L)
                        }

                    // Destello breve de impacto que se limpia automáticamente en 120ms
                    entity.iconView.setColorFilter(
                        Color.argb(145, 0xFF, 0xF5, 0xCC),
                        PorterDuff.Mode.SRC_ATOP
                    )
                    entity.iconView.postDelayed({
                        if (!entity.isSquished) {
                            entity.iconView.clearColorFilter()
                        }
                    }, 120L)
                    mostrarTextoFlotante(entity.posX, entity.posY, "HP ${entity.hp}/${entity.maxHp}", Color.parseColor("#FFE082"))
                } else {
                    aplastarMosquito(entity, puntosBonus = 30, contarBaja = true)
                    reponerMosquitoSiCorresponde()
                }
            }

            TipoMosquito.VENENOSO -> {
                entity.isSquished = true
                entity.view.setOnClickListener(null)
                mostrarTextoFlotante(entity.posX, entity.posY, "¡VENENO!", Color.parseColor("#CCFF00"))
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
        entity.view.setOnClickListener(null)

        soundManager.playExplosion()
        ejecutarScreenShake()
        mostrarTextoFlotante(entity.posX, entity.posY, "¡BOOM! -1", Color.parseColor("#FF2A5F"))

        entity.iconView.setImageResource(R.drawable.ic_mosquito_squished)
        entity.view.animate()
            .scaleX(1.75f)
            .scaleY(1.75f)
            .alpha(0f)
            .setDuration(240L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    contenedor.removeView(entity.view)
                    mosquitoList.remove(entity)
                }
            })

        perderVida(parpadearMeowl = false, esExplosion = true)
    }

    private fun aplastarMosquito(
        entity: MosquitoEntity,
        puntosBonus: Int = 10,
        contarBaja: Boolean = true
    ) {
        if (entity.isSquished) return
        entity.isSquished = true

        vibrarImpacto(35)
        soundManager.playSquish()
        entity.view.setOnClickListener(null)

        // Actualizar puntuación
        puntaje += puntosBonus
        tvPuntaje.text = "Puntos: $puntaje"

        // Dejar mancha roja o verde semi-transparente con fade-out de 2.5s al morir BASE
        if (entity.tipo == TipoMosquito.BASE) {
            crearManchaMuerte(entity.view.translationX, entity.view.translationY, entity.sizePx)
        }

        // Cambiar gráfico a vector aplastado
        entity.iconView.clearColorFilter()
        entity.iconView.setImageResource(R.drawable.ic_mosquito_squished)

        mostrarTextoFlotante(entity.posX, entity.posY, "+$puntosBonus", Color.parseColor("#FFD700"))
        animarYRemoverMosquito(entity)

        // Registrar baja y comprobar meta del nivel
        if (contarBaja) {
            bajasActuales++
            actualizarHUDMeta()

            if (modoJuego != ModoJuego.INFINITO &&
                nivelConfig.metaBajas > 0 &&
                bajasActuales >= nivelConfig.metaBajas
            ) {
                finalizarPartida(victoria = true)
            }
        }
    }

    private fun crearManchaMuerte(x: Float, y: Float, sizePx: Int) {
        val mancha = ImageView(this).apply {
            setImageResource(R.drawable.ic_splat_stain)
            val colorMancha = if (random.nextBoolean()) {
                Color.parseColor("#C0392B") // Rojo sangre
            } else {
                Color.parseColor("#2ECC71") // Verde insecto
            }
            setColorFilter(colorMancha, PorterDuff.Mode.SRC_IN)
            alpha = 0.55f
            layoutParams = FrameLayout.LayoutParams(sizePx, sizePx)
            translationX = x
            translationY = y
            rotation = random.nextFloat() * 360f
            isClickable = false
            isFocusable = false
        }

        // Añadir al fondo del contenedor para no obstruir clics en mosquitos activos
        contenedor.addView(mancha, 0)

        mancha.animate()
            .alpha(0f)
            .setDuration(DURACION_MANCHA_MS)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    contenedor.removeView(mancha)
                }
            })
    }

    private fun animarYRemoverMosquito(entity: MosquitoEntity) {
        val dirX = if (entity.view === entity.iconView && entity.iconView.scaleX < 0f) -1f else 1f
        entity.view.animate()
            .scaleX(dirX * 1.3f)
            .scaleY(1.3f)
            .alpha(0.9f)
            .setDuration(120L)
            .withEndAction {
                entity.view.animate()
                    .scaleX(dirX * 0.2f)
                    .scaleY(0.2f)
                    .alpha(0f)
                    .setDuration(180L)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            contenedor.removeView(entity.view)
                            mosquitoList.remove(entity)
                        }
                    })
            }
    }

    private fun mostrarTextoFlotante(x: Float, y: Float, texto: String, color: Int) {
        val tv = TextView(this).apply {
            text = texto
            setTextColor(color)
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setShadowLayer(4f, 1f, 1f, Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            translationX = x
            translationY = y
        }

        contenedor.addView(tv)

        tv.animate()
            .translationY(y - 90f)
            .alpha(0f)
            .setDuration(600L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    contenedor.removeView(tv)
                }
            })
    }

    // --- MOTOR DE FÍSICAS (~50 FPS) ---
    private fun actualizarFisicasMosquitos() {
        if (!juegoActivo || partidaTerminada) return

        val anchoRef = if (contenedor.width > 0) contenedor.width else resources.displayMetrics.widthPixels
        val altoRef = if (contenedor.height > 0) contenedor.height else (resources.displayMetrics.heightPixels * 0.75f).toInt()

        val meowlCenterX = if (ivMeowl.width > 0) ivMeowl.x + ivMeowl.width / 2f else anchoRef / 2f
        val meowlCenterY = if (ivMeowl.height > 0) ivMeowl.y + ivMeowl.height / 2f else altoRef / 2f
        val meowlRadio = (if (ivMeowl.width > 0) ivMeowl.width else dpToPx(104)) * 0.42f
        val ahoraMs = System.currentTimeMillis()

        val copiados = ArrayList(mosquitoList)
        for (entity in copiados) {
            if (entity.isSquished) continue

            // 1. Escapatoria por tiempo
            val tiempoVida = System.currentTimeMillis() - entity.spawnTime
            val limiteVida = if (entity.tipo == TipoMosquito.EXPLOSIVO) 8500L else 12000L
            if (tiempoVida > limiteVida) {
                entity.isSquished = true
                entity.view.setOnClickListener(null)

                // En modo INFINITO, si un mosquito normal/blindado escapa sin ser cazado resta 1 vida
                val castigarEscape = modoJuego == ModoJuego.INFINITO &&
                    (entity.tipo == TipoMosquito.BASE || entity.tipo == TipoMosquito.BLINDADO)

                entity.view.animate()
                    .alpha(0f)
                    .setDuration(250L)
                    .withEndAction {
                        contenedor.removeView(entity.view)
                        mosquitoList.remove(entity)
                    }

                if (castigarEscape) {
                    mostrarTextoFlotante(
                        (anchoRef * 0.35f),
                        (altoRef * 0.25f),
                        "¡Escapó! -1",
                        Color.parseColor("#FF5252")
                    )
                    perderVida(parpadearMeowl = false)
                }
                continue
            }

            // 2. Actualizar objetivo
            if (modoJuego == ModoJuego.DEFENSA && entity.tipo != TipoMosquito.EXPLOSIVO) {
                entity.targetX = meowlCenterX - entity.sizePx / 2f
                entity.targetY = meowlCenterY - entity.sizePx / 2f
            }

            val dx = entity.targetX - entity.posX
            val dy = entity.targetY - entity.posY
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()

            // Re-enrutar en ATAQUE / INFINITO cuando llega a su destino o por azar
            if (modoJuego != ModoJuego.DEFENSA) {
                if (dist < 30f || random.nextInt(120) == 0) {
                    entity.targetX = random.nextInt((anchoRef - entity.sizePx).coerceAtLeast(10)).toFloat()
                    entity.targetY = random.nextInt((altoRef - entity.sizePx).coerceAtLeast(10)).toFloat()
                }
            } else if (entity.tipo == TipoMosquito.EXPLOSIVO && dist < 30f) {
                // El explosivo terminó de cruzar la pantalla sin ser tocado: despawn seguro
                entity.isSquished = true
                entity.view.setOnClickListener(null)
                contenedor.removeView(entity.view)
                mosquitoList.remove(entity)
                continue
            }

            // 3. Vector de velocidad, orientación horizontal natural y movimiento vivo (~50 FPS)
            val angle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
            val vx = cos(angle.toDouble()).toFloat() * entity.speed
            val vy = sin(angle.toDouble()).toFloat() * entity.speed
            val perpX = -sin(angle.toDouble()).toFloat()
            val perpY = cos(angle.toDouble()).toFloat()

            entity.buzzPhase += entity.buzzFreq
            entity.wingPhase += 0.58f
            val wiggle = sin(entity.buzzPhase.toDouble()).toFloat() * entity.buzzAmp

            entity.posX += vx
            entity.posY += vy

            val renderX = entity.posX + perpX * wiggle
            val renderY = entity.posY + perpY * wiggle

            // Los 4 sprites miran a la izquierda por defecto: si vx > 0 -> scaleX = -1f
            val dirScaleX = if (vx > 0f) -1f else 1f
            if (ahoraMs >= entity.hitAnimUntilMs) {
                entity.iconView.scaleX = dirScaleX
                // Ligero aleteo continuo en scaleY
                val aleteoScaleY = 1.0f + sin(entity.wingPhase.toDouble()).toFloat() * 0.055f
                entity.iconView.scaleY = aleteoScaleY
            }

            // Inclinación sutil por desplazamiento vertical (-14f a 14f) coherente con scaleX + vaivén suave
            val normVy = (vy / entity.speed.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val pitchVertical = (-normVy * 14f * dirScaleX).coerceIn(-14f, 14f)
            val vaivenRotacion = sin(entity.buzzPhase.toDouble()).toFloat() * 2.8f
            entity.iconView.rotation = (pitchVertical + vaivenRotacion).coerceIn(-16.5f, 16.5f)

            entity.view.translationX = renderX
            entity.view.translationY = renderY

            // 4. Colisión con Meowl en modo DEFENSA
            if (modoJuego == ModoJuego.DEFENSA && entity.tipo != TipoMosquito.EXPLOSIVO) {
                val mosqCenterX = renderX + entity.sizePx / 2f
                val mosqCenterY = renderY + entity.sizePx / 2f
                val distMeowl = hypot(
                    (mosqCenterX - meowlCenterX).toDouble(),
                    (mosqCenterY - meowlCenterY).toDouble()
                ).toFloat()

                if (distMeowl < meowlRadio + entity.sizePx * 0.30f) {
                    entity.isSquished = true
                    entity.view.setOnClickListener(null)
                    contenedor.removeView(entity.view)
                    mosquitoList.remove(entity)
                    mostrarTextoFlotante(meowlCenterX - dpToPx(24), meowlCenterY - dpToPx(48), "¡Meowl herido!", Color.parseColor("#FF5252"))
                    perderVida(parpadearMeowl = true)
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

        val estrellas = if (victoria && vidas > 0) {
            vidas.coerceIn(1, 3)
        } else {
            0
        }

        if (modoJuego == ModoJuego.INFINITO) {
            guardarRecordInfinitoFirebase(puntaje)
        }

        val intentFin = Intent(this, GameOverActivity::class.java).apply {
            putExtra(EXTRA_PUNTAJE, puntaje)
            putExtra(EXTRA_ESTRELLAS, estrellas)
            putExtra(EXTRA_VICTORIA, victoria)
            putExtra(EXTRA_NIVEL_ID, nivelConfig.id)
            putExtra(EXTRA_MODO_JUEGO, modoJuego.name)
        }
        startActivity(intentFin)
        finish()
    }

    private fun guardarRecordInfinitoFirebase(puntajeFinal: Int) {
        PrefsHelper.guardarRecordInfinitoLocal(this, puntajeFinal.toLong())

        val userId = try { auth.currentUser?.uid } catch (_: Throwable) { null } ?: return
        try {
            val docRef = db.collection("jugadores").document(userId)

            docRef.get()
                .addOnSuccessListener { doc ->
                    val recordActual = doc.getLong("recordInfinito") ?: 0L
                    if (puntajeFinal > recordActual.toInt()) {
                        docRef.set(
                            mapOf("recordInfinito" to puntajeFinal),
                            SetOptions.merge()
                        ).addOnFailureListener {
                            mostrarAvisoOfflineUnaVez()
                        }
                    }
                }
                .addOnFailureListener {
                    mostrarAvisoOfflineUnaVez()
                }
        } catch (_: Throwable) {
            mostrarAvisoOfflineUnaVez()
        }
    }

    // --- MENÚ DE PAUSA ESTILIZADO CON CONFIRMACIONES 3D ---
    private fun mostrarMenuPausa() {
        if (partidaTerminada || dialogPausa?.isShowing == true) return
        pausaManual = true
        juegoActivo = false
        detenerBucles()

        val view = LayoutInflater.from(this).inflate(R.layout.layout_pause, null)
        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .setCancelable(false)
            .create()

        dialogPausa = dialog

        val btnReanudar = view.findViewById<Button>(R.id.btnReanudar)
        val btnReiniciar = view.findViewById<Button>(R.id.btnReiniciar)
        val btnAjustes = view.findViewById<Button>(R.id.btnAjustesPausa)
        val btnSalir = view.findViewById<Button>(R.id.btnSalirHome)

        btnReanudar.aplicarReboteTactil()
        btnReiniciar.aplicarReboteTactil()
        btnAjustes.aplicarReboteTactil()
        btnSalir.aplicarReboteTactil()

        btnReanudar.setOnClickListener {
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

        btnReiniciar.setOnClickListener {
            GameJuice.mostrarDialogoConfirmacion(
                context = this,
                titulo = "Reiniciar partida",
                mensaje = "¿Seguro que deseas reiniciar la partida? Perderás todo el puntaje y avance actual.",
                textoConfirmar = "Sí, reiniciar",
                estilo = EstiloConfirmacion.REINICIAR,
                chipDestacado = "Puntaje actual: $puntaje pts"
            ) {
                pausaManual = false
                dialog.dismiss()
                dialogPausa = null
                recreate()
            }
        }

        btnAjustes.setOnClickListener {
            PrefsHelper.mostrarDialogoAjustes(this)
        }

        btnSalir.setOnClickListener {
            GameJuice.mostrarDialogoConfirmacion(
                context = this,
                titulo = "Salir al menú",
                mensaje = "¿Seguro que deseas salir al menú principal? Perderás el avance y las recompensas de esta partida en curso.",
                textoConfirmar = "Sí, salir",
                estilo = EstiloConfirmacion.PELIGRO,
                chipDestacado = "Se perderán $puntaje pts"
            ) {
                pausaManual = false
                partidaTerminada = true
                dialog.dismiss()
                dialogPausa = null
                finish()
            }
        }

        GameJuice.mostrarDialogoConJuice(dialog, view)
    }

    // --- CICLO DE VIDA SEGURO (SIN MEMORY LEAKS NI CRASHES) ---
    override fun onPause() {
        super.onPause()
        juegoActivo = false
        detenerBucles()
        if (!partidaTerminada && !pausaManual) {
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
        detenerBucles()

        dialogPausa?.dismiss()
        dialogPausa = null

        overlayRaidCloud.animate().cancel()
        overlayVeneno.animate().cancel()
        overlayDanio.animate().cancel()
        ivMeowl.animate().cancel()
        contenedor.animate().cancel()
        for (entity in mosquitoList) {
            entity.view.animate().cancel()
        }
        mosquitoList.clear()
        soundManager.release()
    }
}

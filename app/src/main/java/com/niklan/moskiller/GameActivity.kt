package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Random
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class GameActivity : AppCompatActivity() {

    // --- DATA CLASS PARA FÍSICAS DE VUELO DE MOSQUITOS ---
    private data class MosquitoEntity(
        val view: ImageView,
        var posX: Float,
        var posY: Float,
        var targetX: Float,
        var targetY: Float,
        var speed: Float,
        var buzzPhase: Float,
        val buzzFreq: Float,
        val buzzAmp: Float,
        var isSquished: Boolean = false,
        val spawnTime: Long = System.currentTimeMillis()
    )

    private var puntaje = 0
    private lateinit var tvPuntaje: TextView
    private lateinit var tvTiempo: TextView
    private lateinit var contenedor: FrameLayout
    private lateinit var overlayRaidCloud: ImageView

    private lateinit var btnRaid: MaterialButton
    private lateinit var btnMatamoscas: MaterialButton

    private var cantRaid = 3
    private var cantMatamoscas = 1

    private val random = Random()
    private val handler = Handler(Looper.getMainLooper())
    private var juegoActivo = true

    private var timer: CountDownTimer? = null
    private var milisegundosRestantes: Long = 30000 // 30 segundos iniciales

    private val mosquitoList = mutableListOf<MosquitoEntity>()
    private val MAX_MOSQUITOES = 12 // Límite para fluidez total (60 FPS)

    private var vibrator: Vibrator? = null
    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth

    // Loop de físicas de vuelo continuo (50 FPS ~ 20ms)
    private val flightTickRunnable = object : Runnable {
        override fun run() {
            if (juegoActivo) {
                actualizarFisicasMosquitos()
                handler.postDelayed(this, 20L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        inicializarVibrador()

        // 1.3. HUD: Enlazamos componentes
        tvPuntaje = findViewById(R.id.tvPuntajeJuego)
        tvTiempo = findViewById(R.id.tvTiempo)
        contenedor = findViewById(R.id.contenedorJuego)
        overlayRaidCloud = findViewById(R.id.overlayRaidCloud)

        btnRaid = findViewById(R.id.btnRaid)
        btnMatamoscas = findViewById(R.id.btnMatamoscas)

        configurarHerramientas()
        cargarInventarioFirebase()

        // Iniciamos el ciclo de juego y las físicas
        iniciarTemporizador(milisegundosRestantes)
        iniciarGeneracionMosquitos()
        handler.post(flightTickRunnable)

        findViewById<ImageButton>(R.id.btnPausa).setOnClickListener {
            mostrarMenuPausa()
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

    private fun cargarInventarioFirebase() {
        val userId = auth.currentUser?.uid ?: return
        db.collection("jugadores").document(userId).get().addOnSuccessListener { doc ->
            if (doc.exists()) {
                val inventario = doc.get("inventario_herramientas") as? Map<*, *>
                cantRaid = (inventario?.get("raid") as? Long)?.toInt() ?: 3
                cantMatamoscas = (inventario?.get("matamoscas") as? Long)?.toInt() ?: 1
                actualizarBotonHerramientas()
            }
        }
    }

    private fun actualizarBotonHerramientas() {
        btnRaid.text = "RAID ($cantRaid)"
        btnMatamoscas.text = "MATAMOSCAS ($cantMatamoscas)"
    }

    private fun configurarHerramientas() {
        btnRaid.setOnClickListener {
            if (!juegoActivo) return@setOnClickListener
            if (cantRaid > 0) {
                usarRaidPoder()
            } else {
                Toast.makeText(this, "¡Sin cargas de RAID! Cómpralas en la tienda.", Toast.LENGTH_SHORT).show()
            }
        }

        btnMatamoscas.setOnClickListener {
            if (!juegoActivo) return@setOnClickListener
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

        // Aplastar a todos los mosquitos activos
        val copiados = ArrayList(mosquitoList)
        for (entity in copiados) {
            if (!entity.isSquished) {
                aplastarMosquito(entity, puntosBonus = 10)
            }
        }
    }

    private fun usarMatamoscasPoder() {
        cantMatamoscas--
        actualizarBotonHerramientas()
        descontarHerramientaFirebase("matamoscas")

        vibrarImpacto(150)

        // Efecto Screen Shake en el contenedor
        if (PrefsHelper.isEfectosActivos(this)) {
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

        // Aplastar mosquitos en pantalla con doble puntuación (+20)
        val copiados = ArrayList(mosquitoList)
        for (entity in copiados) {
            if (!entity.isSquished) {
                aplastarMosquito(entity, puntosBonus = 20)
            }
        }
    }

    private fun descontarHerramientaFirebase(nombre: String) {
        val userId = auth.currentUser?.uid ?: return
        db.collection("jugadores").document(userId)
            .update("inventario_herramientas.$nombre", FieldValue.increment(-1))
    }

    private fun iniciarTemporizador(tiempo: Long) {
        timer?.cancel()
        timer = object : CountDownTimer(tiempo, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                milisegundosRestantes = millisUntilFinished
                tvTiempo.text = "Tiempo: ${millisUntilFinished / 1000}s"
            }

            override fun onFinish() {
                juegoActivo = false
                handler.removeCallbacks(flightTickRunnable)
                val intent = Intent(this@GameActivity, GameOverActivity::class.java)
                intent.putExtra("PUNTAJE", puntaje)
                startActivity(intent)
                finish()
            }
        }.start()
    }

    private fun iniciarGeneracionMosquitos() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (juegoActivo) {
                    val cantidadActual = mosquitoList.count { !it.isSquished }
                    if (cantidadActual < MAX_MOSQUITOES) {
                        val spawnCount = if (cantidadActual < 4) random.nextInt(2) + 1 else 1
                        for (i in 0 until spawnCount) {
                            crearMosquito()
                        }
                    }

                    // Dificultad Dinámica
                    val delay = when {
                        milisegundosRestantes < 10000 -> 600L
                        milisegundosRestantes < 20000 -> 900L
                        else -> 1400L
                    }

                    handler.postDelayed(this, delay)
                }
            }
        }, 800)
    }

    private fun crearMosquito() {
        if (!juegoActivo) return

        val mosquitoView = ImageView(this)
        mosquitoView.setImageResource(R.drawable.ic_mosquito) // Vector profesional

        val tamano = random.nextInt(40) + 110 // Entre 110dp y 150dp
        val params = FrameLayout.LayoutParams(tamano, tamano)

        val anchoRef = if (contenedor.width > 0) contenedor.width else 1080
        val altoRef = if (contenedor.height > 0) contenedor.height else 1920

        var startX = 0f
        var startY = 0f

        val borde = random.nextInt(4)
        when (borde) {
            0 -> { startY = -tamano.toFloat(); startX = random.nextInt(anchoRef).toFloat() }
            1 -> { startY = altoRef.toFloat(); startX = random.nextInt(anchoRef).toFloat() }
            2 -> { startX = -tamano.toFloat(); startY = random.nextInt(altoRef).toFloat() }
            3 -> { startX = anchoRef.toFloat(); startY = random.nextInt(altoRef).toFloat() }
        }

        mosquitoView.layoutParams = params
        mosquitoView.translationX = startX
        mosquitoView.translationY = startY

        val targetX = random.nextInt((anchoRef - tamano).coerceAtLeast(10)).toFloat()
        val targetY = random.nextInt((altoRef - tamano).coerceAtLeast(10)).toFloat()

        // Velocidad adaptativa según tiempo
        val baseSpeed = if (milisegundosRestantes < 10000) 14f else 9f
        val speed = baseSpeed + random.nextFloat() * 6f

        val entity = MosquitoEntity(
            view = mosquitoView,
            posX = startX,
            posY = startY,
            targetX = targetX,
            targetY = targetY,
            speed = speed,
            buzzPhase = random.nextFloat() * 6.28f,
            buzzFreq = 0.25f + random.nextFloat() * 0.2f,
            buzzAmp = 15f + random.nextFloat() * 20f
        )

        mosquitoView.setOnClickListener {
            if (juegoActivo && !entity.isSquished) {
                aplastarMosquito(entity, puntosBonus = 10)

                // Si hay pocos mosquitos, genera 1 nuevo de reemplazo
                if (mosquitoList.count { !it.isSquished } < MAX_MOSQUITOES) {
                    crearMosquito()
                }
            }
        }

        mosquitoList.add(entity)
        contenedor.addView(mosquitoView)
    }

    private fun aplastarMosquito(entity: MosquitoEntity, puntosBonus: Int = 10) {
        if (entity.isSquished) return
        entity.isSquished = true

        vibrarImpacto(35)
        entity.view.setOnClickListener(null)

        // Actualizar Puntuación
        puntaje += puntosBonus
        tvPuntaje.text = "Puntos: $puntaje"

        // Cambiar gráfico a vector aplastado
        entity.view.setImageResource(R.drawable.ic_mosquito_squished)

        // Mostrar Texto Flotante (+10 / +20)
        mostrarTextoPuntos(entity.posX, entity.posY, puntosBonus)

        // Animación de Squash (Aplastamiento y Desvanecimiento)
        entity.view.animate()
            .scaleX(1.3f)
            .scaleY(1.3f)
            .alpha(0.9f)
            .setDuration(120)
            .withEndAction {
                entity.view.animate()
                    .scaleX(0.2f)
                    .scaleY(0.2f)
                    .alpha(0f)
                    .setDuration(180)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            contenedor.removeView(entity.view)
                            mosquitoList.remove(entity)
                        }
                    })
            }
    }

    private fun mostrarTextoPuntos(x: Float, y: Float, puntos: Int) {
        val tvPuntos = TextView(this)
        tvPuntos.text = "+$puntos"
        tvPuntos.setTextColor(Color.parseColor("#FFD700"))
        tvPuntos.textSize = 22f
        tvPuntos.setTypeface(null, android.graphics.Typeface.BOLD)

        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        )
        tvPuntos.layoutParams = params
        tvPuntos.translationX = x
        tvPuntos.translationY = y

        contenedor.addView(tvPuntos)

        tvPuntos.animate()
            .translationY(y - 90f)
            .alpha(0f)
            .setDuration(600)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    contenedor.removeView(tvPuntos)
                }
            })
    }

    private fun actualizarFisicasMosquitos() {
        if (!juegoActivo) return

        val anchoRef = if (contenedor.width > 0) contenedor.width else 1080
        val altoRef = if (contenedor.height > 0) contenedor.height else 1920

        val iterator = mosquitoList.iterator()
        while (iterator.hasNext()) {
            val entity = iterator.next()

            if (entity.isSquished) continue

            // 1. Escapatoria por tiempo (Despawn tras 12 segundos si no fue cazado)
            if (System.currentTimeMillis() - entity.spawnTime > 12000L) {
                entity.isSquished = true
                entity.view.animate()
                    .alpha(0f)
                    .setDuration(300)
                    .withEndAction {
                        contenedor.removeView(entity.view)
                        mosquitoList.remove(entity)
                    }
                continue
            }

            // 2. Cálculo de vector de dirección hacia el objetivo
            val dx = entity.targetX - entity.posX
            val dy = entity.targetY - entity.posY
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()

            // Si llegó cerca del objetivo o por azar, escoge nuevo punto objetivo
            if (dist < 30f || random.nextInt(120) == 0) {
                val tamano = entity.view.width.coerceAtLeast(80)
                entity.targetX = random.nextInt((anchoRef - tamano).coerceAtLeast(10)).toFloat()
                entity.targetY = random.nextInt((altoRef - tamano).coerceAtLeast(10)).toFloat()
            }

            // 3. Ángulo y Oscilación de Zumbido ("Buzzing Wiggle")
            val angle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
            val perpX = -sin(angle.toDouble()).toFloat()
            val perpY = cos(angle.toDouble()).toFloat()

            entity.buzzPhase += entity.buzzFreq
            val wiggle = sin(entity.buzzPhase.toDouble()).toFloat() * entity.buzzAmp

            // Avance de posición base
            entity.posX += cos(angle.toDouble()).toFloat() * entity.speed
            entity.posY += sin(angle.toDouble()).toFloat() * entity.speed

            // Posición final rendereada con zumbido
            val renderX = entity.posX + perpX * wiggle
            val renderY = entity.posY + perpY * wiggle

            // Rotar mosquito mirando en la dirección de su vuelo (+90° para alineación de vector)
            val anguloGrados = Math.toDegrees(angle.toDouble()).toFloat() + 90f

            entity.view.rotation = anguloGrados
            entity.view.translationX = renderX
            entity.view.translationY = renderY
        }
    }

    private fun mostrarMenuPausa() {
        juegoActivo = false
        timer?.cancel()
        handler.removeCallbacks(flightTickRunnable)

        val dialog = android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setView(R.layout.layout_pause)
            .setCancelable(false)
            .create()

        dialog.show()

        // 1.4. Lógica de Pausa
        dialog.findViewById<Button>(R.id.btnReanudar)?.setOnClickListener {
            juegoActivo = true
            iniciarTemporizador(milisegundosRestantes)
            handler.post(flightTickRunnable)
            dialog.dismiss()
        }

        dialog.findViewById<Button>(R.id.btnReiniciar)?.setOnClickListener {
            recreate()
            dialog.dismiss()
        }

        dialog.findViewById<Button>(R.id.btnAjustesPausa)?.setOnClickListener {
            PrefsHelper.mostrarDialogoAjustes(this)
        }

        dialog.findViewById<Button>(R.id.btnSalirHome)?.setOnClickListener {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        juegoActivo = false
        timer?.cancel()
        handler.removeCallbacksAndMessages(null)
    }
}
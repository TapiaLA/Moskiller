package com.niklan.moskiller

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Random

class GameActivity : AppCompatActivity() {

    private var puntaje = 0
    private lateinit var tvPuntaje: TextView
    private lateinit var tvTiempo: TextView
    private lateinit var contenedor: FrameLayout

    private val random = Random()
    private val handler = Handler(Looper.getMainLooper())
    private var juegoActivo = true

    private var timer: CountDownTimer? = null
    private var milisegundosRestantes: Long = 30000 // 30 segundos iniciales

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)

        // 1.3. HUD: Enlazamos los componentes
        tvPuntaje = findViewById(R.id.tvPuntajeJuego)
        tvTiempo = findViewById(R.id.tvTiempo)
        contenedor = findViewById(R.id.contenedorJuego)

        // Iniciamos el ciclo de juego
        iniciarTemporizador(milisegundosRestantes)
        iniciarGeneracionMosquitos()

        findViewById<ImageButton>(R.id.btnPausa).setOnClickListener {
            mostrarMenuPausa()
        }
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
                // 1.5. Salto a Resultados con flags para limpiar la memoria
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
                    // 1.3. Lógica de "Amuchos": Generamos una pequeña oleada aleatoria
                    val cantidadDeMosquitos = random.nextInt(3) + 1 // Aparecen de 1 a 3 a la vez

                    for (i in 0 until cantidadDeMosquitos) {
                        crearMosquito()
                    }

                    // Dificultad Dinámica: El tiempo entre oleadas se reduce conforme se acaba el tiempo
                    val delay = when {
                        milisegundosRestantes < 10000 -> 700L  // ¡Final frenético! (0.7 segundos)
                        milisegundosRestantes < 20000 -> 1100L // Ritmo medio (1.1 segundos)
                        else -> 1600L                         // Inicio para calentar (1.6 segundos)
                    }

                    handler.postDelayed(this, delay)
                }
            }
        }, 1000)
    }

    private fun crearMosquito() {
        val mosquito = ImageView(this)
        mosquito.setImageResource(android.R.drawable.ic_delete) // Arte de Leslye Hernandez

        val tamano = random.nextInt(80) + 120
        val params = FrameLayout.LayoutParams(tamano, tamano)

        // Dimensiones de referencia
        val anchoRef = if (contenedor.width > 0) contenedor.width else 1080
        val altoRef = if (contenedor.height > 0) contenedor.height else 1920

        // Spawning inicial en orillas
        val borde = random.nextInt(4)
        when (borde) {
            0 -> { mosquito.translationY = -tamano.toFloat(); mosquito.translationX = random.nextInt(anchoRef).toFloat() }
            1 -> { mosquito.translationY = altoRef.toFloat(); mosquito.translationX = random.nextInt(anchoRef).toFloat() }
            2 -> { mosquito.translationX = -tamano.toFloat(); mosquito.translationY = random.nextInt(altoRef).toFloat() }
            3 -> { mosquito.translationX = anchoRef.toFloat(); mosquito.translationY = random.nextInt(altoRef).toFloat() }
        }

        mosquito.layoutParams = params

        // LÓGICA EXPONENCIAL (GDD 1.3)
        mosquito.setOnClickListener {
            if (juegoActivo) {
                puntaje += 10
                tvPuntaje.text = "Puntos: $puntaje"
                contenedor.removeView(mosquito)

                // AL MATAR UNO, SALEN DOS (Solo si hay espacio para que no truene la app)
                if (contenedor.childCount < 20) { // Límite de seguridad para el test
                    crearMosquito()
                    crearMosquito()
                }
            }
        }

        contenedor.addView(mosquito)
        moverMosquitoSuave(mosquito)
    }

    private fun moverMosquitoSuave(view: ImageView) {
        if (!juegoActivo || view.parent == null) return

        contenedor.post {
            val limiteX = (contenedor.width - view.width).coerceAtLeast(1)
            val limiteY = (contenedor.height - view.height).coerceAtLeast(1)

            val destinoX = random.nextInt(limiteX).toFloat()
            val destinoY = random.nextInt(limiteY).toFloat()

            val animX = ObjectAnimator.ofFloat(view, "translationX", view.translationX, destinoX)
            val animY = ObjectAnimator.ofFloat(view, "translationY", view.translationY, destinoY)

            // MENOS ERRÁTICO: Aumentamos el tiempo (800ms a 1500ms)
            // Esto hace que el mosquito vuele en trayectorias más largas y predecibles
            val duracionSuave = (random.nextInt(700) + 800).toLong()
            animX.duration = duracionSuave
            animY.duration = duracionSuave

            animX.start()
            animY.start()

            handler.postDelayed({
                moverMosquitoSuave(view)
            }, duracionSuave)
        }
    }

    private fun mostrarMenuPausa() {
        juegoActivo = false
        timer?.cancel()

        val dialog = android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
            .setView(R.layout.layout_pause)
            .setCancelable(false)
            .create()

        dialog.show()

        // 1.4. Lógica de Pausa
        dialog.findViewById<android.widget.Button>(R.id.btnReanudar)?.setOnClickListener {
            juegoActivo = true
            iniciarTemporizador(milisegundosRestantes)
            dialog.dismiss()
        }

        dialog.findViewById<android.widget.Button>(R.id.btnReiniciar)?.setOnClickListener {
            recreate()
            dialog.dismiss()
        }

        dialog.findViewById<android.widget.Button>(R.id.btnSalirHome)?.setOnClickListener {
            finish()
        }
    }
}
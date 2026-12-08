package com.niklan.moskiller

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageButton
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.niklan.moskiller.GameJuice.aplicarReboteTactil
import java.io.File
import java.io.FileOutputStream

class GameOverActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ANIMAR_AVANCE = "ANIMAR_AVANCE"
        const val EXTRA_NIVEL_COMPLETADO = "NIVEL_COMPLETADO"
    }

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var soundManager: SoundManager
    private val uiHandler = Handler(Looper.getMainLooper())
    private var avisoOfflineMostrado = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game_over)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        soundManager = SoundManager(this)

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

        configurarUI(puntajeFinal, monedasGanadas, expGanada, victoria, estrellasEfectivas, nivelId, modoJuego)
        guardarProgreso(puntajeFinal, monedasGanadas, expGanada, victoria, estrellasEfectivas, nivelId, modoJuego)

        // Reproducir efecto de victoria o derrota tras breve espera para asegurar carga del SoundPool
        uiHandler.postDelayed({
            if (!isFinishing && !isDestroyed) {
                if (victoria) soundManager.playVictory() else soundManager.playDefeat()
            }
        }, 220L)
    }

    override fun onDestroy() {
        super.onDestroy()
        uiHandler.removeCallbacksAndMessages(null)
        soundManager.release()
    }

    private fun configurarUI(
        puntaje: Int,
        monedas: Int,
        exp: Int,
        victoria: Boolean,
        estrellas: Int,
        nivelId: Int,
        modoJuego: String?
    ) {
        val tvEstado = findViewById<TextView>(R.id.tvEstadoPartida)
        val tvSubtitulo = findViewById<TextView>(R.id.tvSubtituloPartida)
        val ratingBar = findViewById<RatingBar>(R.id.ratingEstrellas)

        if (modoJuego == ModoJuego.INFINITO.name) {
            tvEstado.text = "🏁 FIN DE LA ARENA"
            tvEstado.setTextColor(ContextCompat.getColor(this, R.color.jungle_sand))
            tvSubtitulo.text = "Modo Infinito finalizado"
            ratingBar.rating = when {
                puntaje >= 300 -> 3f
                puntaje >= 150 -> 2f
                puntaje > 0 -> 1f
                else -> 0f
            }
        } else if (victoria) {
            tvEstado.text = "🏆 ¡VICTORIA!"
            tvEstado.setTextColor(ContextCompat.getColor(this, R.color.jungle_lime))
            tvSubtitulo.text = "¡Nivel $nivelId completado con éxito!"
            ratingBar.rating = estrellas.coerceIn(0, 3).toFloat()
        } else {
            tvEstado.text = "💀 DERROTA"
            tvEstado.setTextColor(ContextCompat.getColor(this, R.color.jungle_crimson))
            tvSubtitulo.text = "Te quedaste sin vidas en el Nivel $nivelId"
            ratingBar.rating = 0f
        }

        findViewById<TextView>(R.id.tvResultadoFinal).text = "$puntaje"
        findViewById<TextView>(R.id.tvMonedasGanadas).text = "💰 +$monedas Monedas"
        findViewById<TextView>(R.id.tvXpGanada).text = "⚡ +$exp XP"

        // --- BOTONES CIRCULARES 3D ---

        // Compartir Récord en Redes Sociales (Imagen + Texto)
        val btnCompartir = findViewById<ImageButton>(R.id.btnCompartir)
        btnCompartir.aplicarReboteTactil()
        btnCompartir.setOnClickListener {
            compartirRécordProfesional(puntaje)
        }

        // Reiniciar: Vuelve a intentar el mismo nivel y modo
        val btnReiniciar = findViewById<ImageButton>(R.id.btnReiniciarJuego)
        btnReiniciar.aplicarReboteTactil()
        btnReiniciar.setOnClickListener {
            val intentReiniciar = Intent(this, GameActivity::class.java).apply {
                putExtra(GameActivity.EXTRA_NIVEL_ID, nivelId)
                if (modoJuego != null) {
                    putExtra(GameActivity.EXTRA_MODO_JUEGO, modoJuego)
                }
            }
            startActivity(intentReiniciar)
            finish()
        }

        // Home: Regresa al mapa principal
        val btnHome = findViewById<ImageButton>(R.id.btnHomeGameOver)
        btnHome.aplicarReboteTactil()
        btnHome.setOnClickListener {
            val homeIntent = Intent(this, HomeActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(homeIntent)
            finish()
        }

        // Siguiente: Si ganó en campaña, regresa a HomeActivity con ANIMAR_AVANCE = true para animar a Meowl
        val btnSiguiente = findViewById<ImageButton>(R.id.btnSiguienteNivel)
        btnSiguiente.aplicarReboteTactil()
        if (!victoria && modoJuego != ModoJuego.INFINITO.name) {
            btnSiguiente.alpha = 0.45f
        }

        btnSiguiente.setOnClickListener {
            if (modoJuego == ModoJuego.INFINITO.name) {
                val intentInfinito = Intent(this, GameActivity::class.java).apply {
                    putExtra(GameActivity.EXTRA_MODO_JUEGO, ModoJuego.INFINITO.name)
                }
                startActivity(intentInfinito)
                finish()
            } else if (victoria) {
                val homeIntent = Intent(this, HomeActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_ANIMAR_AVANCE, true)
                    putExtra(EXTRA_NIVEL_COMPLETADO, nivelId)
                }
                startActivity(homeIntent)
                finish()
            } else {
                Toast.makeText(
                    this,
                    "Completa el Nivel $nivelId para avanzar al siguiente.",
                    Toast.LENGTH_SHORT
                ).show()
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

            // Actualizamos monedas y experiencia en la nube
            docRef.update(
                "monedas", FieldValue.increment(monedas.toLong()),
                "experiencia", FieldValue.increment(exp.toLong())
            ).addOnFailureListener {
                mostrarAvisoOfflineUnaVez()
            }

            // Verificamos récord personal y estrellas por nivel en Firestore
            docRef.get()
                .addOnSuccessListener { doc ->
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    val recordActual = doc.getLong("puntaje_maximo") ?: 0
                    if (puntaje > recordActual.toInt()) {
                        docRef.update("puntaje_maximo", puntaje)
                            .addOnFailureListener { mostrarAvisoOfflineUnaVez() }
                        Toast.makeText(this, "¡Nuevo Récord Personal!", Toast.LENGTH_SHORT).show()
                    }

                    if (victoria && estrellas > 0 && nivelId > 0 && modoJuego != ModoJuego.INFINITO.name) {
                        val estrellasMap = doc.get("estrellas_por_nivel") as? Map<*, *>
                        val estrellasNube = (estrellasMap?.get(nivelId.toString()) as? Number)?.toInt() ?: 0
                        if (estrellas > estrellasNube) {
                            docRef.update("estrellas_por_nivel.$nivelId", estrellas)
                                .addOnFailureListener { mostrarAvisoOfflineUnaVez() }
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

    // --- FUNCIONES DE COMPARTIR RÉCORD (GDD 1.5) ---

    private fun compartirRécordProfesional(puntaje: Int) {
        val rootLayout = findViewById<View>(android.R.id.content)
        val bitmap = capturarPantalla(rootLayout)

        try {
            val cachePath = File(externalCacheDir, "images")
            cachePath.mkdirs()
            val file = File(cachePath, "record_moskiller.png")
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.close()

            val contentUri: Uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, "¡Mira mi récord de $puntaje puntos en Moskiller! 🦟💥 \nDesarrollado por Niklan Studios y Leslye Hernandez Jimenez.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Presume tu récord"))
        } catch (e: Exception) {
            Toast.makeText(this, "Error al compartir", Toast.LENGTH_SHORT).show()
        }
    }

    private fun capturarPantalla(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        return bitmap
    }
}

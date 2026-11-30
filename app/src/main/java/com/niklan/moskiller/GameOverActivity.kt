package com.niklan.moskiller

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream

class GameOverActivity : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game_over)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        // 1.5. Recibimos el puntaje de la partida
        val puntajeFinal = intent.getIntExtra("PUNTAJE", 0)
        val monedasGanadas = puntajeFinal / 5 // Recompensa: 1 moneda por cada 5 puntos

        configurarUI(puntajeFinal, monedasGanadas)
        guardarProgreso(puntajeFinal, monedasGanadas)
    }

    private fun configurarUI(puntaje: Int, monedas: Int) {
        findViewById<TextView>(R.id.tvResultadoFinal).text = "$puntaje"
        findViewById<TextView>(R.id.tvMonedasGanadas).text = "+ $monedas Monedas"

        // 1.5. Lógica de Estrellas (Calificación de desempeño)
        val ratingBar = findViewById<RatingBar>(R.id.ratingEstrellas)
        when {
            puntaje >= 200 -> ratingBar.rating = 3f
            puntaje >= 100 -> ratingBar.rating = 2f
            else -> ratingBar.rating = 1f
        }

        // --- BOTONES CIRCULARES ---

        // Compartir Récord en Redes Sociales (Imagen + Texto)
        findViewById<MaterialButton>(R.id.btnCompartir).setOnClickListener {
            compartirRécordProfesional(puntaje)
        }

        // Reiniciar: Vuelve a intentar el nivel
        findViewById<MaterialButton>(R.id.btnReiniciarJuego).setOnClickListener {
            startActivity(Intent(this, GameActivity::class.java))
            finish()
        }

        // Home: Regresa al menú principal
        findViewById<MaterialButton>(R.id.btnHomeGameOver).setOnClickListener {
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
        }

        // Siguiente Nivel: Por ahora reinicia, pero está listo para el flujo
        findViewById<MaterialButton>(R.id.btnSiguienteNivel).setOnClickListener {
            startActivity(Intent(this, GameActivity::class.java))
            finish()
        }
    }

    private fun guardarProgreso(puntaje: Int, monedas: Int) {
        val userId = auth.currentUser?.uid ?: return
        val docRef = db.collection("jugadores").document(userId)

        val expGanada = (puntaje / 10).coerceAtLeast(1).toLong()

        // Actualizamos monedas y experiencia en la nube
        docRef.update(
            "monedas", FieldValue.increment(monedas.toLong()),
            "experiencia", FieldValue.increment(expGanada)
        )

        // Verificamos y guardamos nuevo récord si aplica
        docRef.get().addOnSuccessListener { doc ->
            val recordActual = doc.getLong("puntaje_maximo") ?: 0
            if (puntaje > recordActual.toInt()) {
                docRef.update("puntaje_maximo", puntaje)
                Toast.makeText(this, "¡Nuevo Récord Personal!", Toast.LENGTH_SHORT).show()
            }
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
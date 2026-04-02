package com.niklan.moskiller

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Inicializamos Firebase
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        // Configuramos el botón de créditos de una vez (GDD 1.2)
        findViewById<Button>(R.id.btnCreditos).setOnClickListener {
            val mensaje = "Desarrollado por:\nLuis Ángel Tapia (Niklan Studios)\n& Leslye Hernandez Jimenez"
            Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
        }

        iniciarSesionFantasma()
    }

    private fun iniciarSesionFantasma() {
        auth.signInAnonymously()
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    val user = auth.currentUser
                    user?.uid?.let { idJugador ->
                        crearPerfilJugador(idJugador)
                    }
                } else {
                    Log.w("Niklan_Log", "Falló el inicio de sesión", task.exception)
                    Toast.makeText(this, "Error de conexión", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun crearPerfilJugador(idJugador: String) {
        val docRef = db.collection("jugadores").document(idJugador)

        docRef.get().addOnSuccessListener { document ->
            if (document.exists()) {
                // El jugador ya tiene datos, los mostramos y saltamos al Home
                actualizarInterfazYContinuar(document.data)
            } else {
                // JUGADOR NUEVO: Creamos el perfil con TODO lo del GDD
                val datosIniciales = hashMapOf(
                    "nivel" to 1, // Módulo de Perfil (1.2) [cite: 97]
                    "experiencia" to 0, // Módulo de Perfil (1.2) [cite: 97]
                    "monedas" to 0, // Recompensas (1.5) [cite: 111]
                    "moneda_premium" to 0, // Tienda P2W (1.6) [cite: 116]
                    "puntaje_maximo" to 0, // Estadísticas (1.5) [cite: 111]
                    "skins_desbloqueadas" to listOf("mosquito_basico"), // Inventario (1.7) [cite: 117]
                    "estrellas_por_nivel" to hashMapOf<String, Int>(), // Calificación (1.5) [cite: 110]
                    "inventario_herramientas" to hashMapOf( // Tienda (1.6) [cite: 114]
                        "raid" to 3,
                        "matamoscas" to 1
                    )
                )

                docRef.set(datosIniciales).addOnSuccessListener {
                    actualizarInterfazYContinuar(datosIniciales)
                }
            }
        }
    }

    private fun actualizarInterfazYContinuar(datos: Map<String, Any>?) {
        val monedas = datos?.get("monedas")?.toString() ?: "0"
        val record = datos?.get("puntaje_maximo")?.toString() ?: "0"

        findViewById<TextView>(R.id.tvMonedas).text = "Monedas: $monedas"
        findViewById<TextView>(R.id.tvRecord).text = "Récord: $record"

        // Una vez que el perfil está listo, saltamos al HomeActivity (1.2) [cite: 94]
        Toast.makeText(this, "¡Perfil sincronizado!", Toast.LENGTH_SHORT).show()

        // Descomenta la siguiente línea cuando ya tengas creada la HomeActivity
        startActivity(Intent(this, HomeActivity::class.java))
            finish()
    }
}
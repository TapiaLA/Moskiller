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

        // Inicializamos Firebase de forma segura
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
        if (!PrefsHelper.hayConexionInternet(this)) {
            continuarEnModoSinConexion()
            return
        }

        try {
            auth.signInAnonymously()
                .addOnCompleteListener(this) { task ->
                    if (isFinishing || isDestroyed) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        val user = auth.currentUser
                        val idJugador = user?.uid
                        if (idJugador != null) {
                            crearPerfilJugador(idJugador)
                        } else {
                            continuarEnModoSinConexion()
                        }
                    } else {
                        Log.w("Niklan_Log", "Falló el inicio de sesión", task.exception)
                        continuarEnModoSinConexion()
                    }
                }
                .addOnFailureListener {
                    continuarEnModoSinConexion()
                }
        } catch (_: Throwable) {
            continuarEnModoSinConexion()
        }
    }

    private fun crearPerfilJugador(idJugador: String) {
        try {
            val docRef = db.collection("jugadores").document(idJugador)

            docRef.get()
                .addOnSuccessListener { document ->
                    if (isFinishing || isDestroyed) return@addOnSuccessListener
                    if (document.exists()) {
                        actualizarInterfazYContinuar(document.data)
                    } else {
                        val datosIniciales = hashMapOf(
                            "nivel" to 1,
                            "experiencia" to 0,
                            "monedas" to 0,
                            "moneda_premium" to 0,
                            "puntaje_maximo" to 0,
                            "recordInfinito" to 0,
                            "skins_desbloqueadas" to listOf("mosquito_basico"),
                            "estrellas_por_nivel" to hashMapOf<String, Int>(),
                            "inventario_herramientas" to hashMapOf(
                                "raid" to 3,
                                "matamoscas" to 1
                            )
                        )

                        docRef.set(datosIniciales)
                            .addOnSuccessListener {
                                actualizarInterfazYContinuar(datosIniciales)
                            }
                            .addOnFailureListener {
                                continuarEnModoSinConexion()
                            }
                    }
                }
                .addOnFailureListener {
                    continuarEnModoSinConexion()
                }
        } catch (_: Throwable) {
            continuarEnModoSinConexion()
        }
    }

    private fun continuarEnModoSinConexion() {
        if (isFinishing || isDestroyed) return
        Toast.makeText(
            this,
            "Modo sin conexión: progreso guardado localmente",
            Toast.LENGTH_LONG
        ).show()
        startActivity(Intent(this, HomeActivity::class.java))
        finish()
    }

    private fun actualizarInterfazYContinuar(datos: Map<String, Any>?) {
        if (isFinishing || isDestroyed) return
        val monedas = datos?.get("monedas")?.toString() ?: "0"
        val record = datos?.get("puntaje_maximo")?.toString() ?: "0"

        findViewById<TextView>(R.id.tvMonedas).text = "Monedas: $monedas"
        findViewById<TextView>(R.id.tvRecord).text = "Récord: $record"

        Toast.makeText(this, "¡Perfil sincronizado!", Toast.LENGTH_SHORT).show()

        startActivity(Intent(this, HomeActivity::class.java))
        finish()
    }
}

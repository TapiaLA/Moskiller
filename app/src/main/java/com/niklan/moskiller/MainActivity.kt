package com.niklan.moskiller

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var navegado = false

    private lateinit var tvMonedas: TextView
    private lateinit var tvRecord: TextView
    private lateinit var ivLogoMain: ImageView
    private lateinit var pbSyncPerfil: MetalLoadingBarView
    private lateinit var tvEstadoSync: TextView
    private lateinit var btnCreditos: Button
    private var viewsAnimadas: List<View> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvMonedas = findViewById(R.id.tvMonedas)
        tvRecord = findViewById(R.id.tvRecord)
        ivLogoMain = findViewById(R.id.ivLogoMain)
        pbSyncPerfil = findViewById(R.id.pbSyncPerfil)
        tvEstadoSync = findViewById(R.id.tvEstadoSync)
        btnCreditos = findViewById(R.id.btnCreditos)
        viewsAnimadas = listOf(tvMonedas, tvRecord, ivLogoMain, pbSyncPerfil, tvEstadoSync, btnCreditos)

        // Configuramos el botón de créditos de una vez (GDD 1.2)
        AnimUtils.aplicarFeedbackTactil(btnCreditos)
        btnCreditos.setOnClickListener {
            DialogHelper.mostrarCreditos(this)
        }

        if (!PrefsHelper.hayConexionInternet(this)) {
            continuarEnModoSinConexion()
            return
        }

        animarEntrada()

        // Inicializamos Firebase de forma segura
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        iniciarSesionFantasma()
    }

    private fun animarEntrada() {
        if (!PrefsHelper.isEfectosActivos(this)) {
            viewsAnimadas.forEach { view ->
                view.alpha = 1f
                view.translationY = 0f
            }
            return
        }

        val offsetPx = 14f * resources.displayMetrics.density
        val interpolator = DecelerateInterpolator(1.6f)
        viewsAnimadas.forEachIndexed { index, view ->
            view.animate().cancel()
            view.alpha = 0f
            view.translationY = offsetPx
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 80L)
                .setDuration(390L)
                .setInterpolator(interpolator)
                .withEndAction {
                    view.animate().setStartDelay(0L)
                }
                .start()
        }
    }

    private fun iniciarSesionFantasma() {
        if (!PrefsHelper.hayConexionInternet(this)) {
            continuarEnModoSinConexion()
            return
        }

        tvEstadoSync.text = "Conectando con tu perfil..."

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
        } catch (_: Throwable) {
            continuarEnModoSinConexion()
        }
    }

    private fun crearPerfilJugador(idJugador: String) {
        tvEstadoSync.text = "Sincronizando datos del jugador..."
        try {
            val docRef = db.collection("jugadores").document(idJugador)

            docRef.get()
                .addOnSuccessListener(this) { document ->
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
                            .addOnSuccessListener(this) {
                                if (isFinishing || isDestroyed) return@addOnSuccessListener
                                actualizarInterfazYContinuar(datosIniciales)
                            }
                            .addOnFailureListener(this) {
                                continuarEnModoSinConexion()
                            }
                    }
                }
                .addOnFailureListener(this) {
                    continuarEnModoSinConexion()
                }
        } catch (_: Throwable) {
            continuarEnModoSinConexion()
        }
    }

    private fun continuarEnModoSinConexion() {
        if (navegado || isFinishing || isDestroyed) return
        navegado = true
        tvEstadoSync.text = "Modo sin conexión: cargando perfil local..."
        Toast.makeText(
            this,
            "Modo sin conexión: progreso guardado localmente",
            Toast.LENGTH_LONG
        ).show()
        startActivity(Intent(this, HomeActivity::class.java))
        finish()
        AnimUtils.aplicarTransicionPantalla(this)
    }

    private fun actualizarInterfazYContinuar(datos: Map<String, Any>?) {
        if (navegado || isFinishing || isDestroyed) return
        navegado = true
        val monedas = datos?.get("monedas")?.toString() ?: "0"
        val record = datos?.get("puntaje_maximo")?.toString() ?: "0"

        tvMonedas.text = "Monedas: $monedas"
        tvRecord.text = "Récord: $record"
        tvEstadoSync.text = "¡Perfil sincronizado!"

        Toast.makeText(this, "¡Perfil sincronizado!", Toast.LENGTH_SHORT).show()

        startActivity(Intent(this, HomeActivity::class.java))
        finish()
        AnimUtils.aplicarTransicionPantalla(this)
    }

    override fun onDestroy() {
        viewsAnimadas.forEach { view ->
            view.animate().cancel()
            view.animate().setStartDelay(0L)
        }
        if (::btnCreditos.isInitialized) {
            AnimUtils.cancelarFeedbackTactil(btnCreditos)
        }
        super.onDestroy()
    }
}

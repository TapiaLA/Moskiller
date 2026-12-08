package com.niklan.moskiller

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val entrarRunnable = Runnable { verificarSesionYEntrar() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Simulación de carga y verificación con limpieza segura en onDestroy
        handler.postDelayed(entrarRunnable, 3000L)
    }

    private fun verificarSesionYEntrar() {
        if (isFinishing || isDestroyed) return

        val usuarioActual = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        }

        if (usuarioActual != null || !PrefsHelper.hayConexionInternet(this)) {
            startActivity(Intent(this, HomeActivity::class.java))
        } else {
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}

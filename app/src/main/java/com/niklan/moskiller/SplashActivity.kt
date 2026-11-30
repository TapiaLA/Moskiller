package com.niklan.moskiller

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // 1.1. Simulación de carga y verificación [cite: 91, 93]
        Handler(Looper.getMainLooper()).postDelayed({
            verificarSesionYEntrar()
        }, 3000)
    }

    private fun verificarSesionYEntrar() {
        val auth = FirebaseAuth.getInstance()

        if (auth.currentUser != null) {
            // Ir a TU HomeActivity local [cite: 94]
            startActivity(Intent(this, HomeActivity::class.java))
        } else {
            // Ir al registro/login inicial
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }
}
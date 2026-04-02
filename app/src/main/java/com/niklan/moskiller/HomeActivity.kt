package com.niklan.moskiller

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class HomeActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        configurarInterfaz()
        cargarDatosPerfil()
    }

    private fun configurarInterfaz() {
        // 1.2. Botón Play: Inicia el flujo de juego hacia GameActivity
        findViewById<Button>(R.id.btnPlay).setOnClickListener {
            val intent = Intent(this, GameActivity::class.java)
            startActivity(intent)
        }

        // 1.2. Botón Tienda y Skins [cite: 95, 96]
        findViewById<Button>(R.id.btnTienda).setOnClickListener {
            Toast.makeText(this, "Abriendo Tienda...", Toast.LENGTH_SHORT).show()
            // Próximamente: Intent hacia ShopFragment/Activity [cite: 114]
        }

        findViewById<Button>(R.id.btnSkins).setOnClickListener {
            Toast.makeText(this, "Abriendo Inventario de Skins...", Toast.LENGTH_SHORT).show()
            // Próximamente: Intent hacia SkinsFragment/Activity [cite: 117]
        }

        // 1.2. Botón Configuración (Ajustes) [cite: 96, 123]
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            Toast.makeText(this, "Ajustes: Sonido y Gráficos", Toast.LENGTH_SHORT).show()
        }

        // 1.2. Botón Cierre de sesión (Dentro del Módulo de Perfil)
        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            auth.signOut()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            Toast.makeText(this, "Sesión cerrada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cargarDatosPerfil() {
        val userId = auth.currentUser?.uid ?: return

        // Escuchamos los cambios en tiempo real (Snapshot) para monedas y nivel
        db.collection("jugadores").document(userId).addSnapshotListener { snapshot, e ->
            if (e != null) return@addSnapshotListener

            if (snapshot != null && snapshot.exists()) {
                val nivel = snapshot.getLong("nivel") ?: 1
                val exp = snapshot.getLong("experiencia") ?: 0
                val monedas = snapshot.getLong("monedas") ?: 0

                // Actualizamos los textos del Módulo de Perfil
                findViewById<TextView>(R.id.tvNivelUsuario).text = "Nivel: $nivel (Exp: $exp/100)"

                // Si tienes un TextView para monedas en el Home, lo actualizamos aquí
                 findViewById<TextView>(R.id.tvHomeMonedas).text = "$monedas"
            }
        }
    }
}
package com.niklan.moskiller

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class HomeActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var monedasActuales: Long = 0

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

        // 1.2. Botón Tienda
        findViewById<Button>(R.id.btnTienda).setOnClickListener {
            mostrarDialogoTienda()
        }

        // 1.2. Botón Skins
        findViewById<Button>(R.id.btnSkins).setOnClickListener {
            mostrarDialogoSkins()
        }

        // 1.2. Botón Configuración (Ajustes reales con SharedPreferences)
        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            PrefsHelper.mostrarDialogoAjustes(this)
        }

        // 1.2. Botón Cierre de sesión
        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            auth.signOut()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            Toast.makeText(this, "Sesión cerrada", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cargarDatosPerfil() {
        val userId = auth.currentUser?.uid ?: return

        db.collection("jugadores").document(userId).addSnapshotListener { snapshot, e ->
            if (e != null) return@addSnapshotListener

            if (snapshot != null && snapshot.exists()) {
                val nivel = snapshot.getLong("nivel") ?: 1
                val exp = snapshot.getLong("experiencia") ?: 0
                monedasActuales = snapshot.getLong("monedas") ?: 0

                findViewById<TextView>(R.id.tvNivelUsuario).text = "Nivel: $nivel (Exp: $exp/100)"
                findViewById<TextView>(R.id.tvHomeMonedas).text = "💰 $monedasActuales"
            }
        }
    }

    private fun mostrarDialogoTienda() {
        val opciones = arrayOf(
            "Spray RAID (+1 carga) - 💰 15 Monedas",
            "Matamoscas (+1 carga) - 💰 30 Monedas"
        )

        AlertDialog.Builder(this)
            .setTitle("🛒 TIENDA DE ARMAS")
            .setItems(opciones) { _, which ->
                when (which) {
                    0 -> comprarHerramienta("raid", 15)
                    1 -> comprarHerramienta("matamoscas", 30)
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun comprarHerramienta(item: String, costo: Long) {
        val userId = auth.currentUser?.uid ?: return

        if (monedasActuales < costo) {
            Toast.makeText(this, "❌ Monedas insuficientes. ¡Juega para ganar más!", Toast.LENGTH_SHORT).show()
            return
        }

        val docRef = db.collection("jugadores").document(userId)
        docRef.update(
            "monedas", FieldValue.increment(-costo),
            "inventario_herramientas.$item", FieldValue.increment(1)
        ).addOnSuccessListener {
            Toast.makeText(this, "¡Compra exitosa! Carga agregada a tu inventario.", Toast.LENGTH_SHORT).show()
        }.addOnFailureListener {
            Toast.makeText(this, "Error en la compra", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mostrarDialogoSkins() {
        val skins = arrayOf(
            "🦟 Mosquito Tigre (Equipado)",
            "🦟 Mosquito Dorado (Requisito: Nivel 5)",
            "🥷 Mosquito Ninja (Requisito: Nivel 10)"
        )

        AlertDialog.Builder(this)
            .setTitle("🎨 INVENTARIO DE SKINS")
            .setItems(skins) { _, which ->
                if (which == 0) {
                    Toast.makeText(this, "Skin por defecto equipada", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Bloqueado por nivel", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }
}

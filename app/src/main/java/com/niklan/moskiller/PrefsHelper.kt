package com.niklan.moskiller

import android.content.Context
import android.content.SharedPreferences
import android.widget.LinearLayout
import android.widget.Switch
import androidx.appcompat.app.AlertDialog

object PrefsHelper {
    private const val PREFS_NAME = "MoskillerPrefs"
    const val KEY_VIBRACION = "vibracion_activa"
    const val KEY_EFECTOS = "efectos_activos"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isVibracionActiva(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_VIBRACION, true)
    }

    fun setVibracionActiva(context: Context, activa: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_VIBRACION, activa).apply()
    }

    fun isEfectosActivos(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_EFECTOS, true)
    }

    fun setEfectosActivos(context: Context, activos: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_EFECTOS, activos).apply()
    }

    fun mostrarDialogoAjustes(context: Context, onDismiss: (() -> Unit)? = null) {
        val density = context.resources.displayMetrics.density
        val padding = (24 * density).toInt()
        val spacing = (16 * density).toInt()

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        val switchVibracion = Switch(context).apply {
            text = "Vibración háptica"
            textSize = 16f
            isChecked = isVibracionActiva(context)
            setOnCheckedChangeListener { _, isChecked ->
                setVibracionActiva(context, isChecked)
            }
        }

        val switchEfectos = Switch(context).apply {
            text = "Efectos visuales"
            textSize = 16f
            isChecked = isEfectosActivos(context)
            setOnCheckedChangeListener { _, isChecked ->
                setEfectosActivos(context, isChecked)
            }
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = spacing
        }

        layout.addView(switchVibracion, params)
        layout.addView(
            switchEfectos,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        AlertDialog.Builder(context)
            .setTitle("⚙️ Ajustes del Juego")
            .setView(layout)
            .setPositiveButton("Cerrar") { dialog, _ ->
                dialog.dismiss()
                onDismiss?.invoke()
            }
            .setOnDismissListener {
                onDismiss?.invoke()
            }
            .show()
    }
}

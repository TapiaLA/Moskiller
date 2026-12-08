package com.niklan.moskiller

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.PorterDuff
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import androidx.appcompat.app.AlertDialog

object PrefsHelper {
    private const val PREFS_NAME = "MoskillerPrefs"
    const val KEY_SONIDO = "sonido_activo"
    const val KEY_VIBRACION = "vibracion_activa"
    const val KEY_EFECTOS = "efectos_activos"

    private const val KEY_PREFIX_ESTRELLAS = "estrellas_nivel_"
    private const val KEY_ANIM_MEOWL_DESDE = "anim_meowl_desde"
    private const val KEY_ANIM_MEOWL_HACIA = "anim_meowl_hacia"
    private const val KEY_PASE_RECLAMADOS = "pase_reclamados"
    private const val KEY_NOMBRE_JUGADOR = "nombre_jugador"
    private const val KEY_SKIN_MEOWL_EQUIPADA = "skin_meowl_equipada"
    private const val KEY_SKINS_MEOWL_PROPIAS = "skins_meowl_propias"

    // Respaldo local para modo sin conexión
    private const val KEY_MONEDAS_LOCAL = "monedas_local"
    private const val KEY_EXP_LOCAL = "exp_local"
    private const val KEY_RECORD_INFINITO_LOCAL = "record_infinito_local"
    private const val KEY_PUNTAJE_MAX_LOCAL = "puntaje_max_local"
    private const val KEY_STOCK_RAID_LOCAL = "stock_raid_local"
    private const val KEY_STOCK_MATAMOSCAS_LOCAL = "stock_matamoscas_local"

    const val SKIN_MEOWL_CLASICO = "meowl_clasico"
    const val SKIN_MEOWL_SELVA = "meowl_selva"
    const val SKIN_MEOWL_DORADO = "meowl_dorado"
    const val SKIN_MEOWL_NEON = "meowl_neon"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // --- PREFERENCIAS DE AUDIO, HÁPTICA Y EFECTOS ---
    fun isSonidoActivo(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SONIDO, true)
    }

    fun setSonidoActivo(context: Context, activo: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SONIDO, activo).apply()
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

    // --- VERIFICACIÓN SEGURA DE CONEXIÓN A INTERNET ---
    fun hayConexionInternet(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            false
        }
    }

    // --- RESPALDO LOCAL DE PROGRESO (MODO OFFLINE) ---
    fun getMonedasLocal(context: Context): Long = getPrefs(context).getLong(KEY_MONEDAS_LOCAL, 0L)

    fun setMonedasLocal(context: Context, monedas: Long) {
        getPrefs(context).edit().putLong(KEY_MONEDAS_LOCAL, monedas.coerceAtLeast(0L)).apply()
    }

    fun sumarMonedasLocal(context: Context, delta: Long): Long {
        val nuevo = (getMonedasLocal(context) + delta).coerceAtLeast(0L)
        setMonedasLocal(context, nuevo)
        return nuevo
    }

    fun getExpLocal(context: Context): Long = getPrefs(context).getLong(KEY_EXP_LOCAL, 0L)

    fun setExpLocal(context: Context, exp: Long) {
        getPrefs(context).edit().putLong(KEY_EXP_LOCAL, exp.coerceAtLeast(0L)).apply()
    }

    fun sumarExpLocal(context: Context, delta: Long): Long {
        val nuevo = (getExpLocal(context) + delta).coerceAtLeast(0L)
        setExpLocal(context, nuevo)
        return nuevo
    }

    fun getRecordInfinitoLocal(context: Context): Long =
        getPrefs(context).getLong(KEY_RECORD_INFINITO_LOCAL, 0L)

    fun guardarRecordInfinitoLocal(context: Context, puntaje: Long) {
        val mejor = maxOf(getRecordInfinitoLocal(context), puntaje)
        getPrefs(context).edit().putLong(KEY_RECORD_INFINITO_LOCAL, mejor).apply()
    }

    fun guardarPuntajeMaxLocal(context: Context, puntaje: Long) {
        val actual = getPrefs(context).getLong(KEY_PUNTAJE_MAX_LOCAL, 0L)
        if (puntaje > actual) {
            getPrefs(context).edit().putLong(KEY_PUNTAJE_MAX_LOCAL, puntaje).apply()
        }
    }

    fun getStockHerramientaLocal(context: Context, item: String): Int {
        val key = if (item == "raid") KEY_STOCK_RAID_LOCAL else KEY_STOCK_MATAMOSCAS_LOCAL
        val defaultVal = if (item == "raid") 3 else 1
        return getPrefs(context).getInt(key, defaultVal).coerceAtLeast(0)
    }

    fun setStockHerramientaLocal(context: Context, item: String, cantidad: Int) {
        val key = if (item == "raid") KEY_STOCK_RAID_LOCAL else KEY_STOCK_MATAMOSCAS_LOCAL
        getPrefs(context).edit().putInt(key, cantidad.coerceAtLeast(0)).apply()
    }

    // --- PROGRESO DE ESTRELLAS POR NIVEL ---
    fun guardarEstrellasNivel(context: Context, nivelId: Int, estrellas: Int) {
        if (nivelId <= 0 || estrellas <= 0) return
        val actual = obtenerEstrellasNivel(context, nivelId)
        val mejor = maxOf(actual, estrellas.coerceIn(0, 3))
        getPrefs(context).edit().putInt("$KEY_PREFIX_ESTRELLAS$nivelId", mejor).apply()
    }

    fun obtenerEstrellasNivel(context: Context, nivelId: Int): Int {
        return getPrefs(context).getInt("$KEY_PREFIX_ESTRELLAS$nivelId", 0).coerceIn(0, 3)
    }

    fun obtenerTotalEstrellas(context: Context): Int {
        return RepositorioNiveles.niveles.sumOf { obtenerEstrellasNivel(context, it.id) }
    }

    // --- ANIMACIÓN PENDIENTE DE MEOWL AL GANAR UN NIVEL ---
    fun guardarAnimacionMeowl(context: Context, desdeNivel: Int, haciaNivel: Int) {
        getPrefs(context).edit()
            .putInt(KEY_ANIM_MEOWL_DESDE, desdeNivel)
            .putInt(KEY_ANIM_MEOWL_HACIA, haciaNivel)
            .apply()
    }

    fun consumirAnimacionMeowl(context: Context): Pair<Int, Int>? {
        val prefs = getPrefs(context)
        val desde = prefs.getInt(KEY_ANIM_MEOWL_DESDE, -1)
        val hacia = prefs.getInt(KEY_ANIM_MEOWL_HACIA, -1)
        if (desde > 0 && hacia > 0 && desde != hacia) {
            prefs.edit()
                .remove(KEY_ANIM_MEOWL_DESDE)
                .remove(KEY_ANIM_MEOWL_HACIA)
                .apply()
            return Pair(desde, hacia)
        }
        return null
    }

    // --- PASE MENSUAL (RECOMPENSAS POR ESTRELLAS) ---
    fun obtenerRecompensasPaseReclamadas(context: Context): MutableSet<String> {
        val saved = getPrefs(context).getStringSet(KEY_PASE_RECLAMADOS, emptySet()) ?: emptySet()
        return saved.toMutableSet()
    }

    fun marcarRecompensaPaseReclamada(context: Context, tierId: String) {
        val actual = obtenerRecompensasPaseReclamadas(context)
        actual.add(tierId)
        getPrefs(context).edit().putStringSet(KEY_PASE_RECLAMADOS, actual).apply()
    }

    // --- ALIAS DEL JUGADOR ---
    fun getNombreJugador(context: Context): String {
        return getPrefs(context).getString(KEY_NOMBRE_JUGADOR, "") ?: ""
    }

    fun setNombreJugador(context: Context, nombre: String) {
        getPrefs(context).edit().putString(KEY_NOMBRE_JUGADOR, nombre).apply()
    }

    // --- SKINS DE MEOWL ---
    fun getSkinMeowlEquipada(context: Context): String {
        return getPrefs(context).getString(KEY_SKIN_MEOWL_EQUIPADA, SKIN_MEOWL_CLASICO)
            ?: SKIN_MEOWL_CLASICO
    }

    fun setSkinMeowlEquipada(context: Context, skinId: String) {
        getPrefs(context).edit().putString(KEY_SKIN_MEOWL_EQUIPADA, skinId).apply()
    }

    fun getSkinsMeowlDesbloqueadas(context: Context): MutableSet<String> {
        val saved = getPrefs(context).getStringSet(KEY_SKINS_MEOWL_PROPIAS, null)
        val set = saved?.toMutableSet() ?: mutableSetOf()
        set.add(SKIN_MEOWL_CLASICO)
        return set
    }

    fun desbloquearSkinMeowl(context: Context, skinId: String) {
        val actual = getSkinsMeowlDesbloqueadas(context)
        actual.add(skinId)
        getPrefs(context).edit().putStringSet(KEY_SKINS_MEOWL_PROPIAS, actual).apply()
    }

    fun aplicarTinteSkinMeowl(context: Context, imageView: ImageView, skinIdOverride: String? = null) {
        val skinId = skinIdOverride ?: getSkinMeowlEquipada(context)
        when (skinId) {
            SKIN_MEOWL_SELVA -> imageView.setColorFilter(
                Color.argb(120, 0x81, 0xB2, 0x9A),
                PorterDuff.Mode.SRC_ATOP
            )
            SKIN_MEOWL_DORADO -> imageView.setColorFilter(
                Color.argb(135, 0xF2, 0xCC, 0x8F),
                PorterDuff.Mode.SRC_ATOP
            )
            SKIN_MEOWL_NEON -> imageView.setColorFilter(
                Color.argb(130, 0x69, 0xD2, 0xE7),
                PorterDuff.Mode.SRC_ATOP
            )
            else -> imageView.clearColorFilter()
        }
    }

    // --- DIÁLOGO DE AJUSTES CON AUDIO, HÁPTICA, EFECTOS Y CIERRE DE SESIÓN CONFIRMADO ---
    fun mostrarDialogoAjustes(
        context: Context,
        onDismiss: (() -> Unit)? = null,
        onLogoutRequested: (() -> Unit)? = null
    ) {
        val density = context.resources.displayMetrics.density
        val padding = (24 * density).toInt()
        val spacing = (14 * density).toInt()

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
        }

        val switchSonido = Switch(context).apply {
            text = "Sonido y efectos de audio"
            textSize = 16f
            isChecked = isSonidoActivo(context)
            setOnCheckedChangeListener { _, isChecked ->
                setSonidoActivo(context, isChecked)
            }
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

        val paramsConEspacio = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = spacing
        }

        layout.addView(switchSonido, paramsConEspacio)
        layout.addView(switchVibracion, paramsConEspacio)
        layout.addView(
            switchEfectos,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val builder = AlertDialog.Builder(context)
            .setTitle("⚙️ Ajustes del Juego")
            .setView(layout)
            .setPositiveButton("Cerrar") { dialog, _ ->
                dialog.dismiss()
                onDismiss?.invoke()
            }
            .setOnDismissListener {
                onDismiss?.invoke()
            }

        if (onLogoutRequested != null) {
            builder.setNeutralButton("Cerrar sesión") { dialog, _ ->
                dialog.dismiss()
                AlertDialog.Builder(context)
                    .setTitle("Cerrar sesión")
                    .setMessage("¿Seguro que deseas cerrar sesión? Se desconectará tu cuenta actual y volverás al inicio.")
                    .setPositiveButton("Sí, cerrar sesión") { _, _ ->
                        onLogoutRequested.invoke()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }

        builder.show()
    }
}

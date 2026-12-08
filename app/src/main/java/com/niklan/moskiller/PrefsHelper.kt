package com.niklan.moskiller

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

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
    const val SKIN_MEOWL_ARTICO = "meowl_artico"
    const val SKIN_MEOWL_PIRATA = "meowl_pirata"
    const val SKIN_MEOWL_NINJA = "meowl_ninja"
    const val SKIN_MEOWL_MAGO = "meowl_mago"
    const val SKIN_MEOWL_VOLCAN = "meowl_volcan"
    const val SKIN_MEOWL_COSMICO = "meowl_cosmico"

    @Volatile private var sonidoActivoCache: Boolean? = null
    @Volatile private var vibracionActivaCache: Boolean? = null
    @Volatile private var efectosActivosCache: Boolean? = null

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // --- PREFERENCIAS DE AUDIO, HÁPTICA Y EFECTOS ---
    fun isSonidoActivo(context: Context): Boolean {
        return sonidoActivoCache ?: getPrefs(context).getBoolean(KEY_SONIDO, true).also {
            sonidoActivoCache = it
        }
    }

    fun setSonidoActivo(context: Context, activo: Boolean) {
        sonidoActivoCache = activo
        getPrefs(context).edit().putBoolean(KEY_SONIDO, activo).apply()
    }

    fun isVibracionActiva(context: Context): Boolean {
        return vibracionActivaCache ?: getPrefs(context).getBoolean(KEY_VIBRACION, true).also {
            vibracionActivaCache = it
        }
    }

    fun setVibracionActiva(context: Context, activa: Boolean) {
        vibracionActivaCache = activa
        getPrefs(context).edit().putBoolean(KEY_VIBRACION, activa).apply()
    }

    fun isEfectosActivos(context: Context): Boolean {
        return efectosActivosCache ?: getPrefs(context).getBoolean(KEY_EFECTOS, true).also {
            efectosActivosCache = it
        }
    }

    fun setEfectosActivos(context: Context, activos: Boolean) {
        efectosActivosCache = activos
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

    fun guardarPerfilLocalBatch(
        context: Context,
        monedas: Long,
        exp: Long,
        recordInfinito: Long,
        stockRaid: Int,
        stockMatamoscas: Int,
        nombreJugador: String?,
        estrellasPorNivel: Map<Int, Int>,
        paseReclamados: Set<String>,
        skinsDesbloqueadas: Set<String>,
        skinEquipada: String?
    ) {
        getPrefs(context).edit().apply {
            putLong(KEY_MONEDAS_LOCAL, monedas.coerceAtLeast(0L))
            putLong(KEY_EXP_LOCAL, exp.coerceAtLeast(0L))
            putLong(KEY_RECORD_INFINITO_LOCAL, maxOf(getRecordInfinitoLocal(context), recordInfinito))
            putInt(KEY_STOCK_RAID_LOCAL, stockRaid.coerceAtLeast(0))
            putInt(KEY_STOCK_MATAMOSCAS_LOCAL, stockMatamoscas.coerceAtLeast(0))
            if (!nombreJugador.isNullOrBlank()) {
                putString(KEY_NOMBRE_JUGADOR, nombreJugador)
            }
            for ((nivelId, estrellas) in estrellasPorNivel) {
                if (nivelId > 0 && estrellas > 0) {
                    putInt(
                        "$KEY_PREFIX_ESTRELLAS$nivelId",
                        maxOf(obtenerEstrellasNivel(context, nivelId), estrellas.coerceIn(0, 3))
                    )
                }
            }
            putStringSet(KEY_PASE_RECLAMADOS, paseReclamados.toSet())
            putStringSet(
                KEY_SKINS_MEOWL_PROPIAS,
                skinsDesbloqueadas.toMutableSet().apply { add(SKIN_MEOWL_CLASICO) }
            )
            if (!skinEquipada.isNullOrBlank()) {
                putString(KEY_SKIN_MEOWL_EQUIPADA, skinEquipada)
            }
        }.apply()
    }

    fun getMeowlSkinDrawableRes(skinId: String): Int {
        return MeowlSkins.porId(skinId).drawableRes
    }

    fun aplicarTinteSkinMeowl(context: Context, imageView: ImageView, skinIdOverride: String? = null) {
        val skinId = skinIdOverride ?: getSkinMeowlEquipada(context)
        imageView.clearColorFilter()
        imageView.setImageResource(getMeowlSkinDrawableRes(skinId))
    }

    // --- DIÁLOGO DE AJUSTES CON AUDIO, HÁPTICA, EFECTOS Y CIERRE DE SESIÓN CONFIRMADO ---
    fun mostrarDialogoAjustes(
        context: Context,
        onDismiss: (() -> Unit)? = null,
        onLogoutRequested: (() -> Unit)? = null
    ) {
        if (context is Activity && (context.isFinishing || context.isDestroyed)) return

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_ajustes, null)
        val swSonido = view.findViewById<MaterialSwitch>(R.id.swAjusteSonido)
        val swVibracion = view.findViewById<MaterialSwitch>(R.id.swAjusteVibracion)
        val swEfectos = view.findViewById<MaterialSwitch>(R.id.swAjusteEfectos)
        val btnCreditos = view.findViewById<MaterialButton>(R.id.btnAjustesCreditos)
        val dividerLogout = view.findViewById<View>(R.id.dividerAjustesLogout)
        val btnLogout = view.findViewById<MaterialButton>(R.id.btnAjustesLogout)
        val btnCerrar = view.findViewById<MaterialButton>(R.id.btnAjustesCerrar)

        // Colores de los switches definidos en XML (res/color/mil_set_switch_*.xml)
        swSonido.isChecked = isSonidoActivo(context)
        swSonido.setOnCheckedChangeListener { _, isChecked ->
            setSonidoActivo(context, isChecked)
        }

        swVibracion.isChecked = isVibracionActiva(context)
        swVibracion.setOnCheckedChangeListener { _, isChecked ->
            setVibracionActiva(context, isChecked)
        }

        swEfectos.isChecked = isEfectosActivos(context)
        swEfectos.setOnCheckedChangeListener { _, isChecked ->
            setEfectosActivos(context, isChecked)
        }

        val dialog = DialogHelper.crearDialogoTarjeta(context, view)
        dialog.setOnDismissListener {
            onDismiss?.invoke()
        }

        AnimUtils.aplicarFeedbackTactil(btnCreditos)
        btnCreditos.setOnClickListener {
            DialogHelper.mostrarCreditos(context)
        }

        AnimUtils.aplicarFeedbackTactil(btnCerrar)
        btnCerrar.setOnClickListener {
            dialog.dismiss()
        }

        if (onLogoutRequested != null) {
            dividerLogout.visibility = View.VISIBLE
            btnLogout.visibility = View.VISIBLE
            AnimUtils.aplicarFeedbackTactil(btnLogout)
            btnLogout.setOnClickListener {
                dialog.dismiss()
                DialogHelper.mostrarConfirmacion(
                    context = context,
                    titulo = "Cerrar sesión",
                    mensaje = "¿Seguro que deseas cerrar sesión? Se desconectará tu cuenta actual y volverás al inicio.",
                    textoConfirmar = "Sí, cerrar sesión",
                    iconoRes = R.drawable.ic_logout,
                    colorAcentoRes = R.color.jungle_terracotta,
                    onConfirmar = onLogoutRequested
                )
            }
        }

        dialog.show()
    }
}

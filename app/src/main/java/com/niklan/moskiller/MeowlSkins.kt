package com.niklan.moskiller

import android.graphics.Color
import android.widget.ImageView
import androidx.annotation.DrawableRes

/**
 * Catálogo central de avatares (skins) de Meowl.
 * Cada skin define su arte vectorial, precio y rareza; la rareza determina el marco del avatar.
 */
object MeowlSkins {

    enum class Rareza(val etiqueta: String, val colorHex: String, @DrawableRes val marcoRes: Int) {
        COMUN("Común", "#F2CC8F", R.drawable.bg_avatar_frame),
        RARO("Raro", "#69D2E7", R.drawable.bg_avatar_frame_raro),
        EPICO("Épico", "#B388FF", R.drawable.bg_avatar_frame_epico),
        LEGENDARIO("Legendario", "#FFB300", R.drawable.bg_avatar_frame_legendario),
        MITICO("Mítico", "#FF80AB", R.drawable.bg_avatar_frame_mitico);

        val color: Int get() = Color.parseColor(colorHex)
    }

    data class Skin(
        val id: String,
        val nombre: String,
        val descripcion: String,
        val costo: Long,
        val rareza: Rareza,
        @DrawableRes val drawableRes: Int
    )

    val CATALOGO: List<Skin> = listOf(
        Skin(PrefsHelper.SKIN_MEOWL_CLASICO, "Meowl Clásico",
            "Guardián original de las praderas", 0L, Rareza.COMUN, R.drawable.ic_meowl),
        Skin(PrefsHelper.SKIN_MEOWL_SELVA, "Meowl Explorador",
            "Camuflaje verde y hoja de la selva profunda", 40L, Rareza.RARO, R.drawable.ic_meowl_selva),
        Skin(PrefsHelper.SKIN_MEOWL_ARTICO, "Meowl Ártico",
            "Plumaje de nieve y bufanda tejida", 60L, Rareza.RARO, R.drawable.ic_meowl_artico),
        Skin(PrefsHelper.SKIN_MEOWL_DORADO, "Meowl Dorado",
            "Plumaje bañado en oro y corona del templo", 80L, Rareza.EPICO, R.drawable.ic_meowl_dorado),
        Skin(PrefsHelper.SKIN_MEOWL_PIRATA, "Meowl Pirata",
            "Parche, tricornio y alma de corsario", 100L, Rareza.EPICO, R.drawable.ic_meowl_pirata),
        Skin(PrefsHelper.SKIN_MEOWL_NEON, "Meowl Neón",
            "Visor cibernético del río encantado", 120L, Rareza.EPICO, R.drawable.ic_meowl_neon),
        Skin(PrefsHelper.SKIN_MEOWL_NINJA, "Meowl Ninja",
            "Sigiloso cazador de mosquitos nocturnos", 160L, Rareza.LEGENDARIO, R.drawable.ic_meowl_ninja),
        Skin(PrefsHelper.SKIN_MEOWL_MAGO, "Meowl Arcano",
            "Hechicero de estrellas y lunas", 200L, Rareza.LEGENDARIO, R.drawable.ic_meowl_mago),
        Skin(PrefsHelper.SKIN_MEOWL_VOLCAN, "Meowl Volcánico",
            "Forjado en lava, arde de pura furia", 250L, Rareza.LEGENDARIO, R.drawable.ic_meowl_volcan),
        Skin(PrefsHelper.SKIN_MEOWL_COSMICO, "Meowl Cósmico",
            "Guardián galáctico con anillo estelar", 400L, Rareza.MITICO, R.drawable.ic_meowl_cosmico)
    )

    fun porId(id: String?): Skin = CATALOGO.firstOrNull { it.id == id } ?: CATALOGO.first()

    /** Aplica el marco (fondo) correspondiente a la rareza de la skin. */
    fun aplicarMarco(imageView: ImageView, skinId: String?) {
        imageView.setBackgroundResource(porId(skinId).rareza.marcoRes)
    }
}

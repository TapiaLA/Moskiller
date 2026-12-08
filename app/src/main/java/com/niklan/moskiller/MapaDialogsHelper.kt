package com.niklan.moskiller

import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator

data class RecompensaPaseInfo(
    val id: String,
    val estrellasRequeridas: Int,
    val monedasRecompensa: Long,
    val titulo: String
)

object MapaDialogsHelper {

    /**
     * Muestra el diálogo tarjeta con el resumen táctico de un nivel del mapa.
     */
    fun mostrarResumenNivel(
        context: Context,
        config: NivelConfig,
        estrellasActuales: Int,
        onJugar: () -> Unit
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_resumen_nivel, null)

        val cardResumen = view.findViewById<MaterialCardView>(R.id.cardResumenNivel)
        val ivModoIcon = view.findViewById<ImageView>(R.id.ivNivelModoIcon)
        val tvModoBadge = view.findViewById<TextView>(R.id.tvNivelModoBadge)
        val tvTitulo = view.findViewById<TextView>(R.id.tvNivelTitulo)
        val estrella1 = view.findViewById<ImageView>(R.id.ivNivelEstrella1)
        val estrella2 = view.findViewById<ImageView>(R.id.ivNivelEstrella2)
        val estrella3 = view.findViewById<ImageView>(R.id.ivNivelEstrella3)
        val tvDescripcion = view.findViewById<TextView>(R.id.tvNivelDescripcion)
        val tvMeta = view.findViewById<TextView>(R.id.tvNivelMeta)
        val tvDuracion = view.findViewById<TextView>(R.id.tvNivelDuracion)
        val layoutMosquitos = view.findViewById<LinearLayout>(R.id.layoutTiposMosquitos)
        val btnCerrar = view.findViewById<MaterialButton>(R.id.btnNivelCerrar)
        val btnJugar = view.findViewById<MaterialButton>(R.id.btnNivelJugar)

        val modoNombre = when (config.modo) {
            ModoJuego.ATAQUE -> "MODO ATAQUE"
            ModoJuego.DEFENSA -> "MODO DEFENSA"
            ModoJuego.INFINITO -> "MODO INFINITO"
        }

        val (accentColor, iconRes, bgRes, btnTextColor) = when {
            config.esEspecial -> TemaModoNivel(
                accentColor = ContextCompat.getColor(context, R.color.mil_gold),
                iconRes = R.drawable.ic_crown,
                bgRes = R.drawable.bg_node_special,
                buttonTextColor = ContextCompat.getColor(context, R.color.jungle_navy)
            )
            config.modo == ModoJuego.ATAQUE -> TemaModoNivel(
                accentColor = ContextCompat.getColor(context, R.color.mil_gold),
                iconRes = R.drawable.ic_sword,
                bgRes = R.drawable.bg_node_attack,
                buttonTextColor = Color.WHITE
            )
            config.modo == ModoJuego.DEFENSA -> TemaModoNivel(
                accentColor = ContextCompat.getColor(context, R.color.mil_node_red),
                iconRes = R.drawable.ic_shield,
                bgRes = R.drawable.bg_node_defense,
                buttonTextColor = Color.WHITE
            )
            else -> TemaModoNivel(
                accentColor = ContextCompat.getColor(context, R.color.mil_gold),
                iconRes = R.drawable.ic_infinity,
                bgRes = R.drawable.bg_node_attack,
                buttonTextColor = Color.WHITE
            )
        }

        ivModoIcon.setImageResource(iconRes)
        ivModoIcon.setBackgroundResource(bgRes)
        tvModoBadge.text = if (config.esEspecial) "ESPECIAL · $modoNombre" else modoNombre
        tvModoBadge.setTextColor(accentColor)
        tvTitulo.text = "Nivel ${config.id}"

        // Botón metálico: sin tinte plano para que se vea el drawable del kit militar
        val milText = ContextCompat.getColor(context, R.color.mil_text)
        btnJugar.backgroundTintList = null
        btnJugar.setBackgroundResource(
            if (config.modo == ModoJuego.DEFENSA && !config.esEspecial) R.drawable.bg_btn_metal_red
            else R.drawable.bg_btn_metal_green
        )
        btnJugar.setTextColor(milText)
        btnJugar.iconTint = ColorStateList.valueOf(milText)

        val estrellasSeguras = estrellasActuales.coerceIn(0, 3)
        listOf(estrella1, estrella2, estrella3).forEachIndexed { index, starView ->
            val icon = if (index + 1 <= estrellasSeguras) {
                R.drawable.ic_star_filled
            } else {
                R.drawable.ic_star_empty
            }
            starView.setImageResource(icon)
        }

        tvDescripcion.text = when (config.modo) {
            ModoJuego.ATAQUE -> "Elimina mosquitos antes de que termine el tiempo."
            ModoJuego.DEFENSA -> "Protege a Meowl en el centro. ¡No dejes que la toquen!"
            ModoJuego.INFINITO -> "Sobrevive el mayor tiempo posible."
        }
        tvMeta.text = "${config.metaBajas} bajas"
        tvDuracion.text = "${config.duracionSegundos}s"

        poblarChipsMosquitos(context, layoutMosquitos, config.tiposPermitidos)

        val dialog = DialogHelper.crearDialogoTarjeta(context, view)

        AnimUtils.aplicarFeedbackTactil(btnCerrar)
        AnimUtils.aplicarFeedbackTactil(btnJugar)

        btnCerrar.setOnClickListener { dialog.dismiss() }
        btnJugar.setOnClickListener {
            dialog.dismiss()
            onJugar()
        }

        dialog.show()
    }

    /**
     * Muestra el diálogo del Pase Mensual con progreso de estrellas y cofres reclamables.
     */
    fun mostrarPaseMensual(
        context: Context,
        totalEstrellas: Int,
        maxEstrellas: Int,
        hitos: List<RecompensaPaseInfo>,
        reclamados: Set<String>,
        onReclamar: (RecompensaPaseInfo) -> Unit
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_pase_mensual, null)

        val tvContador = view.findViewById<TextView>(R.id.tvPaseContador)
        val pbProgreso = view.findViewById<LinearProgressIndicator>(R.id.pbPaseProgreso)
        val layoutHitos = view.findViewById<LinearLayout>(R.id.layoutHitosPase)
        val btnCerrar = view.findViewById<MaterialButton>(R.id.btnPaseCerrar)

        val safeMax = maxEstrellas.coerceAtLeast(1)
        val estrellasClamped = totalEstrellas.coerceIn(0, safeMax)
        val targetProgress = estrellasClamped * 100
        val efectosActivos = PrefsHelper.isEfectosActivos(context)

        tvContador.text = "★ $totalEstrellas / $maxEstrellas"
        pbProgreso.max = safeMax * 100
        pbProgreso.progress = if (efectosActivos) 0 else targetProgress

        val reclamadosLocal = reclamados.toMutableSet()
        val inflater = LayoutInflater.from(context)

        for (hito in hitos) {
            val itemView = inflater.inflate(R.layout.item_hito_pase, layoutHitos, false)
            val cardHito = itemView.findViewById<MaterialCardView>(R.id.cardHitoPase)
            val ivCofre = itemView.findViewById<ImageView>(R.id.ivHitoCofre)
            val tvTitulo = itemView.findViewById<TextView>(R.id.tvHitoTitulo)
            val tvRequisito = itemView.findViewById<TextView>(R.id.tvHitoRequisito)
            val tvPremio = itemView.findViewById<TextView>(R.id.tvHitoPremio)
            val btnReclamar = itemView.findViewById<MaterialButton>(R.id.btnHitoReclamar)

            tvTitulo.text = hito.titulo
            tvRequisito.text = "Requiere ★ ${hito.estrellasRequeridas}"
            tvPremio.text = "+${hito.monedasRecompensa} monedas"

            fun actualizarEstadoHito(yaReclamado: Boolean) {
                val alcanzable = totalEstrellas >= hito.estrellasRequeridas
                ivCofre.setImageResource(obtenerDrawableCofre(hito.id, yaReclamado))

                when {
                    yaReclamado -> {
                        cardHito.strokeColor = ContextCompat.getColor(context, R.color.mil_green_dark)
                        btnReclamar.text = "Reclamado ✓"
                        btnReclamar.isEnabled = false
                        btnReclamar.backgroundTintList = null
                        btnReclamar.setBackgroundResource(R.drawable.bg_panel_inset)
                        btnReclamar.setTextColor(ContextCompat.getColor(context, R.color.mil_green_light))
                        AnimUtils.cancelarFeedbackTactil(btnReclamar)
                        btnReclamar.setOnTouchListener(null)
                    }
                    alcanzable -> {
                        cardHito.strokeColor = ContextCompat.getColor(context, R.color.mil_gold)
                        btnReclamar.text = "Reclamar"
                        btnReclamar.isEnabled = true
                        btnReclamar.backgroundTintList = null
                        btnReclamar.setBackgroundResource(R.drawable.bg_btn_metal_green)
                        btnReclamar.setTextColor(ContextCompat.getColor(context, R.color.mil_text))
                        AnimUtils.aplicarFeedbackTactil(btnReclamar)
                        btnReclamar.setOnClickListener {
                            if (!reclamadosLocal.add(hito.id)) return@setOnClickListener
                            AnimUtils.animarPulsoPop(ivCofre)
                            onReclamar(hito)
                            actualizarEstadoHito(yaReclamado = true)
                        }
                    }
                    else -> {
                        val faltan = (hito.estrellasRequeridas - totalEstrellas).coerceAtLeast(1)
                        cardHito.strokeColor = ContextCompat.getColor(context, R.color.mil_metal_edge)
                        btnReclamar.text = "Faltan $faltan★"
                        btnReclamar.isEnabled = false
                        btnReclamar.backgroundTintList = null
                        btnReclamar.setBackgroundResource(R.drawable.bg_panel_inset)
                        btnReclamar.setTextColor(ContextCompat.getColor(context, R.color.mil_text_muted))
                        AnimUtils.cancelarFeedbackTactil(btnReclamar)
                        btnReclamar.setOnTouchListener(null)
                    }
                }
            }

            actualizarEstadoHito(yaReclamado = reclamadosLocal.contains(hito.id))
            layoutHitos.addView(itemView)
        }

        val dialog = DialogHelper.crearDialogoTarjeta(context, view)

        AnimUtils.aplicarFeedbackTactil(btnCerrar)
        btnCerrar.setOnClickListener { dialog.dismiss() }

        val progressAnimator = if (efectosActivos && targetProgress > 0) {
            ObjectAnimator.ofInt(pbProgreso, "progress", 0, targetProgress).apply {
                duration = 580L
                interpolator = DecelerateInterpolator()
            }
        } else {
            null
        }

        dialog.setOnDismissListener {
            progressAnimator?.cancel()
            AnimUtils.cancelarFeedbackTactil(btnCerrar)
            for (i in 0 until layoutHitos.childCount) {
                val hitoView = layoutHitos.getChildAt(i) ?: continue
                hitoView.animate().setListener(null)
                hitoView.animate().cancel()
                hitoView.findViewById<ImageView>(R.id.ivHitoCofre)?.let { iv ->
                    iv.animate().setListener(null)
                    iv.animate().cancel()
                }
                hitoView.findViewById<MaterialButton>(R.id.btnHitoReclamar)?.let { btn ->
                    AnimUtils.cancelarFeedbackTactil(btn)
                    btn.animate().setListener(null)
                    btn.animate().cancel()
                }
            }
        }

        dialog.show()
        progressAnimator?.start()
    }

    private fun poblarChipsMosquitos(
        context: Context,
        container: LinearLayout,
        tipos: List<TipoMosquito>
    ) {
        container.removeAllViews()
        if (tipos.isEmpty()) return

        val density = context.resources.displayMetrics.density
        val halfGapPx = (3 * density).toInt()
        val rowMarginTopPx = (6 * density).toInt()
        val inflater = LayoutInflater.from(context)

        tipos.chunked(2).forEachIndexed { rowIndex, pair ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIndex > 0) topMargin = rowMarginTopPx
                }
            }

            pair.forEachIndexed { colIndex, tipo ->
                val chipView = inflater.inflate(R.layout.item_chip_mosquito, row, false)
                val cardChip = chipView.findViewById<MaterialCardView>(R.id.cardChipMosquito)
                val ivChip = chipView.findViewById<ImageView>(R.id.ivChipMosquito)
                val tvChip = chipView.findViewById<TextView>(R.id.tvChipMosquito)

                val (iconRes, label, strokeColor) = when (tipo) {
                    TipoMosquito.BASE -> Triple(
                        R.drawable.ic_mosquito,
                        "Base",
                        ContextCompat.getColor(context, R.color.mil_metal_light)
                    )
                    TipoMosquito.BLINDADO -> Triple(
                        R.drawable.ic_mosquito_armored,
                        "Blindado (3)",
                        ContextCompat.getColor(context, R.color.jungle_river)
                    )
                    TipoMosquito.VENENOSO -> Triple(
                        R.drawable.ic_mosquito_venom,
                        "Venenoso",
                        ContextCompat.getColor(context, R.color.jungle_lime)
                    )
                    TipoMosquito.EXPLOSIVO -> Triple(
                        R.drawable.ic_mosquito_explosive,
                        "Explosivo",
                        ContextCompat.getColor(context, R.color.jungle_crimson)
                    )
                }

                ivChip.setImageResource(iconRes)
                tvChip.text = label
                cardChip.strokeColor = strokeColor

                chipView.layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    if (colIndex == 0) marginEnd = halfGapPx else marginStart = halfGapPx
                }
                row.addView(chipView)
            }

            if (pair.size == 1) {
                val spacer = Space(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    ).apply {
                        marginStart = halfGapPx
                    }
                }
                row.addView(spacer)
            }

            container.addView(row)
        }
    }

    private fun obtenerDrawableCofre(tierId: String, yaReclamado: Boolean): Int {
        if (yaReclamado) return R.drawable.ic_chest_open
        return when (tierId) {
            "tier_3" -> R.drawable.ic_chest_bronze
            "tier_6" -> R.drawable.ic_chest_silver
            "tier_12" -> R.drawable.ic_chest_gold
            "tier_18" -> R.drawable.ic_chest_legendary
            else -> R.drawable.ic_chest
        }
    }

    private data class TemaModoNivel(
        val accentColor: Int,
        val iconRes: Int,
        val bgRes: Int,
        val buttonTextColor: Int
    )
}

package com.niklan.moskiller

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat

enum class EstiloConfirmacion {
    COMPRA,
    REINICIAR,
    PELIGRO
}

object GameJuice {

    @SuppressLint("ClickableViewAccessibility")
    fun View.aplicarReboteTactil() {
        setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(0.93f)
                        .scaleY(0.93f)
                        .setDuration(75L)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(190L)
                        .setInterpolator(OvershootInterpolator(2.3f))
                        .start()
                }
            }
            false
        }
    }

    fun mostrarDialogoConJuice(dialog: AlertDialog, contentView: View) {
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()

        // Ancho cómodo (~90% de pantalla, máximo 360dp)
        val dm = contentView.resources.displayMetrics
        val maxAncho = (360 * dm.density).toInt()
        val anchoDeseado = ((dm.widthPixels * 0.90f).toInt()).coerceAtMost(maxAncho)
        dialog.window?.setLayout(anchoDeseado, ViewGroup.LayoutParams.WRAP_CONTENT)

        contentView.scaleX = 0.88f
        contentView.scaleY = 0.88f
        contentView.alpha = 0f
        contentView.animate()
            .scaleX(1.0f)
            .scaleY(1.0f)
            .alpha(1.0f)
            .setDuration(180L)
            .setInterpolator(OvershootInterpolator(1.15f))
            .start()
    }

    fun mostrarDialogoConfirmacion(
        context: Context,
        titulo: String,
        mensaje: String,
        textoConfirmar: String,
        estilo: EstiloConfirmacion,
        chipDestacado: String? = null,
        onConfirmar: () -> Unit
    ): AlertDialog {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_confirm_action, null)

        val header = view.findViewById<LinearLayout>(R.id.headerConfirmModal)
        val ivIcono = view.findViewById<ImageView>(R.id.ivIconoConfirm)
        val tvTitulo = view.findViewById<TextView>(R.id.tvTituloConfirm)
        val tvMensaje = view.findViewById<TextView>(R.id.tvMensajeConfirm)
        val tvChip = view.findViewById<TextView>(R.id.tvChipDestacadoConfirm)
        val btnCancelar = view.findViewById<Button>(R.id.btnCancelarConfirm)
        val btnAceptar = view.findViewById<Button>(R.id.btnAceptarConfirm)

        tvTitulo.text = titulo.uppercase()
        tvMensaje.text = mensaje
        btnAceptar.text = textoConfirmar.uppercase()

        if (!chipDestacado.isNullOrBlank()) {
            tvChip.text = chipDestacado
            tvChip.visibility = View.VISIBLE
        } else {
            tvChip.visibility = View.GONE
        }

        when (estilo) {
            EstiloConfirmacion.COMPRA -> {
                header.setBackgroundResource(R.drawable.bg_modal_header_wood)
                tvTitulo.setTextColor(ContextCompat.getColor(context, R.color.jungle_navy))
                ivIcono.setImageResource(R.drawable.ic_chest)
                btnAceptar.setBackgroundResource(R.drawable.btn_arcade_orange)
            }
            EstiloConfirmacion.REINICIAR -> {
                header.setBackgroundResource(R.drawable.bg_modal_header_orange)
                tvTitulo.setTextColor(ContextCompat.getColor(context, R.color.white))
                ivIcono.setImageResource(R.drawable.ic_restart)
                btnAceptar.setBackgroundResource(R.drawable.btn_arcade_orange)
            }
            EstiloConfirmacion.PELIGRO -> {
                header.setBackgroundResource(R.drawable.bg_modal_header_crimson)
                tvTitulo.setTextColor(ContextCompat.getColor(context, R.color.white))
                ivIcono.setImageResource(R.drawable.ic_warning_badge)
                btnAceptar.setBackgroundResource(R.drawable.btn_arcade_crimson)
            }
        }

        btnCancelar.aplicarReboteTactil()
        btnAceptar.aplicarReboteTactil()

        val dialog = AlertDialog.Builder(context)
            .setView(view)
            .setCancelable(true)
            .create()

        btnCancelar.setOnClickListener { dialog.dismiss() }
        btnAceptar.setOnClickListener {
            dialog.dismiss()
            onConfirmar()
        }

        mostrarDialogoConJuice(dialog, view)
        return dialog
    }

    fun crearPulsoNodoActivo(target: View): AnimatorSet {
        val sx = ObjectAnimator.ofFloat(target, "scaleX", 1.0f, 1.09f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val sy = ObjectAnimator.ofFloat(target, "scaleY", 1.0f, 1.09f).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        return AnimatorSet().apply {
            playTogether(sx, sy)
            duration = 850L
            interpolator = AccelerateDecelerateInterpolator()
        }
    }

    fun crearFlotacionMeowl(target: View, baseY: Float, amplitudPx: Float): ObjectAnimator {
        return ObjectAnimator.ofFloat(target, "translationY", baseY, baseY - amplitudPx).apply {
            duration = 1100L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
    }
}

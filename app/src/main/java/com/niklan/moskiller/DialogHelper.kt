package com.niklan.moskiller

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

object DialogHelper {

    private fun isContextInvalid(context: Context): Boolean {
        return context is Activity && (context.isFinishing || context.isDestroyed)
    }

    fun crearDialogoTarjeta(
        context: Context,
        view: View,
        cancelable: Boolean = true
    ): AlertDialog {
        val dialog = AlertDialog.Builder(context, R.style.ThemeOverlay_Moskiller_Dialog)
            .setView(view)
            .setCancelable(cancelable)
            .create()

        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.setDimAmount(0.72f)
            window.setWindowAnimations(
                if (PrefsHelper.isEfectosActivos(context)) R.style.Animation_Moskiller_Dialog else 0
            )
        }

        dialog.setOnShowListener {
            dialog.window?.let { window ->
                val dm = context.resources.displayMetrics
                val width = minOf((dm.widthPixels * 0.90f).toInt(), (380 * dm.density).toInt())
                window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
        return dialog
    }

    fun mostrarConfirmacion(
        context: Context,
        titulo: String,
        mensaje: String,
        textoConfirmar: String,
        textoCancelar: String = "Cancelar",
        @DrawableRes iconoRes: Int = R.drawable.ic_warning_badge,
        @ColorRes colorAcentoRes: Int = R.color.jungle_crimson,
        onConfirmar: () -> Unit
    ) {
        if (isContextInvalid(context)) return

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_confirmacion, null)
        val ivIcon = view.findViewById<ImageView>(R.id.ivConfirmIcon)
        val tvTitulo = view.findViewById<TextView>(R.id.tvConfirmTitulo)
        val acento = view.findViewById<View>(R.id.viewConfirmAcento)
        val tvMensaje = view.findViewById<TextView>(R.id.tvConfirmMensaje)
        val btnCancelar = view.findViewById<MaterialButton>(R.id.btnConfirmCancelar)
        val btnAceptar = view.findViewById<MaterialButton>(R.id.btnConfirmAceptar)

        // El botón de confirmar usa el fondo metálico rojo del layout (sin tinte plano);
        // el color de acento se muestra en la barra bajo el título.
        acento.setBackgroundColor(ContextCompat.getColor(context, colorAcentoRes))
        ivIcon.setImageResource(iconoRes)
        tvTitulo.text = titulo
        tvMensaje.text = mensaje
        btnCancelar.text = textoCancelar
        btnAceptar.text = textoConfirmar

        AnimUtils.aplicarFeedbackTactil(btnCancelar)
        AnimUtils.aplicarFeedbackTactil(btnAceptar)

        val dialog = crearDialogoTarjeta(context, view, cancelable = true)
        btnCancelar.setOnClickListener { dialog.dismiss() }
        btnAceptar.setOnClickListener {
            dialog.dismiss()
            onConfirmar()
        }
        dialog.show()
    }

    fun mostrarConfirmacionCompra(
        context: Context,
        titulo: String,
        nombreItem: String,
        descripcionItem: String,
        @DrawableRes iconoItemRes: Int,
        costo: Long,
        saldoActual: Long,
        usarMarcoAvatar: Boolean = false,
        @DrawableRes marcoAvatarRes: Int = R.drawable.bg_avatar_frame,
        onConfirmar: () -> Unit
    ) {
        if (isContextInvalid(context)) return

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_confirmar_compra, null)
        val tvTitulo = view.findViewById<TextView>(R.id.tvCompraTitulo)
        val ivPreview = view.findViewById<ImageView>(R.id.ivCompraPreview)
        val tvNombre = view.findViewById<TextView>(R.id.tvCompraNombre)
        val tvDescripcion = view.findViewById<TextView>(R.id.tvCompraDescripcion)
        val tvCosto = view.findViewById<TextView>(R.id.tvCompraCosto)
        val tvSaldoRestante = view.findViewById<TextView>(R.id.tvCompraSaldoRestante)
        val btnCancelar = view.findViewById<MaterialButton>(R.id.btnCompraCancelar)
        val btnConfirmar = view.findViewById<MaterialButton>(R.id.btnCompraConfirmar)

        tvTitulo.text = titulo
        ivPreview.setImageResource(iconoItemRes)
        val density = context.resources.displayMetrics.density
        if (usarMarcoAvatar) {
            ivPreview.setBackgroundResource(marcoAvatarRes)
            val pad = (10 * density).toInt()
            ivPreview.setPadding(pad, pad, pad, pad)
        } else {
            ivPreview.background = null
            val pad = (6 * density).toInt()
            ivPreview.setPadding(pad, pad, pad, pad)
        }

        tvNombre.text = nombreItem
        tvDescripcion.text = descripcionItem
        tvCosto.text = "$costo monedas"
        tvSaldoRestante.text = "${saldoActual - costo} monedas"

        AnimUtils.aplicarFeedbackTactil(btnCancelar)
        AnimUtils.aplicarFeedbackTactil(btnConfirmar)

        val dialog = crearDialogoTarjeta(context, view, cancelable = true)
        btnCancelar.setOnClickListener { dialog.dismiss() }
        btnConfirmar.setOnClickListener {
            dialog.dismiss()
            onConfirmar()
        }
        dialog.show()
    }

    fun mostrarCreditos(context: Context) {
        if (isContextInvalid(context)) return

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_creditos, null)
        val btnCerrar = view.findViewById<MaterialButton>(R.id.btnCreditosCerrar)
        AnimUtils.aplicarFeedbackTactil(btnCerrar)

        val dialog = crearDialogoTarjeta(context, view, cancelable = true)
        btnCerrar.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}

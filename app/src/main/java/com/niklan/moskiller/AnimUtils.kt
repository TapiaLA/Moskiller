package com.niklan.moskiller

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.TimeInterpolator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

object AnimUtils {

    private val decelerateInterpolator = DecelerateInterpolator()
    private val overshootTouchInterpolator = OvershootInterpolator(2.0f)
    private val decelerateShakeInterpolator = DecelerateInterpolator(1.5f)

    private fun animarEscalaTactil(
        view: View,
        targetScale: Float,
        durationMs: Long,
        interpolator: TimeInterpolator
    ) {
        val existing = view.getTag(R.id.tag_touch_scale_animator) as? ObjectAnimator
        view.setTag(R.id.tag_touch_scale_animator, null)
        existing?.cancel()

        val animator = ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, targetScale),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, targetScale)
        ).apply {
            duration = durationMs
            this.interpolator = interpolator
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (view.getTag(R.id.tag_touch_scale_animator) === animation) {
                        view.setTag(R.id.tag_touch_scale_animator, null)
                    }
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (view.getTag(R.id.tag_touch_scale_animator) === animation) {
                        view.setTag(R.id.tag_touch_scale_animator, null)
                    }
                }
            })
        }
        view.setTag(R.id.tag_touch_scale_animator, animator)
        animator.start()
    }

    fun cancelarFeedbackTactil(view: View) {
        val existing = view.getTag(R.id.tag_touch_scale_animator) as? ObjectAnimator
        view.setTag(R.id.tag_touch_scale_animator, null)
        existing?.cancel()
        view.scaleX = 1f
        view.scaleY = 1f
    }

    /** Vibración corta de "tecla" al pulsar un botón, respetando el ajuste de vibración. */
    fun vibrarPulsacion(view: View) {
        if (view.isEnabled && PrefsHelper.isVibracionActiva(view.context)) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun aplicarFeedbackTactil(view: View, scaleDown: Float = 0.93f) {
        var isPressedDown = false
        view.setOnTouchListener { v, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                vibrarPulsacion(v)
            }
            if (!PrefsHelper.isEfectosActivos(v.context)) {
                isPressedDown = false
                cancelarFeedbackTactil(v)
                return@setOnTouchListener false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isPressedDown = true
                    animarEscalaTactil(v, scaleDown, 100L, decelerateInterpolator)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isPressedDown &&
                        (event.x < 0f || event.x > v.width || event.y < 0f || event.y > v.height)
                    ) {
                        isPressedDown = false
                        animarEscalaTactil(v, 1.0f, 160L, overshootTouchInterpolator)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isPressedDown || v.scaleX != 1f || v.scaleY != 1f) {
                        isPressedDown = false
                        animarEscalaTactil(v, 1.0f, 160L, overshootTouchInterpolator)
                    } else {
                        isPressedDown = false
                    }
                }
            }
            false
        }
    }

    fun cancelarShake(view: View) {
        val existing = view.getTag(R.id.tag_shake_animator) as? ObjectAnimator
        view.setTag(R.id.tag_shake_animator, null)
        existing?.cancel()
        view.translationX = 0f
    }

    fun animarShakeError(view: View, amplitudeDp: Float = 7f, durationMs: Long = 420L) {
        cancelarShake(view)
        if (!PrefsHelper.isEfectosActivos(view.context)) {
            return
        }

        val a = amplitudeDp * view.resources.displayMetrics.density
        view.translationX = 0f
        val animator = ObjectAnimator.ofFloat(
            view,
            View.TRANSLATION_X,
            0f,
            -a,
            a,
            -a * 0.7f,
            a * 0.7f,
            -a * 0.35f,
            0f
        ).apply {
            duration = durationMs
            interpolator = decelerateShakeInterpolator
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    view.translationX = 0f
                    if (view.getTag(R.id.tag_shake_animator) === animation) {
                        view.setTag(R.id.tag_shake_animator, null)
                    }
                }

                override fun onAnimationCancel(animation: Animator) {
                    view.translationX = 0f
                    if (view.getTag(R.id.tag_shake_animator) === animation) {
                        view.setTag(R.id.tag_shake_animator, null)
                    }
                }
            })
        }
        view.setTag(R.id.tag_shake_animator, animator)
        animator.start()
    }

    fun animarPulsoPop(view: View, peakScale: Float = 1.16f, durationMs: Long = 210L) {
        view.animate().setListener(null)
        view.animate().setStartDelay(0L)
        view.animate().cancel()
        if (!PrefsHelper.isEfectosActivos(view.context)) {
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        val upDuration = (durationMs * 0.45f).toLong().coerceAtLeast(50L)
        val downDuration = (durationMs - upDuration).coerceAtLeast(60L)
        view.animate()
            .scaleX(peakScale)
            .scaleY(peakScale)
            .setStartDelay(0L)
            .setDuration(upDuration)
            .setInterpolator(decelerateInterpolator)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(0L)
                    .setDuration(downDuration)
                    .setInterpolator(overshootTouchInterpolator)
                    .start()
            }
            .start()
    }

    fun animarEntradaDialogo(dialog: Dialog) {
        val decorView = dialog.window?.decorView ?: return
        decorView.alpha = 1f
        decorView.scaleX = 1f
        decorView.scaleY = 1f
    }

    @Suppress("DEPRECATION")
    fun aplicarTransicionPantalla(activity: Activity) {
        if (PrefsHelper.isEfectosActivos(activity)) {
            activity.overridePendingTransition(R.anim.screen_fade_in, R.anim.screen_fade_out)
        } else {
            activity.overridePendingTransition(0, 0)
        }
    }
}

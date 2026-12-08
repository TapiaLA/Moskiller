package com.niklan.moskiller

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    companion object {
        private const val DURACION_ANIMACION_CARGA_MS = 2600L
        private const val DURACION_SPLASH_MS = 3000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val entrarRunnable = Runnable { verificarSesionYEntrar() }
    private var ivFondoSplash: ImageView? = null
    private var pbCarga: MetalLoadingBarView? = null
    private var navegado = false
    private var tiempoRestanteMs = DURACION_SPLASH_MS
    private var ultimoReanudeMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContentView(R.layout.activity_splash)

        val fondo = findViewById<ImageView>(R.id.ivFondoSplash)
        val barra = findViewById<MetalLoadingBarView>(R.id.pbCarga)
        ivFondoSplash = fondo
        pbCarga = barra

        val baseBottomMargin = (barra.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(barra) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val params = view.layoutParams as ViewGroup.MarginLayoutParams
            params.bottomMargin = baseBottomMargin + sysBars.bottom
            view.layoutParams = params
            insets
        }

        if (PrefsHelper.isEfectosActivos(this)) {
            fondo.scaleX = 1.0f
            fondo.scaleY = 1.0f
            fondo.animate()
                .scaleX(1.07f)
                .scaleY(1.07f)
                .setDuration(DURACION_SPLASH_MS)
                .setInterpolator(DecelerateInterpolator(1.2f))
                .start()

            val offsetPx = 18f * resources.displayMetrics.density
            barra.alpha = 0f
            barra.translationY = offsetPx
            barra.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420L)
                .setInterpolator(DecelerateInterpolator(1.8f))
                .start()

            barra.progress = 0f
            barra.animateProgressTo(100f, DURACION_ANIMACION_CARGA_MS)
        } else {
            fondo.scaleX = 1.0f
            fondo.scaleY = 1.0f
            barra.alpha = 1.0f
            barra.translationY = 0f
            barra.progress = 100f
        }
    }

    override fun onStart() {
        super.onStart()
        if (!navegado && !isFinishing && !isDestroyed) {
            ultimoReanudeMs = SystemClock.elapsedRealtime()
            handler.removeCallbacks(entrarRunnable)
            handler.postDelayed(entrarRunnable, tiempoRestanteMs.coerceAtLeast(0L))
        }
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(entrarRunnable)
        if (!navegado && ultimoReanudeMs > 0L) {
            val transcurrido = (SystemClock.elapsedRealtime() - ultimoReanudeMs).coerceAtLeast(0L)
            tiempoRestanteMs = (tiempoRestanteMs - transcurrido).coerceAtLeast(0L)
            ultimoReanudeMs = 0L
        }
    }

    private fun verificarSesionYEntrar() {
        if (navegado || isFinishing || isDestroyed) return
        navegado = true
        handler.removeCallbacks(entrarRunnable)

        val usuarioActual = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        }

        if (usuarioActual != null || !PrefsHelper.hayConexionInternet(this)) {
            startActivity(Intent(this, HomeActivity::class.java))
        } else {
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
        AnimUtils.aplicarTransicionPantalla(this)
    }

    override fun onDestroy() {
        ivFondoSplash?.animate()?.cancel()
        pbCarga?.animate()?.cancel()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

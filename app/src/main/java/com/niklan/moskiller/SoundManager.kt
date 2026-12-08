package com.niklan.moskiller

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import java.util.concurrent.ThreadLocalRandom

class SoundManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var soundPool: SoundPool? = null
    private val loadedSounds = mutableSetOf<Int>()

    private var sfxSquish: Int = 0
    private var sfxHit: Int = 0
    private var sfxPoison: Int = 0
    private var sfxExplosion: Int = 0
    private var sfxDamage: Int = 0
    private var sfxCoin: Int = 0
    private var sfxVictory: Int = 0
    private var sfxDefeat: Int = 0

    init {
        inicializarSoundPool()
    }

    private fun inicializarSoundPool() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            soundPool = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build()

            soundPool?.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    loadedSounds.add(sampleId)
                }
            }

            sfxSquish = cargarSeguro(R.raw.sfx_squish)
            sfxHit = cargarSeguro(R.raw.sfx_hit)
            sfxPoison = cargarSeguro(R.raw.sfx_poison)
            sfxExplosion = cargarSeguro(R.raw.sfx_explosion)
            sfxDamage = cargarSeguro(R.raw.sfx_damage)
            sfxCoin = cargarSeguro(R.raw.sfx_coin)
            sfxVictory = cargarSeguro(R.raw.sfx_victory)
            sfxDefeat = cargarSeguro(R.raw.sfx_defeat)
        } catch (_: Throwable) {
            soundPool = null
        }
    }

    private fun cargarSeguro(resId: Int): Int {
        return try {
            soundPool?.load(appContext, resId, 1) ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    private fun puedeReproducirAudio(): Boolean {
        if (!PrefsHelper.isSonidoActivo(appContext)) return false
        return try {
            val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            ringerMode == AudioManager.RINGER_MODE_NORMAL
        } catch (_: Throwable) {
            true
        }
    }

    private fun reproducir(soundId: Int, volumen: Float = 0.85f, rate: Float = 1.0f) {
        if (soundId == 0 || !puedeReproducirAudio()) return
        try {
            if (loadedSounds.contains(soundId)) {
                soundPool?.play(soundId, volumen, volumen, 1, 0, rate)
            }
        } catch (_: Throwable) {
            // Silenciosamente ignorado para evitar cualquier crash de audio
        }
    }

    private fun randomPitch(min: Float, max: Float): Float {
        return ThreadLocalRandom.current().nextDouble(min.toDouble(), max.toDouble()).toFloat()
    }

    fun playSquish() = reproducir(sfxSquish, volumen = 0.8f, rate = randomPitch(0.90f, 1.12f))
    fun playArmorHit() = reproducir(sfxHit, volumen = 0.85f, rate = randomPitch(0.92f, 1.08f))
    fun playPoison() = reproducir(sfxPoison, volumen = 0.75f)
    fun playExplosion() = reproducir(sfxExplosion, volumen = 0.95f, rate = randomPitch(0.94f, 1.04f))
    fun playDamage() = reproducir(sfxDamage, volumen = 0.85f)
    fun playCoin() = reproducir(sfxCoin, volumen = 0.8f, rate = randomPitch(0.95f, 1.07f))
    fun playVictory() = reproducir(sfxVictory, volumen = 0.85f)
    fun playDefeat() = reproducir(sfxDefeat, volumen = 0.8f)

    fun release() {
        // Singleton de proceso: no se libera SoundPool entre pantallas
    }

    companion object {
        @Volatile
        private var instance: SoundManager? = null

        fun getInstance(context: Context): SoundManager {
            return instance ?: synchronized(this) {
                instance ?: SoundManager(context).also { instance = it }
            }
        }
    }
}

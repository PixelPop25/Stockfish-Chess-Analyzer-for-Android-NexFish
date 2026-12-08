package com.pixelpop25.n64speedchess.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Tiny synthesiser: every game sound is generated in code, so the APK carries no audio files. */
object Synth {
    const val RATE = 22050

    private fun buffer(ms: Int) = ShortArray(RATE * ms / 1000)

    private fun put(buf: ShortArray, i: Int, v: Double) {
        buf[i] = (v.coerceIn(-1.0, 1.0) * 30000).toInt().toShort()
    }

    /** Soft wooden "tick" for an ordinary move. */
    fun move(): ShortArray {
        val b = buffer(70)
        val rnd = Random(1)
        var lp = 0.0
        for (i in b.indices) {
            val t = i.toDouble() / RATE
            lp += 0.35 * ((rnd.nextDouble() * 2 - 1) - lp)
            val env = exp(-t * 70)
            put(b, i, (0.55 * lp + 0.5 * sin(2 * PI * 190 * t)) * env)
        }
        return b
    }

    /** Heavier thud with a click for a capture. */
    fun capture(): ShortArray {
        val b = buffer(130)
        val rnd = Random(2)
        var lp = 0.0
        for (i in b.indices) {
            val t = i.toDouble() / RATE
            lp += 0.5 * ((rnd.nextDouble() * 2 - 1) - lp)
            val env = exp(-t * 38)
            put(b, i, 0.7 * (0.8 * lp * exp(-t * 90) + 0.75 * sin(2 * PI * 120 * t) + 0.25 * sin(2 * PI * 240 * t)) * env)
        }
        return b
    }

    private fun beep(freq: Double, ms: Int): ShortArray {
        val b = buffer(ms)
        for (i in b.indices) {
            val t = i.toDouble() / RATE
            val attack = (t / 0.004).coerceAtMost(1.0)
            val release = ((ms / 1000.0 - t) / 0.03).coerceIn(0.0, 1.0)
            put(b, i, 0.6 * sin(2 * PI * freq * t) * attack * release)
        }
        return b
    }

    /** Two bright rising pings: "check". */
    fun check(): ShortArray = beep(880.0, 80) + ShortArray(RATE * 15 / 1000) + beep(1318.5, 110)

    /** Three falling notes: game over. */
    fun gameOver(): ShortArray = beep(660.0, 140) + beep(523.3, 140) + beep(392.0, 260)

    /** Short low buzz for an illegal action. */
    fun illegal(): ShortArray = beep(160.0, 90)
}

/** Plays the synthesised sounds and drives the vibration motor. */
class Feedback(context: Context) {
    /** Master switch — Settings can silence every synthesised sound + haptic. */
    @Volatile var enabled: Boolean = true

    var soundOn: Boolean = true
    var hapticsOn: Boolean = true

    private val main = Handler(Looper.getMainLooper())
    private val vibrator: Vibrator? = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    private val sMove by lazy { Synth.move() }
    private val sCapture by lazy { Synth.capture() }
    private val sCheck by lazy { Synth.check() }
    private val sOver by lazy { Synth.gameOver() }
    private val sIllegal by lazy { Synth.illegal() }

    private fun play(samples: ShortArray) {
        if (!enabled || !soundOn) return
        try {
            val bytes = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(Synth.RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            val ms = samples.size * 1000L / Synth.RATE
            main.postDelayed({ try { track.release() } catch (_: Exception) { } }, ms + 150)
        } catch (_: Exception) {
            // audio is a nicety; never let it break a move
        }
    }

    private fun buzz(ms: Long, amplitude: Int) {
        if (!enabled || !hapticsOn) return
        try {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, amplitude))
        } catch (_: Exception) { }
    }

    fun onMove() { play(sMove); buzz(12, 80) }
    fun onCapture() { play(sCapture); buzz(18, 120) }
    fun onCheck() { play(sCheck); buzz(55, 255) }
    fun onGameOver() { play(sOver); buzz(120, 200) }
    fun onIllegal() { play(sIllegal); buzz(30, 150) }
}

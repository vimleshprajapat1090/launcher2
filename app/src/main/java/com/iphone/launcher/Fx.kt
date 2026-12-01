package com.iphone.launcher

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

// ---------------------------------------------------------------
// FEATURE ON/OFF (menu se badalte hain, prefs me save hote hain)
// ---------------------------------------------------------------
object FxPrefs {
    var sounds by mutableStateOf(true)
    var lockScreen by mutableStateOf(true)
    var standBy by mutableStateOf(true)
    var animations by mutableStateOf(true)

    fun load(p: SharedPreferences) {
        sounds = p.getBoolean("fx_sounds", true)
        lockScreen = p.getBoolean("fx_lockscreen", true)
        standBy = p.getBoolean("fx_standby", true)
        animations = p.getBoolean("fx_anim", true)
    }
}

// Kab aakhri baar screen ko chhua gaya (StandBy idle ke liye)
object Idle {
    var last = System.currentTimeMillis()
}

// ---------------------------------------------------------------
// SOUND + HAPTIC
// Koi audio file nahi chahiye: chhoti awaazein code se hi ban jaati hain.
// Silent / vibrate mode me awaaz nahi aati, sirf haptic.
// ---------------------------------------------------------------
object Fx {
    const val TICK = 0
    const val POP = 1
    const val UNLOCK = 2
    const val LOCK = 3
    const val CLOSE = 4

    private const val RATE = 22050
    private var pool: SoundPool? = null
    private val sound = IntArray(5)
    private val ready = BooleanArray(5)
    private var initDone = false

    private fun segment(f0: Double, f1: Double, ms: Int, vol: Double, decay: Double): DoubleArray {
        val n = RATE * ms / 1000
        val out = DoubleArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / n
            val f = f0 + (f1 - f0) * t
            phase += 2.0 * PI * f / RATE
            val attack = if (i < 40) i / 40.0 else 1.0
            out[i] = sin(phase) * exp(-decay * t) * attack * vol
        }
        return out
    }

    private fun samples(kind: Int): DoubleArray {
        return when (kind) {
            TICK -> segment(2200.0, 1600.0, 14, 0.6, 5.0)
            POP -> segment(500.0, 900.0, 40, 0.7, 4.0)
            UNLOCK -> segment(880.0, 880.0, 60, 0.6, 3.0) + segment(1320.0, 1320.0, 90, 0.6, 4.0)
            LOCK -> segment(1320.0, 1320.0, 60, 0.6, 3.0) + segment(660.0, 660.0, 90, 0.6, 4.0)
            else -> segment(600.0, 350.0, 45, 0.6, 4.0)
        }
    }

    private fun writeWav(f: File, d: DoubleArray) {
        val n = d.size
        val b = ByteArray(44 + n * 2)
        fun put32(o: Int, v: Int) {
            b[o] = (v and 255).toByte()
            b[o + 1] = ((v shr 8) and 255).toByte()
            b[o + 2] = ((v shr 16) and 255).toByte()
            b[o + 3] = ((v shr 24) and 255).toByte()
        }

        fun put16(o: Int, v: Int) {
            b[o] = (v and 255).toByte()
            b[o + 1] = ((v shr 8) and 255).toByte()
        }
        "RIFF".forEachIndexed { i, c -> b[i] = c.code.toByte() }
        put32(4, 36 + n * 2)
        "WAVEfmt ".forEachIndexed { i, c -> b[8 + i] = c.code.toByte() }
        put32(16, 16)
        put16(20, 1)
        put16(22, 1)
        put32(24, RATE)
        put32(28, RATE * 2)
        put16(32, 2)
        put16(34, 16)
        "data".forEachIndexed { i, c -> b[36 + i] = c.code.toByte() }
        put32(40, n * 2)
        for (i in 0 until n) {
            val s = (d[i].coerceIn(-1.0, 1.0) * 30000.0).toInt()
            put16(44 + i * 2, s)
        }
        f.writeBytes(b)
    }

    // Background thread se bulao (LauncherScreen me LaunchedEffect me hota hai)
    fun init(context: Context) {
        if (initDone) return
        initDone = true
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            sp.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    for (i in sound.indices) {
                        if (sound[i] == sampleId) ready[i] = true
                    }
                }
            }
            val dir = context.applicationContext.cacheDir
            for (i in 0 until 5) {
                val f = File(dir, "fx_v1_" + i + ".wav")
                if (!f.exists() || f.length() < 100L) writeWav(f, samples(i))
                sound[i] = sp.load(f.absolutePath, 1)
            }
            pool = sp
        } catch (e: Exception) {
        }
    }

    fun play(context: Context, kind: Int, volume: Float = 0.45f) {
        if (!FxPrefs.sounds) return
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
            if (kind < 0 || kind >= ready.size || !ready[kind]) return
            pool?.play(sound[kind], volume, volume, 1, 0, 1f)
        } catch (e: Exception) {
        }
    }

    private fun hap(v: View, c: Int) {
        try {
            v.performHapticFeedback(c)
        } catch (e: Exception) {
        }
    }

    fun light(v: View) = hap(v, HapticFeedbackConstants.KEYBOARD_TAP)

    fun medium(v: View) = hap(v, HapticFeedbackConstants.CONTEXT_CLICK)

    fun heavy(v: View) = hap(v, HapticFeedbackConstants.LONG_PRESS)

    fun confirm(v: View) {
        hap(v, if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK)
    }

    // Combined: haptic + awaaz
    fun tap(v: View) {
        light(v)
        play(v.context, TICK, 0.25f)
    }

    fun pop(v: View) {
        medium(v)
        play(v.context, POP)
    }

    fun unlock(v: View) {
        confirm(v)
        play(v.context, UNLOCK)
    }

    fun lock(v: View) {
        medium(v)
        play(v.context, LOCK)
    }

    fun close(v: View) {
        light(v)
        play(v.context, CLOSE, 0.35f)
    }
}

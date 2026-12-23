package com.justaskaspire.bandwatch

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/**
 * Short synthesized alert signatures. No bundled audio files, permissions, or network access.
 * Band signatures are derived from the radio label; speed thresholds use a separate sound family.
 */
object SoundEffects {
    enum class Event { BAND7, BAND3, BAND_CHANGE, SPEED, START, STOP }

    private val bandToneTypes = intArrayOf(
        ToneGenerator.TONE_PROP_BEEP,
        ToneGenerator.TONE_PROP_ACK,
        ToneGenerator.TONE_PROP_PROMPT,
        ToneGenerator.TONE_PROP_NACK,
        ToneGenerator.TONE_DTMF_5
    )

    fun play(context: Context, event: Event, preview: Boolean = false) {
        val pattern = when (event) {
            Event.BAND7 -> listOf(ToneGenerator.TONE_PROP_PROMPT to 110, ToneGenerator.TONE_PROP_BEEP to 100, ToneGenerator.TONE_PROP_PROMPT to 170)
            Event.BAND3 -> listOf(ToneGenerator.TONE_PROP_BEEP to 180)
            Event.BAND_CHANGE -> listOf(ToneGenerator.TONE_PROP_BEEP to 100, ToneGenerator.TONE_PROP_PROMPT to 140)
            Event.SPEED -> speedPattern(100)
            Event.START -> listOf(ToneGenerator.TONE_PROP_PROMPT to 100, ToneGenerator.TONE_PROP_PROMPT to 100, ToneGenerator.TONE_PROP_ACK to 140)
            Event.STOP -> listOf(ToneGenerator.TONE_PROP_ACK to 100, ToneGenerator.TONE_PROP_NACK to 180)
        }
        playPattern(context, pattern, if (preview) null else keyFor(event), preview)
    }

    /** Plays a band-specific signature. Band 7 always has its own unmistakable priority sound. */
    fun playBand(context: Context, band: String, preview: Boolean = false) {
        val normalized = band.trim().uppercase()
        val pattern = when {
            normalized.matches(Regex(".*\\bBAND 7\\b.*")) ->
                listOf(ToneGenerator.TONE_PROP_PROMPT to 100, ToneGenerator.TONE_PROP_BEEP to 100,
                    ToneGenerator.TONE_PROP_PROMPT to 100, ToneGenerator.TONE_PROP_BEEP to 100,
                    ToneGenerator.TONE_PROP_PROMPT to 180)
            normalized.matches(Regex(".*\\bBAND 3\\b.*")) ->
                listOf(ToneGenerator.TONE_PROP_BEEP to 120, ToneGenerator.TONE_PROP_ACK to 100,
                    ToneGenerator.TONE_PROP_BEEP to 180)
            else -> bandPattern(normalized)
        }
        playPattern(context, pattern, if (preview) null else "sound_band_change", preview)
    }

    /** Each configured speed threshold has a separate rhythm and pitch signature. */
    fun playSpeed(context: Context, thresholdKib: Int, preview: Boolean = false) {
        playPattern(context, speedPattern(thresholdKib), if (preview) null else "sound_speed", preview)
    }

    private fun bandPattern(label: String): List<Pair<Int, Int>> {
        // Reserve non-overlapping codes for single LTE, WCDMA, and GSM bands.
        // The resulting four base-five symbols are unique for every supported single-band label.
        val lte = Regex("LTE BAND (\\d+)").find(label)?.groupValues?.get(1)?.toIntOrNull()
        val wcdma = Regex("3G WCDMA BAND (\\d+)").find(label)?.groupValues?.get(1)?.toIntOrNull()
        val valueForBand = when {
            lte != null -> (lte - 1).coerceIn(0, 112)
            wcdma != null -> 120 + wcdma.coerceIn(1, 32)
            label == "2G GSM 900" -> 170
            label == "2G GSM 850" -> 171
            label == "2G GSM 450" -> 172
            label == "2G GSM 480" -> 173
            label == "2G GSM 1800/1900" -> 176
            label.contains("GSM 1800") -> 174
            label.contains("GSM 1900") -> 175
            else -> 200 + ((label.hashCode().toLong() and 0x7fffffffL) % 425L).toInt()
        }
        var value = valueForBand.toLong()
        val digits = IntArray(4)
        for (index in digits.indices.reversed()) {
            digits[index] = (value % 5L).toInt()
            value /= 5L
        }
        return digits.map { bandToneTypes[it] to 85 }
    }

    private fun speedPattern(threshold: Int): List<Pair<Int, Int>> = when (threshold) {
        100 -> listOf(ToneGenerator.TONE_PROP_ACK to 100, ToneGenerator.TONE_PROP_ACK to 100)
        200 -> listOf(ToneGenerator.TONE_PROP_BEEP to 170, ToneGenerator.TONE_PROP_ACK to 100)
        300 -> listOf(ToneGenerator.TONE_PROP_PROMPT to 100, ToneGenerator.TONE_PROP_PROMPT to 100, ToneGenerator.TONE_PROP_ACK to 140)
        500 -> listOf(ToneGenerator.TONE_PROP_NACK to 100, ToneGenerator.TONE_PROP_BEEP to 100, ToneGenerator.TONE_PROP_NACK to 180)
        else -> listOf(ToneGenerator.TONE_PROP_ACK to 120)
    }

    private fun playPattern(context: Context, pattern: List<Pair<Int, Int>>, preferenceKey: String?, preview: Boolean) {
        val prefs = context.getSharedPreferences("bandwatch", Context.MODE_PRIVATE)
        if (!preview && (!prefs.getBoolean("sound_master", true) ||
                (preferenceKey != null && !prefs.getBoolean(preferenceKey, true)))) return
        val volume = prefs.getInt("sound_volume", 70).coerceIn(0, 100)
        if (volume <= 0) return

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) <= 0) return

        val generator = try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume) }
            catch (_: Exception) { return }
        val handler = Handler(Looper.getMainLooper())
        var delay = 0L
        pattern.forEach { (tone, duration) ->
            handler.postDelayed({ generator.startTone(tone, duration) }, delay)
            delay += duration.toLong() + 65L
        }
        handler.postDelayed({ generator.release() }, delay + 100L)
    }

    private fun keyFor(event: Event): String = when (event) {
        Event.BAND7, Event.BAND3, Event.BAND_CHANGE -> "sound_band_change"
        Event.SPEED -> "sound_speed"
        Event.START -> "sound_start"
        Event.STOP -> "sound_stop"
    }
}

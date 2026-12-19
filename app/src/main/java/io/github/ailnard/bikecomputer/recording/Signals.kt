package io.github.ailnard.bikecomputer.recording

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import io.github.ailnard.bikecomputer.pages.ScreenWake

/**
 * Ton, Vibration und helles Display für Hinweise während der Fahrt
 * (Routenabweichung KAR-4, Intervallwechsel TRN-4, Abbiegehinweise NAV-1). Läuft im Aufzeichnungsdienst.
 */
class Signals(private val context: Context) {
    private var tone: ToneGenerator? = null

    enum class Kind(val vibration: LongArray, val tone: Int, val toneMs: Int) {
        /** Route verlassen: lang und dreimal. */
        OFF_ROUTE(longArrayOf(0, 500, 200, 500, 200, 500), ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1_000),
        /** Zurück auf der Route: kurz. */
        BACK_ON_ROUTE(longArrayOf(0, 150), ToneGenerator.TONE_PROP_ACK, 200),
        /** 5 s vor dem Intervallwechsel: drei kurze Pieptöne. */
        PRE_CHANGE(longArrayOf(0, 120, 180, 120, 180, 120), ToneGenerator.TONE_PROP_BEEP2, 900),
        /** Neues Intervall beginnt: ein langer Ton. */
        STEP_STARTED(longArrayOf(0, 600), ToneGenerator.TONE_PROP_BEEP, 600),
        /** Abbiegung voraus (etwa 200 m): zwei kurze Töne. */
        TURN_PREPARE(longArrayOf(0, 150, 150, 150), ToneGenerator.TONE_PROP_BEEP2, 500),
        /** Jetzt abbiegen (etwa 50 m): ein langer Ton. */
        TURN_NOW(longArrayOf(0, 700), ToneGenerator.TONE_CDMA_ALERT_NETWORK_LITE, 700),
        /** AXS-Akku niedrig (SEN-7): zwei lange Töne. */
        LOW_BATTERY(longArrayOf(0, 400, 300, 400), ToneGenerator.TONE_CDMA_ALERT_NETWORK_LITE, 900),
        /** Einheit beendet. */
        FINISHED(longArrayOf(0, 300, 150, 300, 150, 800), ToneGenerator.TONE_CDMA_CONFIRM, 1_200),
    }

    fun play(kind: Kind) {
        ScreenWake.wake()
        runCatching {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
                .vibrate(VibrationEffect.createWaveform(kind.vibration, -1))
        }.onFailure { Log.w(TAG, "Vibration nicht möglich", it) }
        runCatching {
            val t = tone ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, ToneGenerator.MAX_VOLUME).also { tone = it }
            t.startTone(kind.tone, kind.toneMs)
        }.onFailure { Log.w(TAG, "Ton nicht möglich", it) }
    }

    fun release() {
        tone?.release()
        tone = null
    }

    private companion object {
        const val TAG = "Signals"
    }
}

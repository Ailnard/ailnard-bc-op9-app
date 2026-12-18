package io.github.ailnard.bikecomputer.recording

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import io.github.ailnard.bikecomputer.core.GpxRoute
import io.github.ailnard.bikecomputer.core.OffRouteMonitor
import io.github.ailnard.bikecomputer.core.RouteMatch
import io.github.ailnard.bikecomputer.core.RouteMatcher
import io.github.ailnard.bikecomputer.core.Sample
import io.github.ailnard.bikecomputer.pages.ScreenWake

/**
 * Routenabgleich im Aufzeichnungsdienst (KAR-3, KAR-4): läuft mit jedem GPS-Punkt, also auch
 * bei dunklem Display oder auf einer anderen Seite. Bei Abweichung vibriert das Handy, piept
 * und das Display wird hell; bei Rückkehr kurz zur Entwarnung.
 */
class RouteGuide(private val context: Context) {
    private var route: GpxRoute? = null
    private var matcher: RouteMatcher? = null
    private val monitor = OffRouteMonitor()
    private var tone: ToneGenerator? = null

    /** Neue oder gelöschte Route: Abgleich beginnt von vorn. */
    fun setRoute(r: GpxRoute?) {
        if (r === route) return
        route = r
        matcher = r?.let { RouteMatcher(it) }
        monitor.reset()
    }

    /** Gibt die Position auf der Route zurück, `null` ohne Route oder ohne GPS-Position. */
    fun onSample(sample: Sample): RouteMatch? {
        val m = matcher
        val lat = sample.lat
        val lon = sample.lon
        val match = if (m != null && lat != null && lon != null) m.update(lat, lon) else null
        when (monitor.update(match?.offRouteM, sample.timeMs)) {
            OffRouteMonitor.Event.WARN -> alert(warn = true)
            OffRouteMonitor.Event.CLEAR -> alert(warn = false)
            null -> Unit
        }
        return match
    }

    val offRoute: Boolean get() = monitor.warning

    fun release() {
        tone?.release()
        tone = null
    }

    private fun alert(warn: Boolean) {
        ScreenWake.wake()
        runCatching {
            val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
            val pattern = if (warn) longArrayOf(0, 500, 200, 500, 200, 500) else longArrayOf(0, 150)
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }.onFailure { Log.w(TAG, "Vibration nicht möglich", it) }
        runCatching {
            val t = tone ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, ToneGenerator.MAX_VOLUME).also { tone = it }
            t.startTone(if (warn) ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD else ToneGenerator.TONE_PROP_ACK, if (warn) 1_000 else 200)
        }.onFailure { Log.w(TAG, "Ton nicht möglich", it) }
    }

    private companion object {
        const val TAG = "RouteGuide"
    }
}

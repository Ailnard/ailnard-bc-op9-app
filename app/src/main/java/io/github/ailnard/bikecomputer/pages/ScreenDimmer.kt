package io.github.ailnard.bikecomputer.pages

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.ailnard.bikecomputer.core.BrightnessTimer
import io.github.ailnard.bikecomputer.core.RideStats
import io.github.ailnard.bikecomputer.recording.RecordingService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Ereignisse, die das Display aufhellen (AKK-3). Berührungen meldet `MainActivity.dispatchTouchEvent`. */
object ScreenWake {
    val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    fun wake() { events.tryEmit(Unit) }
}

/** Helligkeit im abgedunkelten Zustand (0 = dunkelste Stufe, 1 = voll). Wert auf dem Handy prüfen. */
const val DIM_BRIGHTNESS = 0.01f

/**
 * Während einer Fahrt auf den Datenseiten: Display bleibt an, ist aber dunkel und wird nur bei
 * Ereignissen hell (Berührung, Runde, Pause, Start/Stop). Nach [dimAfterS] s wird es wieder dunkel,
 * 0 = nie (AKK-2, AKK-3). Hell heißt: Helligkeit wie im System eingestellt (auch automatisch).
 * Außerhalb ([active] = false) greift die App nicht in Helligkeit und Bildschirmzeit ein.
 */
@Composable
fun ScreenDimmer(active: Boolean, dimAfterS: Int) {
    val activity = LocalContext.current.findActivity() ?: return
    val timer = remember { BrightnessTimer(dimAfterS * 1000L) }

    DisposableEffect(active) {
        val window = activity.window
        if (active) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setBrightness(activity, null)
        }
    }

    LaunchedEffect(active, dimAfterS) {
        if (!active) return@LaunchedEffect
        timer.dimAfterMs = dimAfterS * 1000L
        timer.wake(System.currentTimeMillis())
        while (true) {
            setBrightness(activity, if (timer.isBright(System.currentTimeMillis())) null else DIM_BRIGHTNESS)
            val wait = timer.msUntilDim(System.currentTimeMillis()) ?: Long.MAX_VALUE
            if (withTimeoutOrNull(wait) { ScreenWake.events.first() } != null) timer.wake(System.currentTimeMillis())
        }
    }

    // Fahrtereignisse aus dem Dienst: neue Runde, Pause beginnt oder endet.
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var before: RideStats? = RecordingService.status.value.stats
        RecordingService.status.collect { s ->
            if (BrightnessTimer.isRideEvent(before, s.stats)) ScreenWake.wake()
            before = s.stats
        }
    }
}

/** `null` = Helligkeit des Systems. */
private fun setBrightness(activity: Activity, level: Float?) {
    val lp = activity.window.attributes
    val value = level ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    if (lp.screenBrightness != value) {
        lp.screenBrightness = value
        activity.window.attributes = lp
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

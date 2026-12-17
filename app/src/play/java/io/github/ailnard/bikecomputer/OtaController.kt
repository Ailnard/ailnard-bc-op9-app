package io.github.ailnard.bikecomputer

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable

/**
 * Play flavor: Google Play delivers updates, so the app does not update
 * itself (Play policy forbids that). Same API as the GitHub flavor.
 */
@Suppress("UNUSED_PARAMETER")
class OtaController(activity: ComponentActivity) {
    fun onCreate(intent: Intent?) = Unit
    fun onNewIntent(intent: Intent) = Unit
    fun onResume() = Unit

    @Composable
    fun Content() = Unit
}

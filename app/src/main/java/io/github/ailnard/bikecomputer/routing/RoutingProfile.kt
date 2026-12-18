package io.github.ailnard.bikecomputer.routing

import android.content.Context
import io.github.ailnard.bikecomputer.core.BRouterRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Gewähltes BRouter-Profil, Rennrad oder Gravel (NAV-4). Gilt für alle Anfragen und bleibt gespeichert. */
object RoutingProfile {
    enum class Kind(val brouter: String, val label: String) {
        ROAD(BRouterRequest.PROFILE_ROAD, "Rennrad"),
        GRAVEL(BRouterRequest.PROFILE_GRAVEL, "Gravel"),
    }

    private const val PREFS = "routing"
    private const val KEY = "profile"

    private val _kind = MutableStateFlow<Kind?>(null)
    val kind: StateFlow<Kind?> = _kind

    fun get(context: Context): Kind {
        _kind.value?.let { return it }
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return (Kind.entries.firstOrNull { it.name == name } ?: Kind.ROAD).also { _kind.value = it }
    }

    fun set(context: Context, k: Kind) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, k.name).apply()
        _kind.value = k
    }
}

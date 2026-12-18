package io.github.ailnard.bikecomputer.routing

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import btools.routingapp.IBRouterService
import io.github.ailnard.bikecomputer.core.BRouterException
import io.github.ailnard.bikecomputer.core.BRouterRequest
import io.github.ailnard.bikecomputer.core.BRouterResponse
import io.github.ailnard.bikecomputer.core.BRouterResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/**
 * Berechnet Routen mit der installierten BRouter-App über ihre Dienst-Schnittstelle (AP13, Lastenheft Kapitel 5).
 * BRouter rechnet offline mit den Kacheln, die in der BRouter-App geladen sind.
 * Fehler kommen als [BRouterException] mit deutscher Meldung.
 */
object BRouterClient {
    private const val PACKAGE = "btools.routingapp"
    private const val SERVICE = "btools.routingapp.BRouterService"

    /** Zeit für das Binden des Dienstes; BRouter startet dafür einen eigenen Prozess. */
    private const val BIND_TIMEOUT_MS = 10_000L

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    suspend fun route(context: Context, request: BRouterRequest): BRouterResult {
        if (!isInstalled(context)) throw BRouterException("BRouter ist nicht installiert (Play Store oder F-Droid)")
        val app = context.applicationContext
        var connection: ServiceConnection? = null
        try {
            val service = try {
                withTimeout(BIND_TIMEOUT_MS) {
                    suspendCancellableCoroutine<IBRouterService> { cont ->
                        val c = object : ServiceConnection {
                            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                                if (cont.isActive) cont.resume(IBRouterService.Stub.asInterface(binder))
                            }

                            override fun onServiceDisconnected(name: ComponentName?) {}
                        }
                        connection = c
                        val intent = Intent().setClassName(PACKAGE, SERVICE)
                        if (!app.bindService(intent, c, Context.BIND_AUTO_CREATE)) {
                            throw BRouterException("BRouter-Dienst lässt sich nicht starten")
                        }
                    }
                }
            } catch (_: TimeoutCancellationException) {
                throw BRouterException("BRouter antwortet nicht")
            }
            val params = Bundle().apply { request.toParams().forEach { (k, v) -> putString(k, v) } }
            // Der Aufruf blockiert; BRouter bricht selbst nach maxRunningTime mit einer Meldung ab.
            val text = try {
                withContext(Dispatchers.IO) { service.getTrackFromParams(params) }
            } catch (e: android.os.RemoteException) {
                throw BRouterException("BRouter ist abgestürzt: ${e.message ?: e}")
            }
            return withContext(Dispatchers.Default) { BRouterResponse.parse(text) }
        } finally {
            connection?.let { runCatching { app.unbindService(it) } }
        }
    }
}

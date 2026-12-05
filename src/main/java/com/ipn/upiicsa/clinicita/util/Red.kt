package com.ipn.upiicsa.clinicita.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Estado de la conexión que ve la interfaz (banner de Modo Avión / sin conexión). */
data class EstadoRed(val enLinea: Boolean, val modoAvion: Boolean)

/**
 * Vigila la conectividad con ConnectivityManager.NetworkCallback.
 * Al activar el Modo Avión se pierde la red y la app cambia a modo sin conexión;
 * al desactivarlo, WorkManager despacha la cola de sincronización.
 */
object Red {

    private val _estado = MutableStateFlow(EstadoRed(enLinea = true, modoAvion = false))
    val estado: StateFlow<EstadoRed> = _estado.asStateFlow()

    @Volatile
    private var iniciado = false

    fun iniciar(context: Context) {
        if (iniciado) return
        iniciado = true
        val app = context.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)
        actualizar(app, cm)
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = actualizar(app, cm)
            override fun onLost(network: Network) {
                val activa = cm.activeNetwork
                actualizar(app, cm, forzarSinRed = activa == null || activa == network)
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = actualizar(app, cm)
        })
    }

    private fun actualizar(ctx: Context, cm: ConnectivityManager, forzarSinRed: Boolean = false) {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val enLinea = !forzarSinRed && caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        _estado.value = EstadoRed(enLinea = enLinea, modoAvion = modoAvionActivo(ctx))
    }

    fun modoAvionActivo(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
}

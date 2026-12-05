package com.ipn.upiicsa.clinicita.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * GPS: check-in del paciente el día de su cita.
 * Funciona aun en Modo Avión, porque el receptor GPS no necesita internet.
 */
object Ubicacion {

    /** Coordenadas de la clínica (UPIICSA, Av. Té 950, Iztacalco). Ajústalas con Google Maps si hace falta. */
    const val CLINICA_LAT = 19.3958
    const val CLINICA_LNG = -99.0911

    /** Distancia máxima (metros) para aceptar el registro de llegada. */
    const val RADIO_LLEGADA_M = 500.0

    private const val RADIO_TIERRA_M = 6_371_000.0

    /** Fórmula de Haversine: distancia en metros entre dos coordenadas (sin depender de Android, se prueba con JUnit). */
    fun distanciaMetros(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return RADIO_TIERRA_M * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    fun distanciaAClinica(lat: Double, lng: Double): Double =
        distanciaMetros(lat, lng, CLINICA_LAT, CLINICA_LNG)

    fun texto(metros: Double): String =
        if (metros < 1000) "${metros.roundToInt()} m" else "%.1f km".format(metros / 1000)

    fun coordenadas(lat: Double, lng: Double): String = "%.5f, %.5f".format(lat, lng)

    fun tienePermiso(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun ubicacionActivada(ctx: Context): Boolean =
        LocationManagerCompat.isLocationEnabled(ctx.getSystemService(LocationManager::class.java))

    /**
     * Pide una lectura nueva de ubicación. Prueba el proveedor combinado (Android 12+), luego GPS y luego red.
     * Si nada responde a tiempo usa la última ubicación conocida si tiene menos de 10 minutos. Devuelve null si no hay lectura.
     */
    @SuppressLint("MissingPermission") // se verifica con tienePermiso() antes de llamar
    suspend fun obtener(ctx: Context): Location? {
        if (!tienePermiso(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java)
        val proveedores = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

        for (p in proveedores) {
            val lectura = withTimeoutOrNull(15_000L) { lecturaActual(ctx, lm, p) }
            if (lectura != null) return lectura
        }
        val limite = System.currentTimeMillis() - 10 * 60_000L
        return proveedores
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { it.time >= limite }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun lecturaActual(ctx: Context, lm: LocationManager, proveedor: String): Location? =
        suspendCancellableCoroutine { cont ->
            val senal = CancellationSignal()
            cont.invokeOnCancellation { senal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    lm, proveedor, senal, ContextCompat.getMainExecutor(ctx)
                ) { loc -> if (cont.isActive) cont.resume(loc) }
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
}

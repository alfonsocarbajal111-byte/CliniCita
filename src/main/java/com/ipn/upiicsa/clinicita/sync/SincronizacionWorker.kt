package com.ipn.upiicsa.clinicita.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ipn.upiicsa.clinicita.data.ClinicaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Queue & Sync (Offline-First): Room es la fuente única de verdad (SSOT).
 * Todo cambio se guarda primero en el teléfono con sincronizado = 0; este Worker sube la cola
 * cuando hay internet. WorkManager espera solo a que vuelva la red (p. ej. al quitar el Modo Avión)
 * y reintenta con espera exponencial si falla.
 */
class SincronizacionWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!Nube.inicializar(applicationContext)) {
            return@withContext Result.success() // sin Firebase configurado: los datos se quedan locales
        }
        val repo = ClinicaRepository.obtener(applicationContext)
        try {
            Nube.autenticar()
            var subidos = 0
            repo.pacientesPendientes().forEach { p ->
                Nube.subirPaciente(p)
                repo.marcarPacienteSincronizado(p)
                subidos++
            }
            repo.citasPendientes().forEach { c ->
                Nube.subirCita(c)
                repo.marcarCitaSincronizada(c)
                subidos++
            }
            Log.d(TAG, "Sincronización terminada: $subidos registro(s)")
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Fallo al sincronizar, se reintentará: ${e.message}")
            if (runAttemptCount < 10) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "CliniCitaSync"
        private const val NOMBRE_UNICO = "sincronizacion_clinicita"

        /** Encola la sincronización; solo corre cuando hay conexión a internet. */
        fun programar(ctx: Context) {
            val solicitud = OneTimeWorkRequestBuilder<SincronizacionWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(NOMBRE_UNICO, ExistingWorkPolicy.APPEND_OR_REPLACE, solicitud)
        }
    }
}

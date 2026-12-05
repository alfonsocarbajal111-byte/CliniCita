package com.ipn.upiicsa.clinicita

import android.app.Application
import com.ipn.upiicsa.clinicita.data.ClinicaRepository
import com.ipn.upiicsa.clinicita.sync.Nube
import com.ipn.upiicsa.clinicita.sync.SincronizacionWorker
import com.ipn.upiicsa.clinicita.util.Notificaciones
import com.ipn.upiicsa.clinicita.util.Red
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Punto de arranque de la app: canal de notificaciones, monitor de red, Firebase y cola de sincronización. */
class CliniCitaApp : Application() {

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Notificaciones.crearCanal(this)
        Red.iniciar(this)
        Nube.inicializar(this)

        val repo = ClinicaRepository.obtener(this)
        alcance.launch {
            repo.sembrarDemo()
            // Cada vez que aparece un cambio pendiente se encola la sincronización (espera a tener red)
            repo.pendientesDeSincronizar().distinctUntilChanged().collect { pendientes ->
                if (pendientes > 0) SincronizacionWorker.programar(this@CliniCitaApp)
            }
        }
    }
}

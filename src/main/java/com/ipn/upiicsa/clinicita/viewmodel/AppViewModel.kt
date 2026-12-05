package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import com.ipn.upiicsa.clinicita.data.SesionActual
import com.ipn.upiicsa.clinicita.sync.Nube
import com.ipn.upiicsa.clinicita.sync.SincronizacionWorker
import com.ipn.upiicsa.clinicita.util.EstadoRed
import com.ipn.upiicsa.clinicita.util.Red
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/** Estado común a todas las pantallas: sesión, conexión (Modo Avión) y cola de sincronización. */
class AppViewModel(app: Application) : BaseViewModel(app) {

    val sesion: Flow<SesionActual?> = dataStore.sesion
    val red: StateFlow<EstadoRed> = Red.estado
    val pendientes: Flow<Int> = repo.pendientesDeSincronizar()
    val nubeConfigurada: Boolean get() = Nube.configurada

    /** Garantiza los datos de demostración y devuelve la sesión guardada (o null). */
    suspend fun prepararYObtenerSesion(): SesionActual? {
        repo.sembrarDemo()
        return dataStore.sesion.first()
    }

    suspend fun cerrarSesion() = dataStore.cerrarSesion()

    fun sincronizarAhora() {
        if (!Nube.configurada) {
            avisar("La nube no está configurada: los datos se guardan solo en este teléfono")
            return
        }
        if (!Red.estado.value.enLinea) {
            avisar("Sin conexión: se sincronizará automáticamente al volver el internet")
        } else {
            avisar("Sincronizando con la nube...")
        }
        SincronizacionWorker.programar(ctx)
    }
}

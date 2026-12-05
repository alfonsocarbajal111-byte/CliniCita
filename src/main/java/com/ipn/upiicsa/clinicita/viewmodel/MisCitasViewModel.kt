package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.util.Formato
import com.ipn.upiicsa.clinicita.util.Notificaciones
import com.ipn.upiicsa.clinicita.util.Ubicacion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Resultado del check-in con GPS para mostrarlo en un diálogo. */
data class ResultadoLlegada(val exito: Boolean, val coordenadas: String, val precision: Int?, val distancia: String, val mensaje: String)

@OptIn(ExperimentalCoroutinesApi::class)
class MisCitasViewModel(app: Application, private val estado: SavedStateHandle) : BaseViewModel(app) {

    val citas: StateFlow<List<CitaEntity>?> = dataStore.sesion.filterNotNull()
        .flatMapLatest { repo.citasDePaciente(it.usuarioId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _buscandoUbicacion = MutableStateFlow(false)
    val buscandoUbicacion: StateFlow<Boolean> = _buscandoUbicacion

    private val _llegada = Channel<ResultadoLlegada>(Channel.BUFFERED)
    val llegada: Flow<ResultadoLlegada> = _llegada.receiveAsFlow()

    /** Cita para la que se pidió el permiso de ubicación (sobrevive a la rotación mientras se muestra el diálogo). */
    var citaLlegadaPendiente: Long
        get() = estado[CLAVE_CITA_GPS] ?: 0L
        set(v) { estado[CLAVE_CITA_GPS] = v }

    private suspend fun pacienteId(): Long = dataStore.sesion.first()?.usuarioId ?: 0L

    fun cancelar(c: CitaEntity) {
        viewModelScope.launch {
            when (val r = repo.cancelarCita(c.id, pacienteId())) {
                is Resultado.Ok -> {
                    Notificaciones.cancelarRecordatorios(ctx, c.id)
                    avisar("Cita cancelada")
                }
                is Resultado.Error -> avisar(r.mensaje)
            }
        }
    }

    suspend fun horasDisponibles(doctorId: Long, fecha: String): List<String> =
        repo.horasDisponibles(pacienteId(), doctorId, fecha)

    /** Devuelve null si se reprogramó, o el mensaje de error para mostrarlo en el diálogo. */
    suspend fun reprogramar(c: CitaEntity, fecha: String, hora: String): String? =
        when (val r = repo.reprogramarCita(c.id, pacienteId(), fecha, hora)) {
            is Resultado.Ok -> {
                Notificaciones.cancelarRecordatorios(ctx, c.id)
                Notificaciones.programarRecordatorios(ctx, r.valor)
                avisar("Cita reprogramada para el ${Formato.fechaCorta(fecha)} a las ${r.valor.hora}")
                null
            }
            is Resultado.Error -> r.mensaje
        }

    /** Lee el GPS y registra la llegada a la clínica. */
    fun registrarLlegada(citaId: Long) {
        if (_buscandoUbicacion.value) return
        _buscandoUbicacion.value = true
        viewModelScope.launch {
            try {
                val loc = Ubicacion.obtener(ctx)
                if (loc == null) {
                    avisar("No se pudo obtener tu ubicación. Acércate a una ventana o sal al exterior e inténtalo de nuevo")
                    return@launch
                }
                val coords = Ubicacion.coordenadas(loc.latitude, loc.longitude)
                val distancia = Ubicacion.texto(Ubicacion.distanciaAClinica(loc.latitude, loc.longitude))
                val precision = if (loc.hasAccuracy()) loc.accuracy.toInt() else null
                val r = repo.registrarLlegada(citaId, pacienteId(), loc.latitude, loc.longitude)
                _llegada.send(
                    when (r) {
                        is Resultado.Ok -> ResultadoLlegada(true, coords, precision, distancia,
                            "Llegada registrada. El médico ya sabe que estás en la clínica.")
                        is Resultado.Error -> ResultadoLlegada(false, coords, precision, distancia, r.mensaje)
                    }
                )
            } finally {
                _buscandoUbicacion.value = false
                citaLlegadaPendiente = 0L
            }
        }
    }

    companion object {
        private const val CLAVE_CITA_GPS = "citaGps"
    }
}

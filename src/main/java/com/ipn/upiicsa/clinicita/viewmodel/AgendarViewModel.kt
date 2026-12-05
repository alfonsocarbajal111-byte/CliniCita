package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.DoctorDisponible
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.util.Notificaciones
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * Agendar cita. Médico, fecha y horario elegidos se guardan en SavedStateHandle:
 * sobreviven a la rotación y a que Android cierre la app en segundo plano (prueba CP-04).
 */
class AgendarViewModel(app: Application, private val estado: SavedStateHandle) : BaseViewModel(app) {

    private var pacienteId = 0L

    private val _doctores = MutableStateFlow<List<DoctorDisponible>?>(null) // null = cargando
    val doctores: StateFlow<List<DoctorDisponible>?> = _doctores

    private val _horas = MutableStateFlow<List<String>?>(null) // null = falta médico o fecha
    val horas: StateFlow<List<String>?> = _horas

    private val _intervalo = MutableStateFlow<Int?>(null)
    val intervalo: StateFlow<Int?> = _intervalo

    val fecha: StateFlow<String?> = estado.getStateFlow(CLAVE_FECHA, null)
    val posDoctor: Int get() = estado[CLAVE_DOCTOR] ?: 0
    val posHora: Int get() = estado[CLAVE_HORA] ?: 0

    private val _agendada = Channel<CitaEntity>(Channel.BUFFERED)
    val agendada: Flow<CitaEntity> = _agendada.receiveAsFlow()

    init {
        viewModelScope.launch {
            pacienteId = dataStore.sesion.first()?.usuarioId ?: 0L
            _doctores.value = repo.doctoresDisponibles()
            actualizarHorarios()
        }
    }

    fun seleccionarDoctor(pos: Int) {
        if (_doctores.value.isNullOrEmpty() || pos == posDoctor) return
        estado[CLAVE_DOCTOR] = pos
        estado[CLAVE_HORA] = 0
        actualizarHorarios()
    }

    fun seleccionarFecha(nueva: String) {
        estado[CLAVE_FECHA] = nueva
        estado[CLAVE_HORA] = 0
        actualizarHorarios()
    }

    fun seleccionarHora(pos: Int) {
        if (_horas.value.isNullOrEmpty()) return
        estado[CLAVE_HORA] = pos
    }

    fun doctorSeleccionado(): DoctorDisponible? =
        _doctores.value?.getOrNull(posDoctor - 1)

    private fun actualizarHorarios() {
        val doctor = doctorSeleccionado()
        val dia = fecha.value
        if (doctor == null || dia == null || pacienteId == 0L) {
            _horas.value = null
            return
        }
        viewModelScope.launch {
            _intervalo.value = repo.intervaloPara(pacienteId)
            _horas.value = repo.horasDisponibles(pacienteId, doctor.doctor.id, dia)
        }
    }

    fun confirmar() {
        val doctor = doctorSeleccionado()
        val dia = fecha.value
        val hora = _horas.value?.getOrNull(posHora - 1)
        if (doctor == null || dia == null || hora == null) {
            avisar("Selecciona médico, fecha y horario")
            return
        }
        viewModelScope.launch {
            when (val r = repo.agendarCita(pacienteId, doctor.doctor.id, dia, hora)) {
                is Resultado.Ok -> {
                    Notificaciones.mostrarCitaAgendada(ctx, r.valor)
                    Notificaciones.programarRecordatorios(ctx, r.valor)
                    _agendada.send(r.valor)
                }
                is Resultado.Error -> {
                    avisar(r.mensaje)
                    actualizarHorarios() // por si alguien más ocupó el horario
                }
            }
        }
    }

    companion object {
        private const val CLAVE_FECHA = "fecha"
        private const val CLAVE_DOCTOR = "posDoctor"
        private const val CLAVE_HORA = "posHora"
    }
}

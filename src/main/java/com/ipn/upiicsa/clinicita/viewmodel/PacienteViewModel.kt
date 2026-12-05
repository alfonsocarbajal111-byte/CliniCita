package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Estado
import com.ipn.upiicsa.clinicita.data.PacienteEntity
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.util.Horarios
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDateTime

/** Panel del paciente: datos del perfil (foto) y su próxima cita, observados desde Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class PacienteViewModel(app: Application) : BaseViewModel(app) {

    private val sesionPaciente = dataStore.sesion.filterNotNull().filter { it.rol == Rol.PACIENTE }

    val paciente: StateFlow<PacienteEntity?> = sesionPaciente
        .flatMapLatest { repo.observarPaciente(it.usuarioId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val proximaCita: StateFlow<CitaEntity?> = sesionPaciente
        .flatMapLatest { repo.citasDePaciente(it.usuarioId) }
        .map { citas ->
            val ahora = LocalDateTime.now()
            citas.filter { Estado.esActiva(it.estado) && !Horarios.fechaHora(it.fecha, it.hora).isBefore(ahora) }
                .minByOrNull { Horarios.fechaHora(it.fecha, it.hora) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

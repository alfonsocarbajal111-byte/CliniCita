package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Estado
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.util.Horarios
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class DoctorViewModel(app: Application, private val estado: SavedStateHandle) : BaseViewModel(app) {

    private val sesionDoctor = dataStore.sesion.filterNotNull().filter { it.rol == Rol.DOCTOR }

    /** Filtro elegido (Hoy / Próximas / Concluidas); se conserva al rotar. */
    val filtro: StateFlow<Int> = estado.getStateFlow(CLAVE_FILTRO, FILTRO_HOY)

    val encabezado: StateFlow<String?> = sesionDoctor.map { s ->
        val doctor = repo.doctor(s.usuarioId)
        val consultorio = doctor?.consultorioId?.let { repo.consultorio(it) }
        "${s.nombre} · ${consultorio?.nombre ?: "Sin consultorio"}"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Solo se cargan las citas de ESTE doctor
    val citasVisibles: StateFlow<List<CitaEntity>?> =
        combine(sesionDoctor.flatMapLatest { repo.citasDeDoctor(it.usuarioId) }, filtro) { citas, f ->
            val hoy = LocalDate.now().toString()
            when (f) {
                FILTRO_HOY -> citas.filter { Estado.esActiva(it.estado) && Horarios.esHoy(it.fecha) }
                FILTRO_PROXIMAS -> citas.filter { Estado.esActiva(it.estado) && it.fecha > hoy }
                else -> citas.filter { it.estado == Estado.COMPLETADA }.reversed()
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun cambiarFiltro(f: Int) {
        estado[CLAVE_FILTRO] = f
    }

    suspend fun historial(pacienteId: Long): List<CitaEntity> = repo.historialDePaciente(pacienteId)

    /** null = consulta concluida; si no, el mensaje de error para el diálogo. */
    suspend fun concluir(c: CitaEntity, diagnostico: String, receta: String): String? {
        val doctorId = dataStore.sesion.first()?.usuarioId ?: 0L
        return when (val r = repo.concluirCita(c.id, doctorId, diagnostico, receta)) {
            is Resultado.Ok -> {
                avisar("Consulta concluida")
                null
            }
            is Resultado.Error -> r.mensaje
        }
    }

    companion object {
        const val FILTRO_HOY = 0
        const val FILTRO_PROXIMAS = 1
        const val FILTRO_CONCLUIDAS = 2
        private const val CLAVE_FILTRO = "filtro"
    }
}

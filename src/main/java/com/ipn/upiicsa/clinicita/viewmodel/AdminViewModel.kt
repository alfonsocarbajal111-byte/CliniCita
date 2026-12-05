package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.ConsultorioEntity
import com.ipn.upiicsa.clinicita.data.DatosDoctor
import com.ipn.upiicsa.clinicita.data.DoctorEntity
import com.ipn.upiicsa.clinicita.data.PacienteEntity
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.util.Notificaciones
import kotlinx.coroutines.flow.Flow

/** Panel de administración: expone los flujos de Room y las operaciones del Repository. */
class AdminViewModel(app: Application, private val estado: SavedStateHandle) : BaseViewModel(app) {

    /** Sección abierta (citas, médicos, consultorios o pacientes); se conserva al rotar. */
    var seccion: Int
        get() = estado[CLAVE_SECCION] ?: SECCION_CITAS
        set(v) { estado[CLAVE_SECCION] = v }

    fun todasLasCitas(): Flow<List<CitaEntity>> = repo.todasLasCitas()
    fun todosLosDoctores(): Flow<List<DoctorEntity>> = repo.todosLosDoctores()
    fun todosLosConsultorios(): Flow<List<ConsultorioEntity>> = repo.todosLosConsultorios()
    fun todosLosPacientes(): Flow<List<PacienteEntity>> = repo.todosLosPacientes()

    suspend fun consultoriosActivos(): List<ConsultorioEntity> = repo.consultoriosActivos()

    suspend fun cancelarCita(id: Long): Resultado<Unit> {
        val r = repo.cancelarCita(id, null)
        if (r is Resultado.Ok) Notificaciones.cancelarRecordatorios(ctx, id)
        return r
    }

    suspend fun validarDoctor(id: Long) = repo.validarDoctor(id)
    suspend fun darDeBajaDoctor(id: Long) = repo.darDeBajaDoctor(id)
    suspend fun guardarDoctor(id: Long?, d: DatosDoctor, validado: Boolean) = repo.guardarDoctor(id, d, validado)
    suspend fun guardarConsultorio(id: Long?, nombre: String, piso: String, horario: String, activo: Boolean) =
        repo.guardarConsultorio(id, nombre, piso, horario, activo)
    suspend fun eliminarConsultorio(id: Long) = repo.eliminarConsultorio(id)

    companion object {
        const val SECCION_CITAS = 0
        const val SECCION_DOCTORES = 1
        const val SECCION_CONSULTORIOS = 2
        const val SECCION_PACIENTES = 3
        private const val CLAVE_SECCION = "seccion"
    }
}

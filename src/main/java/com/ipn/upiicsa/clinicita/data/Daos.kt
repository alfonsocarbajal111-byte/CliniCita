package com.ipn.upiicsa.clinicita.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PacienteDao {
    @Insert
    suspend fun insertar(paciente: PacienteEntity): Long

    @Update
    suspend fun actualizar(paciente: PacienteEntity)

    @Query("SELECT * FROM pacientes WHERE nss = :nss LIMIT 1")
    suspend fun porNss(nss: String): PacienteEntity?

    @Query("SELECT * FROM pacientes WHERE id = :id LIMIT 1")
    suspend fun porId(id: Long): PacienteEntity?

    @Query("SELECT COUNT(*) FROM pacientes WHERE nss = :nss AND id != :excluirId")
    suspend fun contarNss(nss: String, excluirId: Long): Int

    @Query("SELECT COUNT(*) FROM pacientes WHERE curp = :curp AND id != :excluirId")
    suspend fun contarCurp(curp: String, excluirId: Long): Int

    @Query("SELECT COUNT(*) FROM pacientes WHERE email = :email AND id != :excluirId")
    suspend fun contarEmail(email: String, excluirId: Long): Int

    @Query("UPDATE pacientes SET passwordHash = :hash, salt = :salt WHERE id = :id")
    suspend fun cambiarPassword(id: Long, hash: String, salt: String)

    @Query("UPDATE pacientes SET fotoRuta = :ruta, sincronizado = 0 WHERE id = :id")
    suspend fun cambiarFoto(id: Long, ruta: String)

    @Query("SELECT * FROM pacientes WHERE id = :id LIMIT 1")
    fun observar(id: Long): Flow<PacienteEntity?>

    // ----- Cola de sincronización -----
    @Query("SELECT * FROM pacientes WHERE sincronizado = 0")
    suspend fun pendientes(): List<PacienteEntity>

    /** Solo marca como sincronizado si no cambió desde que se leyó (evita perder ediciones hechas a mitad de la subida). */
    @Query("UPDATE pacientes SET sincronizado = 1 WHERE id = :id AND IFNULL(fotoRuta, '') = IFNULL(:fotoRuta, '') AND email = :email AND celular = :celular")
    suspend fun marcarSincronizado(id: Long, fotoRuta: String?, email: String, celular: String)

    @Query("SELECT COUNT(*) FROM pacientes WHERE sincronizado = 0")
    fun contarPendientes(): Flow<Int>

    @Query("SELECT * FROM pacientes ORDER BY creadoEn DESC")
    fun todos(): Flow<List<PacienteEntity>>
}

@Dao
interface DoctorDao {
    @Insert
    suspend fun insertar(doctor: DoctorEntity): Long

    @Update
    suspend fun actualizar(doctor: DoctorEntity)

    @Delete
    suspend fun eliminar(doctor: DoctorEntity)

    @Query("SELECT * FROM doctores WHERE cedula = :cedula LIMIT 1")
    suspend fun porCedula(cedula: String): DoctorEntity?

    @Query("SELECT * FROM doctores WHERE id = :id LIMIT 1")
    suspend fun porId(id: Long): DoctorEntity?

    @Query("SELECT COUNT(*) FROM doctores WHERE cedula = :cedula AND id != :excluirId")
    suspend fun contarCedula(cedula: String, excluirId: Long): Int

    @Query("SELECT COUNT(*) FROM doctores WHERE consultorioId = :consultorioId")
    suspend fun contarPorConsultorio(consultorioId: Long): Int

    @Query("UPDATE doctores SET validado = 1 WHERE id = :id")
    suspend fun validar(id: Long)

    @Query("SELECT * FROM doctores ORDER BY validado ASC, nombres ASC")
    fun todos(): Flow<List<DoctorEntity>>

    /** Solo doctores validados y con consultorio activo (los que un paciente puede elegir). */
    @Query(
        """
        SELECT d.* FROM doctores d
        INNER JOIN consultorios c ON c.id = d.consultorioId
        WHERE d.validado = 1 AND c.activo = 1
        ORDER BY d.nombres ASC
        """
    )
    suspend fun disponibles(): List<DoctorEntity>
}

@Dao
interface ConsultorioDao {
    @Insert
    suspend fun insertar(consultorio: ConsultorioEntity): Long

    @Update
    suspend fun actualizar(consultorio: ConsultorioEntity)

    @Delete
    suspend fun eliminar(consultorio: ConsultorioEntity)

    @Query("SELECT * FROM consultorios WHERE id = :id LIMIT 1")
    suspend fun porId(id: Long): ConsultorioEntity?

    @Query("SELECT COUNT(*) FROM consultorios WHERE nombre = :nombre AND id != :excluirId")
    suspend fun contarNombre(nombre: String, excluirId: Long): Int

    @Query("SELECT COUNT(*) FROM consultorios")
    suspend fun contar(): Int

    @Query("SELECT * FROM consultorios ORDER BY nombre ASC")
    fun todos(): Flow<List<ConsultorioEntity>>

    @Query("SELECT * FROM consultorios WHERE activo = 1 ORDER BY nombre ASC")
    suspend fun activos(): List<ConsultorioEntity>
}

@Dao
interface CitaDao {
    @Insert
    suspend fun insertar(cita: CitaEntity): Long

    @Query("SELECT * FROM citas WHERE id = :id LIMIT 1")
    suspend fun porId(id: Long): CitaEntity?

    @Query("SELECT * FROM citas WHERE pacienteId = :pacienteId ORDER BY fecha DESC, hora DESC")
    fun dePaciente(pacienteId: Long): Flow<List<CitaEntity>>

    // Un doctor solo consulta SUS citas (evita acceder a datos de otros médicos)
    @Query("SELECT * FROM citas WHERE doctorId = :doctorId ORDER BY fecha ASC, hora ASC")
    fun deDoctor(doctorId: Long): Flow<List<CitaEntity>>

    @Query("SELECT * FROM citas ORDER BY fecha DESC, hora DESC")
    fun todas(): Flow<List<CitaEntity>>

    @Query(
        "SELECT COUNT(*) FROM citas WHERE doctorId = :doctorId AND fecha = :fecha AND hora = :hora " +
            "AND estado IN ('PROGRAMADA','REPROGRAMADA')"
    )
    suspend fun contarActivasDoctor(doctorId: Long, fecha: String, hora: String): Int

    @Query(
        "SELECT COUNT(*) FROM citas WHERE pacienteId = :pacienteId AND fecha = :fecha AND hora = :hora " +
            "AND estado IN ('PROGRAMADA','REPROGRAMADA')"
    )
    suspend fun contarActivasPaciente(pacienteId: Long, fecha: String, hora: String): Int

    @Query(
        "SELECT hora FROM citas WHERE doctorId = :doctorId AND fecha = :fecha " +
            "AND estado IN ('PROGRAMADA','REPROGRAMADA')"
    )
    suspend fun horasOcupadas(doctorId: Long, fecha: String): List<String>

    @Query("SELECT COUNT(*) FROM citas WHERE pacienteId = :pacienteId AND estado = 'COMPLETADA'")
    suspend fun contarCompletadas(pacienteId: Long): Int

    @Query("SELECT COUNT(*) FROM citas WHERE doctorId = :doctorId AND estado IN ('PROGRAMADA','REPROGRAMADA')")
    suspend fun contarActivasDeDoctor(doctorId: Long): Int

    @Query("SELECT COUNT(*) FROM citas WHERE folio = :folio")
    suspend fun contarFolio(folio: String): Int

    @Query("UPDATE citas SET estado = 'CANCELADA', sincronizado = 0 WHERE id = :id AND estado IN ('PROGRAMADA','REPROGRAMADA')")
    suspend fun cancelar(id: Long): Int

    @Query(
        "UPDATE citas SET fecha = :fecha, hora = :hora, estado = 'REPROGRAMADA', sincronizado = 0 " +
            "WHERE id = :id AND estado IN ('PROGRAMADA','REPROGRAMADA')"
    )
    suspend fun reprogramar(id: Long, fecha: String, hora: String): Int

    // El expediente es inmutable: solo se puede concluir una cita activa, una única vez.
    @Query(
        "UPDATE citas SET estado = 'COMPLETADA', diagnostico = :diagnostico, receta = :receta, " +
            "concluidaEn = :ahora, sincronizado = 0 WHERE id = :id AND doctorId = :doctorId " +
            "AND estado IN ('PROGRAMADA','REPROGRAMADA')"
    )
    suspend fun concluir(id: Long, doctorId: Long, diagnostico: String, receta: String, ahora: Long): Int

    @Query("SELECT * FROM citas WHERE pacienteId = :pacienteId AND estado = 'COMPLETADA' ORDER BY fecha DESC, hora DESC")
    suspend fun historial(pacienteId: Long): List<CitaEntity>

    // Check-in con GPS: solo una vez y solo en citas activas
    @Query(
        "UPDATE citas SET llegadaEn = :ahora, llegadaLat = :lat, llegadaLng = :lng, sincronizado = 0 " +
            "WHERE id = :id AND pacienteId = :pacienteId AND llegadaEn IS NULL AND estado IN ('PROGRAMADA','REPROGRAMADA')"
    )
    suspend fun registrarLlegada(id: Long, pacienteId: Long, lat: Double, lng: Double, ahora: Long): Int

    // ----- Cola de sincronización (Queue & Sync) -----
    @Query("SELECT * FROM citas WHERE sincronizado = 0 ORDER BY creadoEn ASC")
    suspend fun pendientes(): List<CitaEntity>

    /** Marca como sincronizada solo si la cita no cambió mientras se subía (mismo estado, fecha, hora y llegada). */
    @Query(
        "UPDATE citas SET sincronizado = 1 WHERE id = :id AND estado = :estado AND fecha = :fecha AND hora = :hora " +
            "AND IFNULL(llegadaEn, 0) = IFNULL(:llegadaEn, 0)"
    )
    suspend fun marcarSincronizada(id: Long, estado: String, fecha: String, hora: String, llegadaEn: Long?)

    @Query("SELECT COUNT(*) FROM citas WHERE sincronizado = 0")
    fun contarPendientes(): Flow<Int>
}

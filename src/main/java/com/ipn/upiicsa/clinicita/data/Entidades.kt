package com.ipn.upiicsa.clinicita.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object Rol {
    const val PACIENTE = "PACIENTE"
    const val DOCTOR = "DOCTOR"
    const val ADMIN = "ADMIN"
}

object Estado {
    const val PROGRAMADA = "PROGRAMADA"
    const val REPROGRAMADA = "REPROGRAMADA"
    const val COMPLETADA = "COMPLETADA"
    const val CANCELADA = "CANCELADA"

    fun esActiva(estado: String) = estado == PROGRAMADA || estado == REPROGRAMADA
}

@Entity(
    tableName = "pacientes",
    indices = [
        Index(value = ["nss"], unique = true),
        Index(value = ["curp"], unique = true),
        Index(value = ["email"], unique = true)
    ]
)
data class PacienteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nss: String,
    val passwordHash: String,
    val salt: String,
    val nombres: String,
    val apellidoPaterno: String,
    val apellidoMaterno: String? = null,
    val curp: String,
    val telefono: String? = null,
    val celular: String,
    val email: String,
    val calle: String? = null,
    val numExt: String? = null,
    val numInt: String? = null,
    val cp: String,
    val municipio: String? = null,
    val creadoEn: Long = System.currentTimeMillis(),
    /** Ruta local de la foto de perfil tomada con la cámara (archivo JPEG comprimido). */
    val fotoRuta: String? = null,
    /** false = hay cambios que aún no se suben a la nube (cola de sincronización). */
    @ColumnInfo(defaultValue = "0") val sincronizado: Boolean = false
)

@Entity(
    tableName = "doctores",
    indices = [Index(value = ["cedula"], unique = true)]
)
data class DoctorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombres: String,
    val apellidoPaterno: String,
    val apellidoMaterno: String? = null,
    val cedula: String,
    val curp: String? = null,
    val celular: String? = null,
    val email: String? = null,
    val consultorioId: Long? = null,
    val passwordHash: String,
    val salt: String,
    /** Un doctor solo es visible para los pacientes cuando el administrador lo valida. */
    val validado: Boolean = false,
    val creadoEn: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "consultorios",
    indices = [Index(value = ["nombre"], unique = true)]
)
data class ConsultorioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val piso: String? = null,
    val horario: String? = null,
    val activo: Boolean = true
)

@Entity(
    tableName = "citas",
    indices = [
        Index(value = ["folio"], unique = true),
        Index(value = ["pacienteId"]),
        Index(value = ["doctorId", "fecha", "hora"])
    ]
)
data class CitaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folio: String,
    val pacienteId: Long,
    val pacienteNss: String,
    val pacienteNombre: String,
    val doctorId: Long,
    val doctorNombre: String,
    val consultorio: String,
    /** yyyy-MM-dd */
    val fecha: String,
    /** HH:mm */
    val hora: String,
    val estado: String = Estado.PROGRAMADA,
    val diagnostico: String? = null,
    val receta: String? = null,
    val creadoEn: Long = System.currentTimeMillis(),
    val concluidaEn: Long? = null,
    /** Registro de llegada con GPS (check-in) el día de la cita. */
    val llegadaEn: Long? = null,
    val llegadaLat: Double? = null,
    val llegadaLng: Double? = null,
    /** false = pendiente de subir a la nube; true = ya está en Firestore. */
    @ColumnInfo(defaultValue = "0") val sincronizado: Boolean = false
)

// Extensiones (fuera de las entidades para que Room no las tome como columnas)
val PacienteEntity.nombreCompleto: String
    get() = "$nombres $apellidoPaterno ${apellidoMaterno ?: ""}".trim()

val DoctorEntity.nombreCompleto: String
    get() = "$nombres $apellidoPaterno ${apellidoMaterno ?: ""}".trim()

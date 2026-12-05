package com.ipn.upiicsa.clinicita.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.ipn.upiicsa.clinicita.util.Horarios
import com.ipn.upiicsa.clinicita.util.Seguridad
import com.ipn.upiicsa.clinicita.util.Ubicacion
import com.ipn.upiicsa.clinicita.util.Validaciones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

sealed class Resultado<out T> {
    data class Ok<out T>(val valor: T) : Resultado<T>()
    data class Error(val mensaje: String) : Resultado<Nothing>()
}

data class DatosPaciente(
    val nss: String, val password: String, val confirmar: String,
    val nombres: String, val apPaterno: String, val apMaterno: String, val curp: String,
    val telefono: String, val celular: String, val email: String,
    val calle: String, val numExt: String, val numInt: String, val cp: String, val municipio: String
)

data class DatosDoctor(
    val nombres: String, val apPaterno: String, val apMaterno: String,
    val cedula: String, val curp: String, val celular: String, val email: String,
    val password: String, val consultorioId: Long?
)

data class DoctorDisponible(val doctor: DoctorEntity, val consultorio: ConsultorioEntity)

/** Aquí viven las reglas de negocio; las pantallas solo muestran el resultado. */
class ClinicaRepository private constructor(private val db: AppDatabase) {

    private val pacientes = db.pacienteDao()
    private val doctores = db.doctorDao()
    private val consultorios = db.consultorioDao()
    private val citas = db.citaDao()

    companion object {
        private const val ADMIN_USUARIO = "admin"
        private const val ADMIN_SAL = "5f2c9a41d0b37e86a1c4f09b2d7e3a58"
        /** Hash PBKDF2 de la contraseña del administrador: la contraseña ya no aparece en el código. */
        private const val ADMIN_HASH = "0488e13aa8bcdb3e78efd31a39f59d6df3922a1ab833b8d4075951084ecf3465"

        @Volatile
        private var INSTANCE: ClinicaRepository? = null

        fun obtener(context: Context): ClinicaRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ClinicaRepository(AppDatabase.getDatabase(context)).also { INSTANCE = it }
            }
    }

    // ---------- Flujos para las pantallas ----------
    fun citasDePaciente(id: Long): Flow<List<CitaEntity>> = citas.dePaciente(id)
    fun citasDeDoctor(id: Long): Flow<List<CitaEntity>> = citas.deDoctor(id)
    fun todasLasCitas(): Flow<List<CitaEntity>> = citas.todas()
    fun todosLosDoctores(): Flow<List<DoctorEntity>> = doctores.todos()
    fun todosLosConsultorios(): Flow<List<ConsultorioEntity>> = consultorios.todos()
    fun todosLosPacientes(): Flow<List<PacienteEntity>> = pacientes.todos()

    fun observarPaciente(id: Long): Flow<PacienteEntity?> = pacientes.observar(id)

    /** Total de registros que esperan subir a la nube (citas + perfiles). */
    fun pendientesDeSincronizar(): Flow<Int> =
        combine(citas.contarPendientes(), pacientes.contarPendientes()) { a, b -> a + b }

    suspend fun paciente(id: Long): PacienteEntity? = pacientes.porId(id)
    suspend fun doctor(id: Long): DoctorEntity? = doctores.porId(id)
    suspend fun consultorio(id: Long): ConsultorioEntity? = consultorios.porId(id)
    suspend fun consultoriosActivos(): List<ConsultorioEntity> = consultorios.activos()
    suspend fun historialDePaciente(id: Long): List<CitaEntity> = citas.historial(id)

    private suspend fun hash(password: String, sal: String): String =
        withContext(Dispatchers.Default) { Seguridad.hash(password, sal) }

    // ---------- Cola de sincronización (la usa SincronizacionWorker) ----------
    suspend fun citasPendientes(): List<CitaEntity> = citas.pendientes()
    suspend fun pacientesPendientes(): List<PacienteEntity> = pacientes.pendientes()
    suspend fun marcarCitaSincronizada(c: CitaEntity) =
        citas.marcarSincronizada(c.id, c.estado, c.fecha, c.hora, c.llegadaEn)
    suspend fun marcarPacienteSincronizado(p: PacienteEntity) =
        pacientes.marcarSincronizado(p.id, p.fotoRuta, p.email, p.celular)

    // ---------- Datos de demostración ----------
    private val candadoDemo = Mutex()

    suspend fun sembrarDemo() = candadoDemo.withLock { sembrarDemoInterno() }

    private suspend fun sembrarDemoInterno() {
        if (consultorios.contar() > 0) return
        val c1 = consultorios.insertar(ConsultorioEntity(nombre = "Consultorio 101", piso = "Planta baja", horario = "09:00 - 14:00"))
        val c2 = consultorios.insertar(ConsultorioEntity(nombre = "Consultorio 102", piso = "Planta baja", horario = "09:00 - 14:00"))
        consultorios.insertar(ConsultorioEntity(nombre = "Consultorio 201", piso = "Primer piso", horario = "09:00 - 14:00"))

        suspend fun doctorDemo(n: String, ap: String, am: String, cedula: String, c: Long?, validado: Boolean) {
            val sal = Seguridad.generarSal()
            doctores.insertar(
                DoctorEntity(
                    nombres = n, apellidoPaterno = ap, apellidoMaterno = am, cedula = cedula,
                    consultorioId = c, passwordHash = hash("Doctor#2026", sal), salt = sal, validado = validado
                )
            )
        }
        doctorDemo("Laura", "Méndez", "Ríos", "12345678", c1, true)
        doctorDemo("Carlos", "Ortega", "Vega", "87654321", c2, true)
        doctorDemo("Ana", "Salazar", "Cruz", "11223344", null, false) // pendiente de validar

        val sal = Seguridad.generarSal()
        pacientes.insertar(
            PacienteEntity(
                nss = "1234567890", passwordHash = hash("Paciente#2026", sal), salt = sal,
                nombres = "Juan", apellidoPaterno = "Pérez", apellidoMaterno = "López",
                curp = "PELJ900101HDFRPN09", celular = "5512345678", email = "juan.demo@clinicita.mx",
                cp = "07738", municipio = "Gustavo A. Madero"
            )
        )
    }

    // ---------- Inicio de sesión ----------
    suspend fun loginPaciente(nss: String, password: String): Resultado<PacienteEntity> {
        val p = pacientes.porNss(nss.trim())
        if (p == null || hash(password, p.salt) != p.passwordHash) {
            return Resultado.Error("NSS o contraseña incorrectos")
        }
        return Resultado.Ok(p)
    }

    suspend fun loginDoctor(cedula: String, password: String): Resultado<DoctorEntity> {
        val d = doctores.porCedula(cedula.trim())
        if (d == null || hash(password, d.salt) != d.passwordHash) {
            return Resultado.Error("Cédula o contraseña incorrectas")
        }
        if (!d.validado) return Resultado.Error("Tu cuenta aún no ha sido validada por el administrador")
        return Resultado.Ok(d)
    }

    suspend fun loginAdmin(usuario: String, password: String): Resultado<Unit> {
        val correcto = usuario.trim() == ADMIN_USUARIO &&
            hash(password, ADMIN_SAL) == ADMIN_HASH
        return if (correcto) Resultado.Ok(Unit) else Resultado.Error("Credenciales inválidas")
    }

    // ---------- Pacientes ----------
    suspend fun registrarPaciente(d: DatosPaciente): Resultado<Long> {
        Validaciones.errorPaso1(d.nss, d.password, d.confirmar, d.nombres, d.apPaterno, d.apMaterno, d.curp)
            ?.let { return Resultado.Error(it) }
        Validaciones.errorPaso2(d.telefono, d.celular, d.email, d.cp)
            ?.let { return Resultado.Error(it) }

        val nss = d.nss.trim()
        val curp = d.curp.trim().uppercase()
        val email = d.email.trim().lowercase()
        if (pacientes.contarNss(nss, 0) > 0) return Resultado.Error("Este NSS ya se encuentra registrado en el sistema")
        if (pacientes.contarCurp(curp, 0) > 0) return Resultado.Error("Este CURP ya se encuentra registrado")
        if (pacientes.contarEmail(email, 0) > 0) return Resultado.Error("Este correo ya se encuentra registrado")

        val sal = Seguridad.generarSal()
        return try {
            Resultado.Ok(
                pacientes.insertar(
                    PacienteEntity(
                        nss = nss, passwordHash = hash(d.password, sal), salt = sal,
                        nombres = d.nombres.trim(), apellidoPaterno = d.apPaterno.trim(),
                        apellidoMaterno = d.apMaterno.trim().ifEmpty { null },
                        curp = curp, telefono = d.telefono.trim().ifEmpty { null },
                        celular = d.celular.trim(), email = email,
                        calle = d.calle.trim().ifEmpty { null }, numExt = d.numExt.trim().ifEmpty { null },
                        numInt = d.numInt.trim().ifEmpty { null }, cp = d.cp.trim(),
                        municipio = d.municipio.trim().ifEmpty { null }
                    )
                )
            )
        } catch (e: SQLiteConstraintException) {
            Resultado.Error("Ya existe un paciente con esos datos (NSS, CURP o correo)")
        }
    }

    suspend fun actualizarContacto(
        id: Long, telefono: String, celular: String, email: String,
        calle: String, numExt: String, numInt: String, cp: String, municipio: String
    ): Resultado<Unit> {
        Validaciones.errorPaso2(telefono, celular, email, cp)?.let { return Resultado.Error(it) }
        val actual = pacientes.porId(id) ?: return Resultado.Error("Paciente no encontrado")
        val correo = email.trim().lowercase()
        if (pacientes.contarEmail(correo, id) > 0) return Resultado.Error("Ese correo ya lo usa otro paciente")
        pacientes.actualizar(
            actual.copy(
                telefono = telefono.trim().ifEmpty { null }, celular = celular.trim(), email = correo,
                calle = calle.trim().ifEmpty { null }, numExt = numExt.trim().ifEmpty { null },
                numInt = numInt.trim().ifEmpty { null }, cp = cp.trim(),
                municipio = municipio.trim().ifEmpty { null },
                sincronizado = false
            )
        )
        return Resultado.Ok(Unit)
    }

    suspend fun guardarFotoPerfil(id: Long, ruta: String): Resultado<Unit> {
        pacientes.porId(id) ?: return Resultado.Error("Paciente no encontrado")
        pacientes.cambiarFoto(id, ruta)
        return Resultado.Ok(Unit)
    }

    suspend fun cambiarPassword(id: Long, actual: String, nueva: String, confirmar: String): Resultado<Unit> {
        val p = pacientes.porId(id) ?: return Resultado.Error("Paciente no encontrado")
        if (hash(actual, p.salt) != p.passwordHash) return Resultado.Error("La contraseña actual es incorrecta")
        if (nueva != confirmar) return Resultado.Error("Las contraseñas nuevas no coinciden")
        Validaciones.errorPassword(nueva)?.let { return Resultado.Error(it) }
        if (nueva == actual) return Resultado.Error("La nueva contraseña debe ser distinta a la actual")
        val sal = Seguridad.generarSal()
        pacientes.cambiarPassword(id, hash(nueva, sal), sal)
        return Resultado.Ok(Unit)
    }

    // ---------- Agenda ----------
    /** Paciente recurrente (ya tuvo una consulta completada): intervalos de 15 min; nuevo: 30 min. */
    suspend fun intervaloPara(pacienteId: Long): Int =
        if (citas.contarCompletadas(pacienteId) > 0) 15 else 30

    suspend fun doctoresDisponibles(): List<DoctorDisponible> =
        doctores.disponibles().mapNotNull { d ->
            d.consultorioId?.let { cid -> consultorios.porId(cid) }?.let { DoctorDisponible(d, it) }
        }

    suspend fun horasDisponibles(pacienteId: Long, doctorId: Long, fecha: String): List<String> {
        val ocupadas = citas.horasOcupadas(doctorId, fecha).toSet()
        return Horarios.franjas(intervaloPara(pacienteId)).filter { it !in ocupadas }
    }

    private suspend fun folioUnico(): String {
        repeat(10) {
            val folio = "FOL-" + (100000..999999).random()
            if (citas.contarFolio(folio) == 0) return folio
        }
        return "FOL-" + System.currentTimeMillis().toString().takeLast(8)
    }

    suspend fun agendarCita(pacienteId: Long, doctorId: Long, fecha: String, hora: String): Resultado<CitaEntity> =
        db.withTransaction {
            val paciente = pacientes.porId(pacienteId)
                ?: return@withTransaction Resultado.Error("Paciente no encontrado")
            val doctor = doctores.porId(doctorId)
            val consultorio = doctor?.consultorioId?.let { consultorios.porId(it) }
            if (doctor == null || !doctor.validado || consultorio == null || !consultorio.activo) {
                return@withTransaction Resultado.Error("Este doctor no está disponible para agendar")
            }
            val dia = try { LocalDate.parse(fecha) } catch (e: Exception) {
                return@withTransaction Resultado.Error("Seleccione una fecha válida")
            }
            if (dia.isBefore(Horarios.fechaMinima())) {
                return@withTransaction Resultado.Error("Solo puede agendar desde 2 días después de hoy")
            }
            if (hora !in Horarios.franjas(intervaloPara(pacienteId))) {
                return@withTransaction Resultado.Error("Seleccione un horario válido")
            }
            // Control de concurrencia: la verificación y el insert ocurren en la misma transacción.
            if (citas.contarActivasDoctor(doctorId, fecha, hora) > 0) {
                return@withTransaction Resultado.Error("Ese horario ya fue ocupado. Elija otro")
            }
            if (citas.contarActivasPaciente(pacienteId, fecha, hora) > 0) {
                return@withTransaction Resultado.Error("Ya tiene otra cita en ese mismo horario")
            }
            val nueva = CitaEntity(
                folio = folioUnico(), pacienteId = paciente.id, pacienteNss = paciente.nss,
                pacienteNombre = paciente.nombreCompleto, doctorId = doctor.id,
                doctorNombre = doctor.nombreCompleto, consultorio = consultorio.nombre,
                fecha = fecha, hora = hora
            )
            Resultado.Ok(nueva.copy(id = citas.insertar(nueva)))
        }

    suspend fun reprogramarCita(citaId: Long, pacienteId: Long, fecha: String, hora: String): Resultado<CitaEntity> =
        db.withTransaction {
            val cita = citas.porId(citaId)
            if (cita == null || cita.pacienteId != pacienteId) {
                return@withTransaction Resultado.Error("Cita no encontrada")
            }
            if (!Estado.esActiva(cita.estado)) {
                return@withTransaction Resultado.Error("Esta cita ya no se puede reprogramar")
            }
            if (!Horarios.puedeModificar(cita.fecha, cita.hora)) {
                return@withTransaction Resultado.Error(
                    "Solo puede reprogramar con al menos ${Horarios.HORAS_MINIMAS_CANCELACION} horas de anticipación"
                )
            }
            val dia = try { LocalDate.parse(fecha) } catch (e: Exception) {
                return@withTransaction Resultado.Error("Seleccione una fecha válida")
            }
            if (dia.isBefore(Horarios.fechaMinima())) {
                return@withTransaction Resultado.Error("Solo puede reprogramar desde 2 días después de hoy")
            }
            if (hora !in Horarios.franjas(intervaloPara(pacienteId))) {
                return@withTransaction Resultado.Error("Seleccione un horario válido")
            }
            if (fecha == cita.fecha && hora == cita.hora) {
                return@withTransaction Resultado.Error("Elija una fecha u hora distinta a la actual")
            }
            if (citas.contarActivasDoctor(cita.doctorId, fecha, hora) > 0) {
                return@withTransaction Resultado.Error("Ese horario ya fue ocupado. Elija otro")
            }
            if (citas.reprogramar(citaId, fecha, hora) == 0) {
                return@withTransaction Resultado.Error("No se pudo reprogramar la cita")
            }
            Resultado.Ok(cita.copy(fecha = fecha, hora = hora, estado = Estado.REPROGRAMADA))
        }

    /** pacienteId != null: lo cancela el paciente (aplica la regla de 4 horas). null: lo cancela el administrador. */
    suspend fun cancelarCita(citaId: Long, pacienteId: Long?): Resultado<Unit> =
        db.withTransaction {
            val cita = citas.porId(citaId) ?: return@withTransaction Resultado.Error("Cita no encontrada")
            if (pacienteId != null && cita.pacienteId != pacienteId) {
                return@withTransaction Resultado.Error("Cita no encontrada")
            }
            if (!Estado.esActiva(cita.estado)) {
                return@withTransaction Resultado.Error("Esta cita ya no se puede cancelar")
            }
            if (pacienteId != null && !Horarios.puedeModificar(cita.fecha, cita.hora)) {
                return@withTransaction Resultado.Error(
                    "Solo puede cancelar con al menos ${Horarios.HORAS_MINIMAS_CANCELACION} horas de anticipación"
                )
            }
            if (citas.cancelar(citaId) == 0) Resultado.Error("No se pudo cancelar la cita") else Resultado.Ok(Unit)
        }

    suspend fun concluirCita(citaId: Long, doctorId: Long, diagnostico: String, receta: String): Resultado<Unit> =
        db.withTransaction {
            val cita = citas.porId(citaId)
            // Un médico solo puede atender sus propias citas
            if (cita == null || cita.doctorId != doctorId) {
                return@withTransaction Resultado.Error("Cita no encontrada")
            }
            if (!Estado.esActiva(cita.estado)) {
                return@withTransaction Resultado.Error("Esta consulta ya fue concluida o cancelada")
            }
            if (!Horarios.esHoy(cita.fecha)) {
                return@withTransaction Resultado.Error("Solo puedes atender al paciente el día de su cita")
            }
            if (diagnostico.isBlank() || receta.isBlank()) {
                return@withTransaction Resultado.Error("Debes llenar el diagnóstico y la receta")
            }
            val filas = citas.concluir(citaId, doctorId, diagnostico.trim(), receta.trim(), System.currentTimeMillis())
            if (filas == 0) Resultado.Error("No se pudo guardar la consulta") else Resultado.Ok(Unit)
        }

    /**
     * Check-in con GPS: el paciente registra su llegada el día de la cita.
     * Solo se acepta si está a [Ubicacion.RADIO_LLEGADA_M] metros o menos de la clínica.
     */
    suspend fun registrarLlegada(citaId: Long, pacienteId: Long, lat: Double, lng: Double): Resultado<Int> {
        val cita = citas.porId(citaId)
        if (cita == null || cita.pacienteId != pacienteId) return Resultado.Error("Cita no encontrada")
        if (!Estado.esActiva(cita.estado)) return Resultado.Error("Esta cita ya no está activa")
        if (!Horarios.esHoy(cita.fecha)) return Resultado.Error("Solo puedes registrar tu llegada el día de la cita")
        if (cita.llegadaEn != null) return Resultado.Error("Tu llegada ya estaba registrada")
        val distancia = Ubicacion.distanciaAClinica(lat, lng)
        if (distancia > Ubicacion.RADIO_LLEGADA_M) {
            return Resultado.Error(
                "Estás a ${Ubicacion.texto(distancia)} de la clínica. " +
                    "Registra tu llegada cuando estés en la recepción."
            )
        }
        val filas = citas.registrarLlegada(citaId, pacienteId, lat, lng, System.currentTimeMillis())
        return if (filas == 0) Resultado.Error("No se pudo registrar tu llegada") else Resultado.Ok(distancia.toInt())
    }

    // ---------- Doctores ----------
    /** Solicitud de alta hecha por el propio médico: queda pendiente hasta que el administrador la valide. */
    suspend fun solicitarAltaDoctor(d: DatosDoctor): Resultado<Long> =
        guardarDoctor(null, d.copy(consultorioId = null), validado = false)

    suspend fun guardarDoctor(idExistente: Long?, d: DatosDoctor, validado: Boolean): Resultado<Long> {
        Validaciones.errorNombre("El nombre", d.nombres)?.let { return Resultado.Error(it) }
        Validaciones.errorNombre("El apellido paterno", d.apPaterno)?.let { return Resultado.Error(it) }
        Validaciones.errorNombre("El apellido materno", d.apMaterno, obligatorio = false)?.let { return Resultado.Error(it) }
        Validaciones.errorCedula(d.cedula.trim())?.let { return Resultado.Error(it) }
        if (d.curp.isNotBlank()) Validaciones.errorCurp(d.curp)?.let { return Resultado.Error(it) }
        if (d.celular.isNotBlank()) Validaciones.errorCelular(d.celular)?.let { return Resultado.Error(it) }
        if (d.email.isNotBlank()) Validaciones.errorEmail(d.email)?.let { return Resultado.Error(it) }
        if (idExistente == null || d.password.isNotEmpty()) {
            Validaciones.errorPassword(d.password)?.let { return Resultado.Error(it) }
        }
        if (validado && d.consultorioId == null) return Resultado.Error("Debe asignar un consultorio al doctor")
        d.consultorioId?.let { if (consultorios.porId(it) == null) return Resultado.Error("El consultorio seleccionado no es válido") }
        if (doctores.contarCedula(d.cedula.trim(), idExistente ?: 0) > 0) {
            return Resultado.Error("Ya existe un doctor con esa cédula")
        }

        return try {
            if (idExistente == null) {
                val sal = Seguridad.generarSal()
                Resultado.Ok(
                    doctores.insertar(
                        DoctorEntity(
                            nombres = d.nombres.trim(), apellidoPaterno = d.apPaterno.trim(),
                            apellidoMaterno = d.apMaterno.trim().ifEmpty { null }, cedula = d.cedula.trim(),
                            curp = d.curp.trim().uppercase().ifEmpty { null },
                            celular = d.celular.trim().ifEmpty { null }, email = d.email.trim().lowercase().ifEmpty { null },
                            consultorioId = d.consultorioId, passwordHash = hash(d.password, sal), salt = sal,
                            validado = validado
                        )
                    )
                )
            } else {
                val actual = doctores.porId(idExistente) ?: return Resultado.Error("Doctor no encontrado")
                val sal = if (d.password.isNotEmpty()) Seguridad.generarSal() else actual.salt
                val hashNuevo = if (d.password.isNotEmpty()) hash(d.password, sal) else actual.passwordHash
                doctores.actualizar(
                    actual.copy(
                        nombres = d.nombres.trim(), apellidoPaterno = d.apPaterno.trim(),
                        apellidoMaterno = d.apMaterno.trim().ifEmpty { null }, cedula = d.cedula.trim(),
                        curp = d.curp.trim().uppercase().ifEmpty { null },
                        celular = d.celular.trim().ifEmpty { null }, email = d.email.trim().lowercase().ifEmpty { null },
                        consultorioId = d.consultorioId, passwordHash = hashNuevo, salt = sal
                    )
                )
                Resultado.Ok(idExistente)
            }
        } catch (e: SQLiteConstraintException) {
            Resultado.Error("Ya existe un doctor con esa cédula")
        }
    }

    suspend fun validarDoctor(id: Long): Resultado<Unit> {
        val d = doctores.porId(id) ?: return Resultado.Error("Doctor no encontrado")
        if (d.consultorioId == null) return Resultado.Error("Asigna un consultorio al doctor (Editar) antes de validarlo")
        doctores.validar(id)
        return Resultado.Ok(Unit)
    }

    suspend fun darDeBajaDoctor(id: Long): Resultado<Unit> {
        val d = doctores.porId(id) ?: return Resultado.Error("Doctor no encontrado")
        if (citas.contarActivasDeDoctor(id) > 0) {
            return Resultado.Error("No se puede dar de baja: tiene citas programadas. Cancélalas o reprográmalas primero")
        }
        doctores.eliminar(d)
        return Resultado.Ok(Unit)
    }

    // ---------- Consultorios ----------
    suspend fun guardarConsultorio(idExistente: Long?, nombre: String, piso: String, horario: String, activo: Boolean): Resultado<Unit> {
        val n = nombre.trim()
        if (n.isEmpty()) return Resultado.Error("El nombre del consultorio es obligatorio")
        if (consultorios.contarNombre(n, idExistente ?: 0) > 0) return Resultado.Error("Ya existe un consultorio con ese nombre")
        val c = ConsultorioEntity(
            id = idExistente ?: 0, nombre = n, piso = piso.trim().ifEmpty { null },
            horario = horario.trim().ifEmpty { null }, activo = activo
        )
        if (idExistente == null) consultorios.insertar(c) else consultorios.actualizar(c)
        return Resultado.Ok(Unit)
    }

    suspend fun eliminarConsultorio(id: Long): Resultado<Unit> {
        val c = consultorios.porId(id) ?: return Resultado.Error("Consultorio no encontrado")
        if (doctores.contarPorConsultorio(id) > 0) {
            return Resultado.Error("No se puede eliminar: hay doctores vinculados a este consultorio")
        }
        consultorios.eliminar(c)
        return Resultado.Ok(Unit)
    }
}

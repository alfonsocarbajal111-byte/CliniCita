package com.ipn.upiicsa.clinicita.ui

import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.nombreCompleto
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.ConsultorioEntity
import com.ipn.upiicsa.clinicita.data.DatosDoctor
import com.ipn.upiicsa.clinicita.data.DoctorEntity
import com.ipn.upiicsa.clinicita.data.Estado
import com.ipn.upiicsa.clinicita.data.PacienteEntity
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.util.Formato
import com.ipn.upiicsa.clinicita.viewmodel.AdminViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Panel de administración: citas, médicos (validación y asignación), consultorios y pacientes. */
class AdminActivity : BaseActivity() {

    private val vm: AdminViewModel by viewModels()
    private lateinit var lista: LinearLayout
    private var job: Job? = null
    private var busqueda: TextInputEditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Administración", "Gestión de CliniCita")

        val fila1 = fila(contenido)
        botonMini("Citas", true, fila1) { abrir(AdminViewModel.SECCION_CITAS) }
        botonMini("Médicos", false, fila1) { abrir(AdminViewModel.SECCION_DOCTORES) }
        val fila2 = fila(contenido)
        botonMini("Consultorios", false, fila2) { abrir(AdminViewModel.SECCION_CONSULTORIOS) }
        botonMini("Pacientes", false, fila2) { abrir(AdminViewModel.SECCION_PACIENTES) }

        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenido.addView(lista)
        boton("Cerrar sesión", relleno = false) {
            confirmar("Cerrar sesión", "¿Deseas salir?", "Salir") { cerrarSesion() }
        }

        lifecycleScope.launch {
            val sesion = appVm.sesion.first()
            if (sesion == null || sesion.rol != Rol.ADMIN) {
                cerrarSesion()
                return@launch
            }
            abrir(vm.seccion) // al rotar se vuelve a abrir la misma sección
        }
        observar(vm.mensajes) { mensaje(it) }
    }

    private fun abrir(seccion: Int) {
        vm.seccion = seccion
        when (seccion) {
            AdminViewModel.SECCION_DOCTORES -> mostrarDoctores()
            AdminViewModel.SECCION_CONSULTORIOS -> mostrarConsultorios()
            AdminViewModel.SECCION_PACIENTES -> mostrarPacientes()
            else -> mostrarCitas()
        }
    }

    private fun nuevaSeccion(): Boolean {
        job?.cancel()
        lista.removeAllViews()
        busqueda = null
        return true
    }

    private fun coincide(texto: String, vararg campos: String): Boolean =
        texto.isEmpty() || campos.any { it.contains(texto, ignoreCase = true) }

    // =============== CITAS ===============
    private fun mostrarCitas() {
        nuevaSeccion()
        val cuadro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val etBuscar = campo("Buscar por folio, NSS, paciente o doctor", padre = lista)
        lista.addView(cuadro)
        busqueda = etBuscar
        job = lifecycleScope.launch {
            vm.todasLasCitas().collect { todas ->
                cuadro.removeAllViews()
                val activas = todas.count { Estado.esActiva(it.estado) }
                subtitulo("${todas.size} citas · $activas activas")
                val filtro = etBuscar.valor
                todas.filter { coincide(filtro, it.folio, it.pacienteNss, it.pacienteNombre, it.doctorNombre) }
                    .forEach { pintarCita(cuadro, it) }
            }
        }
        etBuscar.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { mostrarCitasFiltradas() }
        })
    }

    private fun mostrarCitasFiltradas() {
        // Reinicia la colección para aplicar el texto de búsqueda actual
        val texto = busqueda?.valor ?: return
        val cuadro = lista.getChildAt(lista.childCount - 1) as? LinearLayout ?: return
        job?.cancel()
        job = lifecycleScope.launch {
            vm.todasLasCitas().collect { todas ->
                cuadro.removeAllViews()
                todas.filter { coincide(texto, it.folio, it.pacienteNss, it.pacienteNombre, it.doctorNombre) }
                    .forEach { pintarCita(cuadro, it) }
            }
        }
    }

    private fun pintarCita(padre: LinearLayout, c: CitaEntity) {
        tarjeta(padre) { t ->
            texto("${Formato.estado(c.estado).uppercase()} · ${c.folio}", 12f, true,
                when (c.estado) {
                    Estado.COMPLETADA -> R.color.exito
                    Estado.CANCELADA -> R.color.error
                    Estado.REPROGRAMADA -> R.color.aviso
                    else -> R.color.primary_dark
                }, t)
            texto("${Formato.fechaCorta(c.fecha)} · ${c.hora} hrs", 18f, true, R.color.texto, t)
            texto("Paciente: ${c.pacienteNombre} (NSS ${c.pacienteNss})", 13f, false, R.color.texto_suave, t)
            texto("Doctor: ${c.doctorNombre} · ${c.consultorio}", 13f, false, R.color.texto_suave, t)
            insigniaSync(c.sincronizado, t)
            if (Estado.esActiva(c.estado)) {
                val acciones = fila(t)
                botonMini("Cancelar cita", padre = acciones) {
                    confirmar("Cancelar cita", "¿Cancelar la cita ${c.folio}?", "Sí, cancelar") {
                        lifecycleScope.launch {
                            when (val r = vm.cancelarCita(c.id)) {
                                is Resultado.Ok -> mensaje("Cita cancelada")
                                is Resultado.Error -> mensaje(r.mensaje)
                            }
                        }
                    }
                }
            }
        }
    }

    // =============== MÉDICOS ===============
    private fun mostrarDoctores() {
        nuevaSeccion()
        boton("Nuevo médico", padre = lista) { formularioDoctor(null) }
        val cuadro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lista.addView(cuadro)
        job = lifecycleScope.launch {
            vm.todosLosDoctores().collect { docs ->
                val consultorios = vm.todosLosConsultorios().first().associateBy { it.id }
                cuadro.removeAllViews()
                val pendientes = docs.count { !it.validado }
                subtitulo("${docs.size} médicos · $pendientes pendientes de validar")
                docs.forEach { pintarDoctor(cuadro, it, consultorios[d_cid(it)]?.nombre) }
            }
        }
    }

    private fun d_cid(d: DoctorEntity): Long = d.consultorioId ?: -1L

    private fun pintarDoctor(padre: LinearLayout, d: DoctorEntity, consultorioNombre: String?) {
        run {
            tarjeta(padre) { t ->
                texto(if (d.validado) "VALIDADO" else "PENDIENTE DE VALIDAR", 12f, true,
                    if (d.validado) R.color.exito else R.color.aviso, t)
                texto("Dr(a). ${d.nombreCompleto}", 17f, true, R.color.texto, t)
                texto("Cédula ${d.cedula} · ${consultorioNombre ?: "Sin consultorio"}", 13f, false, R.color.texto_suave, t)
                val acciones = fila(t)
                if (!d.validado) {
                    botonMini("Validar", true, acciones) {
                        lifecycleScope.launch {
                            when (val r = vm.validarDoctor(d.id)) {
                                is Resultado.Ok -> mensaje("Médico validado")
                                is Resultado.Error -> mensaje(r.mensaje)
                            }
                        }
                    }
                }
                botonMini("Editar", padre = acciones) { formularioDoctor(d) }
                botonMini("Dar de baja", padre = acciones) {
                    confirmar("Dar de baja", "¿Eliminar a ${d.nombreCompleto}?", "Eliminar") {
                        lifecycleScope.launch {
                            when (val r = vm.darDeBajaDoctor(d.id)) {
                                is Resultado.Ok -> mensaje("Médico eliminado")
                                is Resultado.Error -> mensaje(r.mensaje)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun formularioDoctor(d: DoctorEntity?) {
        lifecycleScope.launch {
            val consultorios = vm.consultoriosActivos()
            lateinit var etNombres: TextInputEditText
            lateinit var etAp: TextInputEditText
            lateinit var etAm: TextInputEditText
            lateinit var etCedula: TextInputEditText
            lateinit var etCurp: TextInputEditText
            lateinit var etCel: TextInputEditText
            lateinit var etEmail: TextInputEditText
            lateinit var etPass: TextInputEditText
            lateinit var spConsultorio: android.widget.Spinner

            dialogoForm(
                titulo = if (d == null) "Nuevo médico" else "Editar médico",
                construir = { c ->
                    etNombres = campo("Nombre(s)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 60, c, texto = d?.nombres ?: "")
                    etAp = campo("Apellido paterno", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 40, c, texto = d?.apellidoPaterno ?: "")
                    etAm = campo("Apellido materno (opcional)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 40, c, texto = d?.apellidoMaterno ?: "")
                    etCedula = campo("Cédula profesional", InputType.TYPE_CLASS_TEXT, 10, c, texto = d?.cedula ?: "")
                    etCurp = campo("CURP (opcional)", InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, 18, c, texto = d?.curp ?: "")
                    etCel = campo("Celular (opcional)", InputType.TYPE_CLASS_NUMBER, 10, c, texto = d?.celular ?: "")
                    etEmail = campo("Correo (opcional)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 80, c, texto = d?.email ?: "")
                    etPass = campo(if (d == null) "Contraseña" else "Nueva contraseña (vacío = no cambiar)", padre = c, password = true)
                    etiqueta("CONSULTORIO", c)
                    spConsultorio = spinner(listOf("Sin consultorio") + consultorios.map { it.nombre }, c)
                    val actual = consultorios.indexOfFirst { it.id == d?.consultorioId }
                    if (actual >= 0) spConsultorio.setSelection(actual + 1)
                },
                guardar = {
                    val pos = spConsultorio.selectedItemPosition
                    val datos = DatosDoctor(
                        nombres = etNombres.valor, apPaterno = etAp.valor, apMaterno = etAm.valor,
                        cedula = etCedula.valor, curp = etCurp.valor, celular = etCel.valor, email = etEmail.valor,
                        password = etPass.text?.toString().orEmpty(),
                        consultorioId = if (pos > 0) consultorios[pos - 1].id else null
                    )
                    // Un médico nuevo creado por el administrador nace validado; uno existente conserva su estado.
                    when (val r = vm.guardarDoctor(d?.id, datos, d?.validado ?: true)) {
                        is Resultado.Ok -> {
                            mensaje("Médico guardado")
                            null
                        }
                        is Resultado.Error -> r.mensaje
                    }
                }
            )
        }
    }

    // =============== CONSULTORIOS ===============
    private fun mostrarConsultorios() {
        nuevaSeccion()
        boton("Nuevo consultorio", padre = lista) { formularioConsultorio(null) }
        val cuadro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lista.addView(cuadro)
        job = lifecycleScope.launch {
            vm.todosLosConsultorios().collect { cons ->
                cuadro.removeAllViews()
                subtitulo("${cons.size} consultorios")
                cons.forEach { pintarConsultorio(cuadro, it) }
            }
        }
    }

    private fun pintarConsultorio(padre: LinearLayout, c: ConsultorioEntity) {
        tarjeta(padre) { t ->
            texto(if (c.activo) "ACTIVO" else "INACTIVO", 12f, true, if (c.activo) R.color.exito else R.color.error, t)
            texto(c.nombre, 17f, true, R.color.texto, t)
            texto("${c.piso ?: "—"} · ${c.horario ?: "—"}", 13f, false, R.color.texto_suave, t)
            val acciones = fila(t)
            botonMini("Editar", padre = acciones) { formularioConsultorio(c) }
            botonMini("Eliminar", padre = acciones) {
                confirmar("Eliminar consultorio", "¿Eliminar ${c.nombre}?", "Eliminar") {
                    lifecycleScope.launch {
                        when (val r = vm.eliminarConsultorio(c.id)) {
                            is Resultado.Ok -> mensaje("Consultorio eliminado")
                            is Resultado.Error -> mensaje(r.mensaje)
                        }
                    }
                }
            }
        }
    }

    private fun formularioConsultorio(c: ConsultorioEntity?) {
        lateinit var etNombre: TextInputEditText
        lateinit var etPiso: TextInputEditText
        lateinit var etHorario: TextInputEditText
        lateinit var spEstado: android.widget.Spinner
        dialogoForm(
            titulo = if (c == null) "Nuevo consultorio" else "Editar consultorio",
            construir = { cuerpo ->
                etNombre = campo("Nombre", InputType.TYPE_CLASS_TEXT, 40, cuerpo, texto = c?.nombre ?: "")
                etPiso = campo("Piso / ubicación", InputType.TYPE_CLASS_TEXT, 40, cuerpo, texto = c?.piso ?: "")
                etHorario = campo("Horario", InputType.TYPE_CLASS_TEXT, 40, cuerpo, texto = c?.horario ?: "09:00 - 14:00")
                spEstado = spinner(listOf("Activo", "Inactivo"), cuerpo)
                if (c != null && !c.activo) spEstado.setSelection(1)
            },
            guardar = {
                when (val r = vm.guardarConsultorio(c?.id, etNombre.valor, etPiso.valor, etHorario.valor, spEstado.selectedItemPosition == 0)) {
                    is Resultado.Ok -> {
                        mensaje("Consultorio guardado")
                        null
                    }
                    is Resultado.Error -> r.mensaje
                }
            }
        )
    }

    // =============== PACIENTES ===============
    private fun mostrarPacientes() {
        nuevaSeccion()
        val cuadro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lista.addView(cuadro)
        job = lifecycleScope.launch {
            vm.todosLosPacientes().collect { pacs ->
                cuadro.removeAllViews()
                subtitulo("${pacs.size} pacientes registrados")
                pacs.forEach { pintarPaciente(cuadro, it) }
            }
        }
    }

    private fun pintarPaciente(padre: LinearLayout, p: PacienteEntity) {
        tarjeta(padre) { t ->
            texto(p.nombreCompleto, 17f, true, R.color.texto, t)
            texto("NSS ${p.nss} · CURP ${p.curp}", 13f, false, R.color.texto_suave, t)
            texto("${p.celular} · ${p.email}", 13f, false, R.color.texto_suave, t)
            insigniaSync(p.sincronizado, t)
        }
    }
}

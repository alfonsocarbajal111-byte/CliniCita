package com.ipn.upiicsa.clinicita.ui

import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Estado
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.util.Formato
import com.ipn.upiicsa.clinicita.util.Horarios
import com.ipn.upiicsa.clinicita.util.Ubicacion
import com.ipn.upiicsa.clinicita.viewmodel.DoctorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DoctorActivity : BaseActivity() {

    private val vm: DoctorViewModel by viewModels()
    private lateinit var lista: LinearLayout
    private val botonesFiltro = mutableListOf<MaterialButton>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Agenda médica", "Cargando...")

        val filtros = fila(contenido)
        botonesFiltro += botonMini("Hoy", false, filtros) { vm.cambiarFiltro(DoctorViewModel.FILTRO_HOY) }
        botonesFiltro += botonMini("Próximas", false, filtros) { vm.cambiarFiltro(DoctorViewModel.FILTRO_PROXIMAS) }
        botonesFiltro += botonMini("Concluidas", false, filtros) { vm.cambiarFiltro(DoctorViewModel.FILTRO_CONCLUIDAS) }

        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenido.addView(lista)
        boton("Cerrar sesión", relleno = false) {
            confirmar("Cerrar sesión", "¿Deseas salir de tu cuenta?", "Salir") { cerrarSesion() }
        }

        lifecycleScope.launch {
            val sesion = appVm.sesion.first()
            if (sesion == null || sesion.rol != Rol.DOCTOR) cerrarSesion()
        }

        observar(vm.encabezado) { it?.let { texto -> subtitulo(texto) } }
        observar(vm.filtro) { f ->
            // Resalta el filtro activo
            botonesFiltro.forEachIndexed { i, b ->
                b.alpha = if (i == f) 1f else 0.55f
                b.strokeWidth = if (i == f) dp(2) else dp(1)
            }
        }
        observar(vm.citasVisibles) { citas -> citas?.let { pintar(it) } }
        observar(vm.mensajes) { mensaje(it) }
    }

    private fun pintar(visibles: List<CitaEntity>) {
        lista.removeAllViews()
        if (visibles.isEmpty()) {
            texto("No hay citas en esta vista.", 15f, false, R.color.texto_suave, lista, top = 20)
        }
        visibles.forEach { c ->
            tarjeta(lista) { t ->
                texto("${Formato.fechaCorta(c.fecha)} · ${c.hora} hrs", 19f, true, R.color.primary_dark, t)
                texto(c.pacienteNombre, 16f, true, R.color.texto, t)
                texto("NSS ${c.pacienteNss} · Folio ${c.folio}", 13f, false, R.color.texto_suave, t)
                if (c.llegadaEn != null) {
                    val hora = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(c.llegadaEn))
                    val distancia = if (c.llegadaLat != null && c.llegadaLng != null) {
                        " · a ${Ubicacion.texto(Ubicacion.distanciaAClinica(c.llegadaLat, c.llegadaLng))} de la clínica"
                    } else ""
                    texto("📍 El paciente llegó a las $hora$distancia", 13f, true, R.color.exito, t)
                }
                insigniaSync(c.sincronizado, t)
                if (c.estado == Estado.COMPLETADA) {
                    etiqueta("DIAGNÓSTICO", t)
                    texto(c.diagnostico ?: "—", 14f, false, R.color.texto, t, top = 2)
                    etiqueta("RECETA", t)
                    texto(c.receta ?: "—", 14f, false, R.color.texto, t, top = 2)
                    texto("Expediente cerrado: no se puede modificar.", 12f, false, R.color.exito, t, top = 8)
                } else if (Horarios.esHoy(c.fecha)) {
                    boton("Atender paciente", padre = t) { atender(c) }
                } else {
                    texto("Podrás atenderlo el día de la cita.", 12f, false, R.color.texto_suave, t, top = 8)
                }
            }
        }
    }

    private fun atender(c: CitaEntity) {
        lifecycleScope.launch {
            val previas = vm.historial(c.pacienteId)
            lateinit var etDx: TextInputEditText
            lateinit var etRx: TextInputEditText

            dialogoForm(
                titulo = "Consulta · ${c.pacienteNombre}",
                textoGuardar = "Concluir consulta",
                construir = { cuerpo ->
                    if (previas.isEmpty()) {
                        texto("Primera consulta registrada en CliniCita.", 13f, false, R.color.texto_suave, cuerpo)
                    } else {
                        etiqueta("CONSULTAS PREVIAS (${previas.size})", cuerpo)
                        previas.take(3).forEach { p ->
                            texto(
                                "${Formato.fechaCorta(p.fecha)} · ${p.doctorNombre}\nDx: ${p.diagnostico ?: "—"}",
                                13f, false, R.color.texto, cuerpo, top = 4
                            )
                        }
                    }
                    etDx = campo("Diagnóstico", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 500, cuerpo)
                    etRx = campo("Receta / indicaciones", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 800, cuerpo)
                    texto("Al concluir, el expediente de esta consulta ya no podrá modificarse.", 12f, true, R.color.aviso, cuerpo, top = 10)
                },
                guardar = { vm.concluir(c, etDx.valor, etRx.valor) }
            )
        }
    }
}

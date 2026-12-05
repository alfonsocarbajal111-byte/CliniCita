package com.ipn.upiicsa.clinicita.ui

import android.os.Bundle
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.viewModels
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.nombreCompleto
import com.ipn.upiicsa.clinicita.util.Formato
import com.ipn.upiicsa.clinicita.viewmodel.AgendarViewModel

/** Vista de "Agendar cita": todo el estado (médico, fecha, horario) lo guarda AgendarViewModel. */
class AgendarCitaActivity : BaseActivity() {

    private val vm: AgendarViewModel by viewModels()

    private lateinit var spDoctor: Spinner
    private lateinit var spHora: Spinner
    private lateinit var btnFecha: MaterialButton
    private lateinit var tvConsultorio: TextView
    private lateinit var tvIntervalo: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Agendar cita", "Elige médico, fecha y horario.", mostrarVolver = true)

        tarjeta { t ->
            etiqueta("MÉDICO", t)
            spDoctor = spinner(listOf("Cargando..."), t)
            tvConsultorio = texto("", 13f, false, R.color.texto_suave, t)

            etiqueta("FECHA (desde 2 días después de hoy)", t)
            btnFecha = boton("Seleccionar fecha", relleno = false, padre = t) {
                elegirFecha { fecha -> vm.seleccionarFecha(fecha) }
            }

            etiqueta("HORARIO", t)
            spHora = spinner(listOf("Selecciona médico y fecha"), t)
            tvIntervalo = texto("", 13f, false, R.color.texto_suave, t)

            boton("Confirmar cita", padre = t) { vm.confirmar() }
            texto(
                "Sin internet también puedes agendar: la cita se guarda en tu teléfono y se sube a la nube al reconectar.",
                12f, false, R.color.texto_suave, t, top = 10
            )
        }

        spDoctor.alSeleccionar { pos ->
            vm.seleccionarDoctor(pos)
            tvConsultorio.text = vm.doctorSeleccionado()?.let { "Consultorio: ${it.consultorio.nombre}" } ?: ""
        }
        spHora.alSeleccionar { pos -> vm.seleccionarHora(pos) }

        observar(vm.doctores) { doctores ->
            when {
                doctores == null -> spDoctor.setOpciones(listOf("Cargando..."))
                doctores.isEmpty() -> spDoctor.setOpciones(listOf("No hay médicos disponibles por ahora"))
                else -> {
                    spDoctor.setOpciones(listOf("Selecciona un médico") + doctores.map { "Dr(a). ${it.doctor.nombreCompleto}" })
                    spDoctor.setSelection(vm.posDoctor.coerceIn(0, doctores.size)) // restaura la selección después de rotar
                }
            }
        }
        observar(vm.fecha) { fecha ->
            btnFecha.text = fecha?.let { Formato.fechaCorta(it) } ?: "Seleccionar fecha"
        }
        observar(vm.horas) { horas ->
            when {
                horas == null -> spHora.setOpciones(listOf("Selecciona médico y fecha"))
                horas.isEmpty() -> spHora.setOpciones(listOf("Sin horarios disponibles"))
                else -> {
                    spHora.setOpciones(listOf("Selecciona un horario") + horas.map { "$it hrs" })
                    spHora.setSelection(vm.posHora.coerceIn(0, horas.size))
                }
            }
        }
        observar(vm.intervalo) { intervalo ->
            tvIntervalo.text = when (intervalo) {
                null -> ""
                15 -> "Paciente recurrente: consultas de 15 minutos"
                else -> "Primera consulta: consultas de 30 minutos"
            }
        }
        observar(vm.mensajes) { mensaje(it) }
        observar(vm.agendada) { mostrarComprobante(it) }
    }

    private fun mostrarComprobante(cita: CitaEntity) {
        MaterialAlertDialogBuilder(this)
            .setTitle("¡Cita agendada!")
            .setMessage(Formato.comprobante(cita))
            .setCancelable(false)
            .setPositiveButton("Compartir comprobante") { _, _ ->
                compartir("Comprobante de cita", Formato.comprobante(cita))
                finish()
            }
            .setNegativeButton("Cerrar") { _, _ -> finish() }
            .show()
    }
}

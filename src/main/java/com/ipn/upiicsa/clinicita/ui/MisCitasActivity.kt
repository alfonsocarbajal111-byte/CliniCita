package com.ipn.upiicsa.clinicita.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Estado
import com.ipn.upiicsa.clinicita.util.Formato
import com.ipn.upiicsa.clinicita.util.Horarios
import com.ipn.upiicsa.clinicita.util.Notificaciones
import com.ipn.upiicsa.clinicita.util.Ubicacion
import com.ipn.upiicsa.clinicita.viewmodel.MisCitasViewModel
import com.ipn.upiicsa.clinicita.viewmodel.ResultadoLlegada
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Modo "citas": todas las citas con sus acciones. Modo "historial": consultas concluidas con diagnóstico y receta. */
class MisCitasActivity : BaseActivity() {

    companion object {
        const val EXTRA_MODO = "EXTRA_MODO"
        const val MODO_CITAS = "citas"
        const val MODO_HISTORIAL = "historial"
    }

    private val vm: MisCitasViewModel by viewModels()
    private lateinit var lista: LinearLayout
    private var historial = false

    /** Permiso de ubicación para el check-in (se acepta precisa o aproximada). */
    private val pedirUbicacion =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { resultado ->
            val citaId = vm.citaLlegadaPendiente
            if (resultado.values.any { it }) {
                if (citaId != 0L) leerGps(citaId)
            } else {
                permisoDenegado(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    "Permiso de ubicación",
                    "CliniCita usa tu ubicación solo para confirmar que llegaste a la clínica el día de tu cita. " +
                        "No se rastrea tu ubicación en ningún otro momento."
                ) { solicitarUbicacion() }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        historial = intent.getStringExtra(EXTRA_MODO) == MODO_HISTORIAL
        construir(
            if (historial) "Historial médico" else "Mis citas",
            if (historial) "Tus consultas concluidas"
            else "El día de tu cita, registra tu llegada con GPS. Mantén presionada una cita para probar un recordatorio.",
            mostrarVolver = true
        )
        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenido.addView(lista)

        observar(vm.citas) { citas ->
            if (citas == null) return@observar
            lista.removeAllViews()
            val visibles = if (historial) citas.filter { it.estado == Estado.COMPLETADA } else citas
            if (visibles.isEmpty()) {
                texto(
                    if (historial) "Aún no tienes consultas concluidas." else "Aún no tienes citas.",
                    15f, false, R.color.texto_suave, lista, top = 20
                )
            }
            visibles.forEach { if (historial) pintarHistorial(it) else pintarCita(it) }
        }
        observar(vm.buscandoUbicacion) { buscando ->
            if (buscando) subtitulo("Obteniendo tu ubicación con GPS...")
            else if (!historial) subtitulo("El día de tu cita, registra tu llegada con GPS.")
        }
        observar(vm.mensajes) { mensaje(it) }
        observar(vm.llegada) { mostrarResultadoLlegada(it) }
    }

    private fun colorEstado(estado: String): Int = when (estado) {
        Estado.COMPLETADA -> R.color.exito
        Estado.CANCELADA -> R.color.error
        Estado.REPROGRAMADA -> R.color.aviso
        else -> R.color.primary_dark
    }

    private fun pintarCita(c: CitaEntity) {
        val interior = tarjeta(lista) { t ->
            texto(Formato.estado(c.estado).uppercase(), 12f, true, colorEstado(c.estado), t)
            texto("${Formato.fechaCorta(c.fecha)} · ${c.hora} hrs", 20f, true, R.color.texto, t)
            texto(c.doctorNombre, 15f, true, R.color.texto, t)
            texto("${c.consultorio} · Folio ${c.folio}", 13f, false, R.color.texto_suave, t)
            if (c.llegadaEn != null && c.llegadaLat != null && c.llegadaLng != null) {
                val hora = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(c.llegadaEn))
                texto(
                    "📍 Llegada registrada a las $hora · ${Ubicacion.coordenadas(c.llegadaLat, c.llegadaLng)}",
                    12f, true, R.color.exito, t
                )
            }
            insigniaSync(c.sincronizado, t)

            val acciones = fila(t)
            botonMini("Comprobante", padre = acciones) { compartir("Comprobante de cita", Formato.comprobante(c)) }
            if (Estado.esActiva(c.estado)) {
                botonMini("Reprogramar", padre = acciones) { reprogramar(c) }
                botonMini("Cancelar", padre = acciones) { cancelar(c) }
                if (Horarios.esHoy(c.fecha) && c.llegadaEn == null) {
                    boton("📍 Registrar mi llegada (GPS)", padre = t) {
                        vm.citaLlegadaPendiente = c.id
                        solicitarUbicacion()
                    }
                }
            }
        }
        // Prueba para la demostración: dispara un recordatorio a los 10 segundos (con la app abierta)
        (interior.parent as? android.view.View)?.setOnLongClickListener {
            mensaje("Recordatorio de prueba en 10 segundos...")
            Handler(Looper.getMainLooper()).postDelayed({
                Notificaciones.mostrar(
                    applicationContext, (c.id * 10).toInt() + 9, "Recordatorio de cita",
                    "Tu cita con ${c.doctorNombre} es el ${Formato.fechaCorta(c.fecha)} a las ${c.hora} hrs. Folio ${c.folio}"
                )
            }, 10_000L)
            true
        }
    }

    // ---------- GPS ----------
    private fun solicitarUbicacion() {
        if (Ubicacion.tienePermiso(this)) {
            leerGps(vm.citaLlegadaPendiente)
        } else {
            pedirUbicacion.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    private fun leerGps(citaId: Long) {
        if (citaId == 0L) return
        if (!Ubicacion.ubicacionActivada(this)) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Ubicación desactivada")
                .setMessage("Activa la ubicación (GPS) del teléfono para registrar tu llegada. Funciona incluso en Modo Avión.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Activar") { _, _ -> startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                .show()
            return
        }
        vm.registrarLlegada(citaId)
    }

    private fun mostrarResultadoLlegada(r: ResultadoLlegada) {
        val precision = r.precision?.let { " (±$it m)" } ?: ""
        MaterialAlertDialogBuilder(this)
            .setTitle(if (r.exito) "✓ Llegada registrada" else "No se registró la llegada")
            .setMessage(
                "Tu ubicación: ${r.coordenadas}$precision\n" +
                    "Distancia a la clínica: ${r.distancia}\n\n${r.mensaje}"
            )
            .setPositiveButton("Aceptar", null)
            .show()
    }

    // ---------- Historial ----------
    private fun pintarHistorial(c: CitaEntity) {
        tarjeta(lista) { t ->
            texto("${Formato.fechaCorta(c.fecha)} · ${c.hora} hrs", 18f, true, R.color.primary_dark, t)
            texto("${c.doctorNombre} · ${c.consultorio}", 13f, false, R.color.texto_suave, t)
            etiqueta("DIAGNÓSTICO", t)
            texto(c.diagnostico ?: "—", 15f, false, R.color.texto, t, top = 2)
            etiqueta("RECETA / INDICACIONES", t)
            texto(c.receta ?: "—", 15f, false, R.color.texto, t, top = 2)
            val acciones = fila(t)
            botonMini("Compartir receta", padre = acciones) {
                compartir(
                    "Receta médica",
                    "CliniCita · Folio ${c.folio}\nFecha: ${Formato.fechaCorta(c.fecha)}\n" +
                        "Doctor: ${c.doctorNombre}\nDiagnóstico: ${c.diagnostico}\nReceta: ${c.receta}"
                )
            }
        }
    }

    private fun cancelar(c: CitaEntity) {
        confirmar(
            "Cancelar cita",
            "Solo se puede cancelar con al menos ${Horarios.HORAS_MINIMAS_CANCELACION} horas de anticipación.\n\n" +
                "¿Cancelar la cita del ${Formato.fechaCorta(c.fecha)} a las ${c.hora}?",
            "Sí, cancelar"
        ) { vm.cancelar(c) }
    }

    private fun reprogramar(c: CitaEntity) {
        var fechaNueva: String? = null
        var horas: List<String> = emptyList()
        lateinit var btnFecha: MaterialButton
        lateinit var spHora: Spinner

        fun cargarHoras() {
            val fecha = fechaNueva ?: return
            lifecycleScope.launch {
                horas = vm.horasDisponibles(c.doctorId, fecha)
                spHora.setOpciones(
                    if (horas.isEmpty()) listOf("Sin horarios disponibles")
                    else listOf("Selecciona un horario") + horas.map { "$it hrs" }
                )
            }
        }

        dialogoForm(
            titulo = "Reprogramar cita",
            textoGuardar = "Reprogramar",
            construir = { cuerpo ->
                texto("Con ${c.doctorNombre}", 14f, true, R.color.texto, cuerpo)
                btnFecha = boton("Seleccionar nueva fecha", relleno = false, padre = cuerpo) {
                    elegirFecha { f ->
                        fechaNueva = f
                        btnFecha.text = Formato.fechaCorta(f)
                        cargarHoras()
                    }
                }
                spHora = spinner(listOf("Selecciona una fecha"), cuerpo)
            },
            guardar = {
                val fecha = fechaNueva
                val pos = spHora.selectedItemPosition
                if (fecha == null || horas.isEmpty() || pos <= 0) {
                    "Selecciona la nueva fecha y horario"
                } else {
                    vm.reprogramar(c, fecha, horas[pos - 1])
                }
            }
        )
    }
}

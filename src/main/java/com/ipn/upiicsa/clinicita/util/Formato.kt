package com.ipn.upiicsa.clinicita.util

import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Estado
import java.time.LocalDate

object Formato {
    /** 2026-11-12 -> 12/11/2026 */
    fun fechaCorta(fecha: String): String {
        val f = LocalDate.parse(fecha)
        return "%02d/%02d/%d".format(f.dayOfMonth, f.monthValue, f.year)
    }

    fun estado(estado: String): String = when (estado) {
        Estado.PROGRAMADA -> "Programada"
        Estado.REPROGRAMADA -> "Reprogramada"
        Estado.COMPLETADA -> "Completada"
        Estado.CANCELADA -> "Cancelada"
        else -> estado
    }

    fun comprobante(c: CitaEntity): String = """
        ========================================
                COMPROBANTE DE CITA MÉDICA
        ========================================
        FOLIO:  ${c.folio}
        FECHA:  ${fechaCorta(c.fecha)}
        HORA:   ${c.hora} hrs
        ESTADO: ${estado(c.estado).uppercase()}
        ----------------------------------------
        PACIENTE: ${c.pacienteNombre}
        NSS:      ${c.pacienteNss}
        DOCTOR:   ${c.doctorNombre}
        LUGAR:    ${c.consultorio}
        ========================================
        Por favor llegue 15 minutos antes.
    """.trimIndent()
}

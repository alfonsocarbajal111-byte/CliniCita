package com.ipn.upiicsa.clinicita.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Reglas de agenda: franjas de 09:00 a 14:00, 2 días de anticipación mínima y 4 h para cancelar. */
object Horarios {
    const val DIAS_MINIMOS = 2L
    const val HORAS_MINIMAS_CANCELACION = 4L

    private val FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm")

    fun franjas(intervaloMin: Int): List<String> {
        val lista = mutableListOf<String>()
        var t = LocalTime.of(9, 0)
        val fin = LocalTime.of(14, 0)
        while (t.isBefore(fin)) {
            lista.add(t.format(FORMATO_HORA))
            t = t.plusMinutes(intervaloMin.toLong())
        }
        return lista
    }

    fun fechaMinima(hoy: LocalDate = LocalDate.now()): LocalDate = hoy.plusDays(DIAS_MINIMOS)

    fun fechaHora(fecha: String, hora: String): LocalDateTime =
        LocalDateTime.of(LocalDate.parse(fecha), LocalTime.parse(hora))

    /** Cancelar o reprogramar solo se permite con al menos 4 horas de anticipación. */
    fun puedeModificar(fecha: String, hora: String, ahora: LocalDateTime = LocalDateTime.now()): Boolean =
        !fechaHora(fecha, hora).isBefore(ahora.plusHours(HORAS_MINIMAS_CANCELACION))

    fun esHoy(fecha: String, hoy: LocalDate = LocalDate.now()): Boolean = LocalDate.parse(fecha) == hoy
}

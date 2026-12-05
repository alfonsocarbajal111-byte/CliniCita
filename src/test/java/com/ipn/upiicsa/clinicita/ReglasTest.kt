package com.ipn.upiicsa.clinicita

import com.ipn.upiicsa.clinicita.util.Horarios
import com.ipn.upiicsa.clinicita.util.Seguridad
import com.ipn.upiicsa.clinicita.util.Ubicacion
import com.ipn.upiicsa.clinicita.util.Validaciones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ReglasTest {

    @Test
    fun franjas_de30y15Minutos() {
        val f30 = Horarios.franjas(30)
        assertEquals(10, f30.size)
        assertEquals("09:00", f30.first())
        assertEquals("13:30", f30.last())
        assertEquals(20, Horarios.franjas(15).size)
    }

    @Test
    fun fechaMinima_esDosDiasDespues() {
        assertEquals(LocalDate.of(2026, 11, 8), Horarios.fechaMinima(LocalDate.of(2026, 11, 6)))
    }

    @Test
    fun cancelacion_requiereCuatroHoras() {
        val ahora = LocalDateTime.of(2026, 11, 10, 10, 0)
        assertTrue(Horarios.puedeModificar("2026-11-10", "14:00", ahora))
        assertFalse(Horarios.puedeModificar("2026-11-10", "13:59", ahora))
        assertFalse(Horarios.puedeModificar("2026-11-09", "09:00", ahora))
    }

    @Test
    fun nss_curp_celular() {
        assertNull(Validaciones.errorNss("1234567890"))
        assertNotNull(Validaciones.errorNss("12345"))
        assertNull(Validaciones.errorCurp("PELJ900101HDFRPN09"))
        assertNotNull(Validaciones.errorCurp("CORTO"))
        assertNull(Validaciones.errorCelular("5512345678"))
        assertNotNull(Validaciones.errorCelular("55123"))
    }

    @Test
    fun password_exigeComplejidad() {
        assertNull(Validaciones.errorPassword("Paciente#2026"))
        assertNotNull(Validaciones.errorPassword("password"))
        assertNotNull(Validaciones.errorPassword("Ab#1"))
    }

    @Test
    fun hash_esDistintoDelTextoYVerifica() {
        val sal = Seguridad.generarSal()
        val h = Seguridad.hash("Clave#2026", sal)
        assertTrue(h != "Clave#2026")
        assertTrue(Seguridad.verificar("Clave#2026", sal, h))
        assertFalse(Seguridad.verificar("otra", sal, h))
    }

    @Test
    fun gps_distanciaHaversine() {
        // Misma coordenada: 0 m
        assertEquals(0.0, Ubicacion.distanciaMetros(19.3958, -99.0911, 19.3958, -99.0911), 0.001)
        // 0.001° de latitud son ~111 m
        assertEquals(111.2, Ubicacion.distanciaMetros(19.3958, -99.0911, 19.3968, -99.0911), 1.0)
        // Zócalo CDMX -> clínica (UPIICSA): varios kilómetros, fuera del radio de llegada
        assertTrue(Ubicacion.distanciaAClinica(19.4326, -99.1332) > Ubicacion.RADIO_LLEGADA_M)
        // En la puerta de la clínica: dentro del radio
        assertTrue(Ubicacion.distanciaAClinica(19.3960, -99.0913) < Ubicacion.RADIO_LLEGADA_M)
    }

    @Test
    fun admin_contrasenaNoEstaEnTextoPlano() {
        // El código solo guarda el hash; aquí comprobamos que la contraseña correcta genera ese hash
        val sal = "5f2c9a41d0b37e86a1c4f09b2d7e3a58"
        assertEquals(
            "0488e13aa8bcdb3e78efd31a39f59d6df3922a1ab833b8d4075951084ecf3465",
            Seguridad.hash("Admin#2026", sal)
        )
        assertFalse(Seguridad.hash("admin", sal) == Seguridad.hash("Admin#2026", sal))
    }
}

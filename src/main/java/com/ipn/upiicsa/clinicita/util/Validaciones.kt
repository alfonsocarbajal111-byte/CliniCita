package com.ipn.upiicsa.clinicita.util

/** Todas devuelven el mensaje de error, o null si el dato es válido. */
object Validaciones {
    private val LETRAS = Regex("^[A-Za-zÁÉÍÓÚáéíóúÑñÜü ]+$")
    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val CURP = Regex("^[A-Z0-9]{18}$")

    private fun soloDigitos(v: String, largo: Int) = v.length == largo && v.all { it.isDigit() }

    fun errorNombre(etiqueta: String, valor: String, obligatorio: Boolean = true): String? {
        if (valor.isBlank()) return if (obligatorio) "$etiqueta es obligatorio" else null
        return if (LETRAS.matches(valor.trim())) null else "$etiqueta solo acepta letras"
    }

    fun errorPassword(pw: String): String? {
        if (pw.length < 8) return "La contraseña debe tener al menos 8 caracteres"
        val cumple = pw.any { it.isLowerCase() } &&
            pw.any { it.isUpperCase() } &&
            pw.any { it.isDigit() } &&
            pw.any { !it.isLetterOrDigit() }
        return if (cumple) null else "La contraseña debe tener mayúsculas, minúsculas, números y símbolos"
    }

    fun errorNss(v: String): String? =
        if (soloDigitos(v, 10)) null else "El NSS debe tener exactamente 10 dígitos"

    fun errorCurp(v: String): String? =
        if (CURP.matches(v.uppercase())) null else "El CURP debe tener exactamente 18 caracteres (letras y números)"

    fun errorCelular(v: String): String? =
        if (soloDigitos(v, 10)) null else "El celular debe tener 10 dígitos"

    fun errorTelefono(v: String): String? =
        if (v.isBlank() || soloDigitos(v, 10)) null else "El teléfono fijo debe tener 10 dígitos"

    fun errorEmail(v: String): String? =
        if (EMAIL.matches(v)) null else "El correo electrónico no tiene un formato válido"

    fun errorCp(v: String): String? =
        if (soloDigitos(v, 5)) null else "El código postal debe tener 5 dígitos"

    fun errorCedula(v: String): String? =
        if (v.length in 7..10 && v.all { it.isLetterOrDigit() }) null
        else "La cédula debe tener entre 7 y 10 caracteres (letras y números)"

    /** Paso 1 del registro: cuenta y datos personales. */
    fun errorPaso1(
        nss: String, password: String, confirmar: String,
        nombres: String, apPaterno: String, apMaterno: String, curp: String
    ): String? {
        errorNss(nss)?.let { return it }
        if (password != confirmar) return "Las contraseñas no coinciden"
        errorPassword(password)?.let { return it }
        errorNombre("El nombre", nombres)?.let { return it }
        errorNombre("El apellido paterno", apPaterno)?.let { return it }
        errorNombre("El apellido materno", apMaterno, obligatorio = false)?.let { return it }
        return errorCurp(curp)
    }

    /** Paso 2 del registro: contacto y domicilio. */
    fun errorPaso2(telefono: String, celular: String, email: String, cp: String): String? {
        errorCelular(celular)?.let { return it }
        errorTelefono(telefono)?.let { return it }
        errorEmail(email)?.let { return it }
        return errorCp(cp)
    }
}

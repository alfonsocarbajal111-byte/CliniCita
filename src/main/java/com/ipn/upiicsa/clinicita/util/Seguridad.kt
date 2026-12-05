package com.ipn.upiicsa.clinicita.util

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Las contraseñas nunca se guardan en texto plano: se guarda un hash PBKDF2 con sal aleatoria. */
object Seguridad {
    private const val ITERACIONES = 20_000
    private const val BITS = 256

    fun generarSal(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hash(password: String, sal: String): String {
        val bytesSal = ByteArray(sal.length / 2) { i ->
            sal.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val spec = PBEKeySpec(password.toCharArray(), bytesSal, ITERACIONES, BITS)
        val clave = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        return clave.encoded.joinToString("") { "%02x".format(it) }
    }

    fun verificar(password: String, sal: String, hashGuardado: String): Boolean =
        hash(password, sal) == hashGuardado
}

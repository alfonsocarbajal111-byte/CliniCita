package com.ipn.upiicsa.clinicita.ui

import android.os.Bundle
import android.text.InputType
import androidx.activity.viewModels
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.DatosDoctor
import com.ipn.upiicsa.clinicita.viewmodel.RegistroViewModel

/** El médico solicita su alta; no podrá iniciar sesión hasta que el administrador la valide. */
class RegistroDoctorActivity : BaseActivity() {

    private val vm: RegistroViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Solicitud de alta", "Un administrador validará tu cuenta antes de que puedas ingresar.", mostrarVolver = true)

        tarjeta { t ->
            val etNombres = campo("Nombre(s)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 60, t)
            val etAp = campo("Apellido paterno", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 40, t)
            val etAm = campo("Apellido materno (opcional)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 40, t)
            val etCedula = campo("Cédula profesional", InputType.TYPE_CLASS_TEXT, 10, t)
            val etCel = campo("Celular (opcional)", InputType.TYPE_CLASS_NUMBER, 10, t)
            val etEmail = campo("Correo (opcional)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 80, t)
            val etPass = campo("Contraseña", padre = t, password = true)
            texto("Mínimo 8 caracteres con mayúsculas, minúsculas, números y símbolos.", 12f, false, R.color.texto_suave, t)

            boton("Enviar solicitud", padre = t) {
                val datos = DatosDoctor(
                    nombres = etNombres.valor, apPaterno = etAp.valor, apMaterno = etAm.valor,
                    cedula = etCedula.valor, curp = "", celular = etCel.valor, email = etEmail.valor,
                    password = etPass.text?.toString().orEmpty(), consultorioId = null
                )
                vm.solicitarAltaDoctor(datos)
            }
        }
        observar(vm.mensajes) { mensaje(it) }
        observar(vm.terminado) { finish() }
    }
}

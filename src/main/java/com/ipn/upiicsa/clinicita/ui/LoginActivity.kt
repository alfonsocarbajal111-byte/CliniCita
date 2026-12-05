package com.ipn.upiicsa.clinicita.ui

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.viewmodel.LoginViewModel
import kotlinx.coroutines.launch

class LoginActivity : BaseActivity() {

    companion object {
        const val EXTRA_ROL = "EXTRA_ROL"
    }

    private val vm: LoginViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rol = intent.getStringExtra(EXTRA_ROL) ?: Rol.PACIENTE

        val (titulo, hintUsuario) = when (rol) {
            Rol.DOCTOR -> "Personal médico" to "Cédula profesional"
            Rol.ADMIN -> "Administración" to "Usuario"
            else -> "Portal del paciente" to "NSS (10 dígitos)"
        }
        construir(titulo, "Inicia sesión para continuar", mostrarVolver = true)

        tarjeta { t ->
            val etUsuario = campo(
                hintUsuario,
                if (rol == Rol.PACIENTE) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT,
                max = if (rol == Rol.PACIENTE) 10 else 20,
                padre = t
            )
            val etPassword = campo("Contraseña", padre = t, password = true)

            val btnIngresar = boton("Ingresar", padre = t) {
                vm.ingresar(rol, etUsuario.valor, etPassword.text?.toString().orEmpty())
            }
            observar(vm.cargando) { cargando ->
                btnIngresar.isEnabled = !cargando
                btnIngresar.text = if (cargando) "Verificando..." else "Ingresar"
            }

            // Solo se recuerda el NSS del último paciente (nunca la contraseña)
            if (rol == Rol.PACIENTE && savedInstanceState == null) {
                lifecycleScope.launch {
                    if (etUsuario.text.isNullOrEmpty()) etUsuario.setText(vm.ultimoNss())
                }
            }
        }

        when (rol) {
            Rol.PACIENTE -> boton("Crear cuenta de paciente", relleno = false) {
                startActivity(Intent(this, RegistroPacienteActivity::class.java))
            }
            Rol.DOCTOR -> boton("Solicitar alta como médico", relleno = false) {
                startActivity(Intent(this, RegistroDoctorActivity::class.java))
            }
        }

        observar(vm.mensajes) { mensaje(it) }
        observar(vm.ingreso) { irAInicio(it) }
    }
}

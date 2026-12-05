package com.ipn.upiicsa.clinicita.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.Rol
import kotlinx.coroutines.launch

/** Pantalla de entrada: si ya hay una sesión guardada (DataStore) manda directo al inicio de su rol. */
class MainActivity : BaseActivity() {

    private val pedirPermisoNotificaciones =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            if (!concedido) {
                mensaje("Sin notificaciones no recibirás la confirmación ni los recordatorios de tus citas")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("CliniCita", "Agenda tus citas médicas sin filas ni llamadas.")

        if (savedInstanceState == null) solicitarPermisoDeNotificaciones()

        tarjeta { t ->
            texto("¿Cómo deseas ingresar?", 18f, true, R.color.texto, t)
            boton("Soy paciente", padre = t) { abrirLogin(Rol.PACIENTE) }
            boton("Personal médico", relleno = false, padre = t) { abrirLogin(Rol.DOCTOR) }
            boton("Administración", relleno = false, padre = t) { abrirLogin(Rol.ADMIN) }
        }
        texto(
            "Funciona sin internet: tus citas se guardan en el teléfono y se sincronizan con la nube al reconectar.",
            12f, false, R.color.texto_suave, top = 16
        )

        lifecycleScope.launch {
            val sesion = appVm.prepararYObtenerSesion()
            if (sesion != null) irAInicio(sesion.rol)
        }
    }

    private fun abrirLogin(rol: String) {
        startActivity(Intent(this, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_ROL, rol))
    }

    private fun solicitarPermisoDeNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pedirPermisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

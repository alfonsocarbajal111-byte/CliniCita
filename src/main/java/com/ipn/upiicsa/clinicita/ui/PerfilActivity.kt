package com.ipn.upiicsa.clinicita.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.nombreCompleto
import com.ipn.upiicsa.clinicita.util.Fotos
import com.ipn.upiicsa.clinicita.viewmodel.PerfilViewModel

/** Perfil del paciente: foto con la cámara, datos de contacto y cambio de contraseña. */
class PerfilActivity : BaseActivity() {

    private val vm: PerfilViewModel by viewModels()
    private lateinit var ivFoto: ImageView
    private var rutaFotoMostrada: String? = null
    private var fotoPintada = false

    private val pedirCamara =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
            if (concedido) {
                abrirCamara()
            } else {
                permisoDenegado(
                    Manifest.permission.CAMERA,
                    "Permiso de cámara",
                    "Necesitamos la cámara para tomar tu foto de perfil. Así el personal de la clínica puede " +
                        "identificarte al llegar. Puedes seguir usando CliniCita sin foto."
                ) { solicitarCamara() }
            }
        }

    private val tomarFoto =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            if (ok) vm.fotoTomada() else vm.uriFoto = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Mi perfil", mostrarVolver = true)

        // ----- Encabezado con foto -----
        lateinit var tvNombre: TextView
        lateinit var tvDatos: TextView
        tarjeta { t ->
            ivFoto = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "Foto de perfil"
                clipToOutline = true
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(color(R.color.primary_container))
                }
            }
            t.addView(ivFoto, LinearLayout.LayoutParams(dp(110), dp(110)))
            tvNombre = texto("", 20f, true, R.color.primary_dark, t)
            tvDatos = texto("", 14f, false, R.color.texto_suave, t)
            boton("📷 Tomar foto de perfil", relleno = false, padre = t) { solicitarCamara() }
        }

        // ----- Contacto (se arma de inmediato para que Android restaure lo escrito al rotar) -----
        texto("Datos de contacto", 17f, true, R.color.texto, top = 16)
        val etTel = campo("Teléfono fijo (opcional)", InputType.TYPE_CLASS_NUMBER, 10)
        val etCel = campo("Celular", InputType.TYPE_CLASS_NUMBER, 10)
        val etEmail = campo("Correo electrónico", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 80)
        val etCalle = campo("Calle", InputType.TYPE_CLASS_TEXT, 60)
        val etExt = campo("Núm. exterior", InputType.TYPE_CLASS_TEXT, 10)
        val etInt = campo("Núm. interior", InputType.TYPE_CLASS_TEXT, 10)
        val etCp = campo("Código postal", InputType.TYPE_CLASS_NUMBER, 5)
        val etMun = campo("Municipio / Alcaldía", InputType.TYPE_CLASS_TEXT, 60)
        boton("Guardar cambios") {
            vm.guardarContacto(
                etTel.valor, etCel.valor, etEmail.valor,
                etCalle.valor, etExt.valor, etInt.valor, etCp.valor, etMun.valor
            )
        }

        texto("Cambiar contraseña", 17f, true, R.color.texto, top = 20)
        val etActual = campo("Contraseña actual", password = true)
        val etNueva = campo("Nueva contraseña", password = true)
        val etConf = campo("Confirmar nueva contraseña", password = true)
        boton("Actualizar contraseña", relleno = false) {
            vm.cambiarPassword(
                etActual.text?.toString().orEmpty(),
                etNueva.text?.toString().orEmpty(),
                etConf.text?.toString().orEmpty()
            )
        }

        observar(vm.paciente) { p ->
            if (p == null) return@observar
            tvNombre.text = p.nombreCompleto
            tvDatos.text = "NSS: ${p.nss}\nCURP: ${p.curp}\n" +
                if (p.sincronizado) "● Perfil sincronizado en la nube" else "● Cambios pendientes de sincronizar"
            if (!fotoPintada || p.fotoRuta != rutaFotoMostrada) {
                fotoPintada = true
                rutaFotoMostrada = p.fotoRuta
                mostrarFoto(ivFoto, p.fotoRuta, ocultarSiNoHay = false)
            }
            // Solo la primera vez: si el usuario ya estaba escribiendo y rotó, no se pisa su texto
            if (!vm.formularioCargado) {
                vm.formularioCargado = true
                etTel.setText(p.telefono ?: "")
                etCel.setText(p.celular)
                etEmail.setText(p.email)
                etCalle.setText(p.calle ?: "")
                etExt.setText(p.numExt ?: "")
                etInt.setText(p.numInt ?: "")
                etCp.setText(p.cp)
                etMun.setText(p.municipio ?: "")
            }
        }
        observar(vm.passwordCambiada) {
            etActual.setText("")
            etNueva.setText("")
            etConf.setText("")
        }
        observar(vm.mensajes) { mensaje(it) }
    }

    // ---------- Cámara con permiso en tiempo de ejecución ----------
    private fun solicitarCamara() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            mensaje("Este dispositivo no tiene cámara")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            abrirCamara()
        } else {
            pedirCamara.launch(Manifest.permission.CAMERA)
        }
    }

    private fun abrirCamara() {
        val uri = Fotos.uriTemporal(this)
        vm.uriFoto = uri
        try {
            tomarFoto.launch(uri)
        } catch (e: ActivityNotFoundException) {
            vm.uriFoto = null
            mensaje("No se encontró una app de cámara")
        }
    }
}

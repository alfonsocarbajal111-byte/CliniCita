package com.ipn.upiicsa.clinicita.ui

import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.util.Formato
import com.ipn.upiicsa.clinicita.viewmodel.PacienteViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PacienteActivity : BaseActivity() {

    private val vm: PacienteViewModel by viewModels()
    private lateinit var proxima: LinearLayout
    private lateinit var ivFoto: ImageView
    private var rutaFotoMostrada: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Mi panel", "Cargando...")

        ivFoto = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Foto de perfil"
            clipToOutline = true
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(color(R.color.primary_container))
            }
            visibility = android.view.View.GONE
        }
        contenido.addView(ivFoto, LinearLayout.LayoutParams(dp(84), dp(84)).apply { topMargin = dp(8) })

        proxima = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenido.addView(proxima)

        boton("Agendar nueva cita") { startActivity(Intent(this, AgendarCitaActivity::class.java)) }
        boton("Mis citas y registro de llegada (GPS)", relleno = false) {
            startActivity(Intent(this, MisCitasActivity::class.java).putExtra(MisCitasActivity.EXTRA_MODO, MisCitasActivity.MODO_CITAS))
        }
        boton("Historial médico (diagnósticos y recetas)", relleno = false) {
            startActivity(Intent(this, MisCitasActivity::class.java).putExtra(MisCitasActivity.EXTRA_MODO, MisCitasActivity.MODO_HISTORIAL))
        }
        boton("Mi perfil y foto", relleno = false) { startActivity(Intent(this, PerfilActivity::class.java)) }
        boton("Sincronizar ahora", relleno = false) { appVm.sincronizarAhora() }
        boton("Cerrar sesión", relleno = false) {
            confirmar("Cerrar sesión", "¿Deseas salir de tu cuenta?", "Salir") { cerrarSesion() }
        }

        lifecycleScope.launch {
            val sesion = appVm.sesion.first()
            if (sesion == null || sesion.rol != Rol.PACIENTE) {
                cerrarSesion()
                return@launch
            }
            subtitulo("Hola, ${sesion.nombre}")
        }

        observar(vm.paciente) { p ->
            if (p != null && p.fotoRuta != rutaFotoMostrada) {
                rutaFotoMostrada = p.fotoRuta
                mostrarFoto(ivFoto, p.fotoRuta)
            }
        }
        observar(vm.proximaCita) { pintarProxima(it) }
    }

    private fun pintarProxima(siguiente: CitaEntity?) {
        proxima.removeAllViews()
        tarjeta(proxima) { t ->
            if (siguiente == null) {
                texto("Sin citas próximas", 17f, true, R.color.primary_dark, t)
                texto("Agenda una cita con alguno de nuestros médicos.", 14f, false, R.color.texto_suave, t)
            } else {
                texto("Tu próxima cita", 13f, true, R.color.texto_suave, t)
                texto("${Formato.fechaCorta(siguiente.fecha)} · ${siguiente.hora} hrs", 22f, true, R.color.primary_dark, t)
                texto(siguiente.doctorNombre, 16f, true, R.color.texto, t)
                texto("${siguiente.consultorio} · Folio ${siguiente.folio}", 14f, false, R.color.texto_suave, t)
                insigniaSync(siguiente.sincronizado, t)
            }
        }
    }
}

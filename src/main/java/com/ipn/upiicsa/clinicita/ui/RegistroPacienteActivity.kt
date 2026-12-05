package com.ipn.upiicsa.clinicita.ui

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import androidx.activity.viewModels
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.DatosPaciente
import com.ipn.upiicsa.clinicita.viewmodel.RegistroViewModel

/** Registro en 2 pasos: (1) cuenta y datos personales, (2) contacto y domicilio. */
class RegistroPacienteActivity : BaseActivity() {

    private lateinit var paso1: LinearLayout
    private lateinit var paso2: LinearLayout
    private val vm: RegistroViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir("Crear cuenta", "Paso 1 de 2 · Datos personales", mostrarVolver = true)

        paso1 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        paso2 = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        contenido.addView(paso1)
        contenido.addView(paso2)

        // ----- Paso 1 -----
        val etNss = campo("NSS (10 dígitos)", InputType.TYPE_CLASS_NUMBER, 10, paso1)
        val etPass = campo("Contraseña", padre = paso1, password = true)
        val etConf = campo("Confirmar contraseña", padre = paso1, password = true)
        texto("Mínimo 8 caracteres con mayúsculas, minúsculas, números y símbolos.", 12f, false, R.color.texto_suave, paso1)
        val etNombres = campo("Nombre(s)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 60, paso1)
        val etAp = campo("Apellido paterno", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 40, paso1)
        val etAm = campo("Apellido materno (opcional)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 40, paso1)
        val etCurp = campo("CURP (18 caracteres)", InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, 18, paso1)

        boton("Siguiente", padre = paso1) {
            vm.irAlPaso2(
                etNss.valor, etPass.text?.toString().orEmpty(), etConf.text?.toString().orEmpty(),
                etNombres.valor, etAp.valor, etAm.valor, etCurp.valor
            )
        }

        // ----- Paso 2 -----
        val etTel = campo("Teléfono fijo (opcional)", InputType.TYPE_CLASS_NUMBER, 10, paso2)
        val etCel = campo("Celular (10 dígitos)", InputType.TYPE_CLASS_NUMBER, 10, paso2)
        val etEmail = campo("Correo electrónico", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or InputType.TYPE_CLASS_TEXT, 80, paso2)
        val etCalle = campo("Calle (opcional)", InputType.TYPE_CLASS_TEXT, 60, paso2)
        val etExt = campo("Núm. exterior (opcional)", InputType.TYPE_CLASS_TEXT, 10, paso2)
        val etInt = campo("Núm. interior (opcional)", InputType.TYPE_CLASS_TEXT, 10, paso2)
        val etCp = campo("Código postal", InputType.TYPE_CLASS_NUMBER, 5, paso2)
        val etMun = campo("Municipio / Alcaldía (opcional)", InputType.TYPE_TEXT_FLAG_CAP_WORDS, 60, paso2)

        boton("Crear cuenta", padre = paso2) {
            val datos = DatosPaciente(
                nss = etNss.valor, password = etPass.text?.toString().orEmpty(),
                confirmar = etConf.text?.toString().orEmpty(),
                nombres = etNombres.valor, apPaterno = etAp.valor, apMaterno = etAm.valor, curp = etCurp.valor,
                telefono = etTel.valor, celular = etCel.valor, email = etEmail.valor,
                calle = etCalle.valor, numExt = etExt.valor, numInt = etInt.valor,
                cp = etCp.valor, municipio = etMun.valor
            )
            vm.registrarPaciente(datos)
        }
        boton("Regresar al paso 1", relleno = false, padre = paso2) { vm.regresarAlPaso1() }

        // El paso visible vive en el ViewModel: al rotar no se regresa al paso 1
        observar(vm.paso) { paso ->
            paso1.visibility = if (paso == 1) View.VISIBLE else View.GONE
            paso2.visibility = if (paso == 2) View.VISIBLE else View.GONE
            subtitulo(if (paso == 1) "Paso 1 de 2 · Datos personales" else "Paso 2 de 2 · Contacto y domicilio")
        }
        observar(vm.mensajes) { mensaje(it) }
        observar(vm.terminado) { finish() }
    }
}

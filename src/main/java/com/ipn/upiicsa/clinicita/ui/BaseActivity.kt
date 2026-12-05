package com.ipn.upiicsa.clinicita.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.widget.ImageView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.util.EstadoRed
import com.ipn.upiicsa.clinicita.util.Fotos
import com.ipn.upiicsa.clinicita.util.Horarios
import com.ipn.upiicsa.clinicita.viewmodel.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

val TextInputEditText.valor: String
    get() = text?.toString()?.trim().orEmpty()

fun Spinner.setOpciones(opciones: List<String>) {
    val adaptador = ArrayAdapter(context, android.R.layout.simple_spinner_item, opciones)
    adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    adapter = adaptador
}

fun Spinner.alSeleccionar(bloque: (Int) -> Unit) {
    onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = bloque(position)
        override fun onNothingSelected(parent: AdapterView<*>?) {}
    }
}

/**
 * Base de todas las pantallas (capa Vista de MVVM). Las pantallas se arman por código con estos ayudantes
 * (tarjetas, campos, botones...) para mantener el mismo estilo en toda la app.
 * La lógica vive en los ViewModels; aquí solo se dibuja y se observa el estado.
 */
abstract class BaseActivity : AppCompatActivity() {

    /** Estado global: sesión, conexión (Modo Avión) y cola de sincronización. */
    protected val appVm: AppViewModel by viewModels()

    protected lateinit var contenido: LinearLayout
    protected lateinit var tvSubtitulo: TextView
    private lateinit var tvConexion: TextView

    /**
     * IDs fijos para los campos de texto: se asignan siempre en el mismo orden, así Android
     * restaura lo escrito al rotar la pantalla o al volver de segundo plano (prueba CP-04).
     */
    private var siguienteIdVista = 0x00F0_0000
    private fun nuevoId(): Int = ++siguienteIdVista

    /** Observa un Flow solo mientras la pantalla está visible (no desperdicia recursos en segundo plano). */
    protected fun <T> observar(flujo: Flow<T>, accion: suspend (T) -> Unit) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                flujo.collect { accion(it) }
            }
        }
    }

    // ---------- Estructura ----------
    protected fun construir(titulo: String, subtitulo: String? = null, mostrarVolver: Boolean = false) {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(color(R.color.fondo))
            isFillViewport = true
        }
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }
        scroll.addView(raiz, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // Banner de conexión: avisa cuando no hay internet / Modo Avión y cuántos cambios esperan subir a la nube
        tvConexion = TextView(this).apply {
            textSize = 13f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            visibility = View.GONE
            setOnClickListener { appVm.sincronizarAhora() }
        }
        raiz.addView(tvConexion, lp(top = 0))
        observar(combine(appVm.red, appVm.pendientes) { red, pendientes -> red to pendientes }) { (red, pendientes) ->
            pintarConexion(red, pendientes)
        }
        observar(appVm.mensajes) { mensaje(it) }

        if (mostrarVolver) {
            val volver = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "← Volver"
                isAllCaps = false
                setOnClickListener { finish() }
            }
            raiz.addView(volver, LinearLayout.LayoutParams(WRAP_CONTENT, dp(44)))
        }

        val tvTitulo = TextView(this).apply {
            text = titulo
            textSize = 28f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(color(R.color.primary_dark))
        }
        raiz.addView(tvTitulo, lp(top = if (mostrarVolver) 16 else 8))

        tvSubtitulo = TextView(this).apply {
            text = subtitulo ?: ""
            textSize = 15f
            setTextColor(color(R.color.texto_suave))
            visibility = if (subtitulo.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
        raiz.addView(tvSubtitulo, lp(top = 2))

        contenido = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        raiz.addView(contenido, lp(top = 8))

        setContentView(scroll)
        aplicarInsets(scroll)
    }

    private fun pintarConexion(red: EstadoRed, pendientes: Int) {
        val cambios = if (pendientes == 1) "1 cambio" else "$pendientes cambios"
        val (texto, fondo) = when {
            !red.enLinea -> {
                val causa = if (red.modoAvion) "✈ Modo avión activado" else "Sin conexión a internet"
                val extra = if (pendientes > 0) " $cambios en cola: se subirán al reconectar." else ""
                "$causa · Puedes seguir usando CliniCita; todo se guarda en tu teléfono.$extra" to R.color.aviso
            }
            pendientes > 0 && appVm.nubeConfigurada -> "⟳ Sincronizando $cambios con la nube... (toca para reintentar)" to R.color.primary
            pendientes > 0 -> "Modo local: $cambios guardados solo en el teléfono (nube no configurada)" to R.color.texto_suave
            appVm.nubeConfigurada -> "✓ Todo sincronizado con la nube" to R.color.exito
            else -> "" to 0
        }
        if (texto.isEmpty()) {
            tvConexion.visibility = View.GONE
            return
        }
        tvConexion.text = texto
        tvConexion.setTextColor(color(R.color.white))
        tvConexion.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(color(fondo))
        }
        tvConexion.visibility = View.VISIBLE
    }

    /** Insignia de sincronización por registro: naranja = pendiente, verde = ya está en la nube. */
    protected fun insigniaSync(sincronizado: Boolean, padre: ViewGroup) {
        if (sincronizado) {
            texto("● Sincronizado en la nube", 11f, true, R.color.exito, padre, top = 4)
        } else {
            texto("● Pendiente de sincronizar (guardado en el teléfono)", 11f, true, R.color.aviso, padre, top = 4)
        }
    }

    protected fun subtitulo(texto: String) {
        tvSubtitulo.text = texto
        tvSubtitulo.visibility = View.VISIBLE
    }

    // Con targetSdk 35+ la app se dibuja de borde a borde: se respetan las barras del sistema.
    private fun aplicarInsets(vista: View) {
        ViewCompat.setOnApplyWindowInsetsListener(vista) { v, insets ->
            val b = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
    }

    protected fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    protected fun color(id: Int): Int = ContextCompat.getColor(this, id)

    protected fun lp(top: Int = 8, ancho: Int = MATCH_PARENT) =
        LinearLayout.LayoutParams(ancho, WRAP_CONTENT).apply { topMargin = dp(top) }

    // ---------- Componentes ----------
    protected fun texto(
        t: String, sp: Float = 15f, negrita: Boolean = false,
        colorRes: Int = R.color.texto, padre: ViewGroup = contenido, top: Int = 6
    ): TextView {
        val tv = TextView(this).apply {
            text = t
            textSize = sp
            setTextColor(color(colorRes))
            if (negrita) setTypeface(typeface, Typeface.BOLD)
        }
        padre.addView(tv, lp(top = top))
        return tv
    }

    protected fun tarjeta(padre: ViewGroup = contenido, bloque: (LinearLayout) -> Unit): LinearLayout {
        val card = MaterialCardView(this).apply {
            radius = dp(16).toFloat()
            cardElevation = dp(2).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(color(R.color.superficie))
        }
        val interior = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        card.addView(interior, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        bloque(interior)
        padre.addView(card, lp(top = 12))
        return interior
    }

    protected fun campo(
        hint: String, tipo: Int = InputType.TYPE_CLASS_TEXT, max: Int = 0,
        padre: ViewGroup = contenido, password: Boolean = false, texto: String = ""
    ): TextInputEditText {
        val layout = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle)
        layout.hint = hint
        if (password) layout.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        val edit = TextInputEditText(layout.context)
        edit.id = nuevoId()
        // Si solo se pidió una bandera (p. ej. mayúsculas) se completa con la clase "texto".
        val tipoFinal = if ((tipo and InputType.TYPE_MASK_CLASS) == 0) tipo or InputType.TYPE_CLASS_TEXT else tipo
        edit.inputType = if (password) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            tipoFinal
        }
        if (max > 0) edit.filters = arrayOf(InputFilter.LengthFilter(max))
        if (texto.isNotEmpty()) edit.setText(texto)
        layout.addView(edit, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        padre.addView(layout, lp(top = 10))
        return edit
    }

    protected fun boton(
        t: String, relleno: Boolean = true, padre: ViewGroup = contenido, accion: () -> Unit
    ): MaterialButton {
        val b = if (relleno) {
            MaterialButton(this)
        } else {
            MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        }
        b.text = t
        b.isAllCaps = false
        b.cornerRadius = dp(12)
        b.setOnClickListener { accion() }
        padre.addView(b, LinearLayout.LayoutParams(MATCH_PARENT, dp(52)).apply { topMargin = dp(10) })
        return b
    }

    /** Fila horizontal para botones pequeños, uno junto al otro. */
    protected fun fila(padre: ViewGroup): LinearLayout {
        val f = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        padre.addView(f, lp(top = 8))
        return f
    }

    protected fun botonMini(
        t: String, relleno: Boolean = false, padre: LinearLayout, accion: () -> Unit
    ): MaterialButton {
        val b = if (relleno) {
            MaterialButton(this)
        } else {
            MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        }
        b.text = t
        b.isAllCaps = false
        b.textSize = 12f
        b.cornerRadius = dp(10)
        b.setPadding(dp(4), 0, dp(4), 0)
        b.setOnClickListener { accion() }
        padre.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        return b
    }

    protected fun spinner(opciones: List<String>, padre: ViewGroup = contenido): Spinner {
        val sp = Spinner(this)
        sp.setOpciones(opciones)
        padre.addView(sp, LinearLayout.LayoutParams(MATCH_PARENT, dp(52)).apply { topMargin = dp(8) })
        return sp
    }

    protected fun etiqueta(t: String, padre: ViewGroup = contenido) =
        texto(t, 12f, true, R.color.texto_suave, padre, top = 12)

    // ---------- Mensajes y diálogos ----------
    protected fun mensaje(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    protected fun confirmar(titulo: String, msg: String, textoSi: String = "Aceptar", onSi: () -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(titulo)
            .setMessage(msg)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton(textoSi) { _, _ -> onSi() }
            .show()
    }

    /**
     * Diálogo con formulario. [guardar] devuelve un mensaje de error (el diálogo sigue abierto)
     * o null si todo salió bien (el diálogo se cierra).
     */
    protected fun dialogoForm(
        titulo: String, textoGuardar: String = "Guardar",
        construir: (LinearLayout) -> Unit, guardar: suspend () -> String?
    ) {
        val scroll = ScrollView(this)
        val cuerpo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        scroll.addView(cuerpo, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        construir(cuerpo)

        val dialogo = MaterialAlertDialogBuilder(this)
            .setTitle(titulo)
            .setView(scroll)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton(textoGuardar, null)
            .create()
        dialogo.setOnShowListener {
            dialogo.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                lifecycleScope.launch {
                    val error = guardar()
                    if (error == null) dialogo.dismiss() else mensaje(error)
                }
            }
        }
        dialogo.show()
    }

    /** Selector de fecha que solo permite desde 2 días después de hoy. Entrega yyyy-MM-dd. */
    protected fun elegirFecha(alElegir: (String) -> Unit) {
        val minima = Horarios.fechaMinima()
        val dialogo = DatePickerDialog(
            this,
            { _, anio, mes, dia -> alElegir(LocalDate.of(anio, mes + 1, dia).toString()) },
            minima.year, minima.monthValue - 1, minima.dayOfMonth
        )
        dialogo.datePicker.minDate = minima.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        dialogo.show()
    }

    protected fun compartir(titulo: String, contenidoTexto: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, contenidoTexto)
        }
        startActivity(Intent.createChooser(intent, titulo))
    }

    // ---------- Permisos en tiempo de ejecución ----------
    /**
     * Se llama cuando el usuario negó un permiso: explica para qué se necesita y ofrece habilitarlo.
     * Si Android ya no vuelve a mostrar el diálogo del sistema ("No volver a preguntar"), se abre Ajustes.
     */
    protected fun permisoDenegado(permiso: String, titulo: String, explicacion: String, reintentar: () -> Unit) {
        val puedePreguntar = shouldShowRequestPermissionRationale(permiso)
        MaterialAlertDialogBuilder(this)
            .setTitle(titulo)
            .setMessage(explicacion)
            .setNegativeButton("Ahora no", null)
            .setPositiveButton(if (puedePreguntar) "Permitir" else "Abrir ajustes") { _, _ ->
                if (puedePreguntar) reintentar() else abrirAjustesDeLaApp()
            }
            .show()
    }

    protected fun abrirAjustesDeLaApp() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        )
    }

    /** Carga la foto de perfil fuera del hilo principal. */
    protected fun mostrarFoto(iv: ImageView, ruta: String?, ocultarSiNoHay: Boolean = true) {
        lifecycleScope.launch {
            val bmp: Bitmap? = withContext(Dispatchers.IO) { Fotos.cargar(ruta) }
            if (bmp != null) {
                iv.setImageBitmap(bmp)
                iv.visibility = View.VISIBLE
            } else if (ocultarSiNoHay) {
                iv.visibility = View.GONE
            }
        }
    }

    // ---------- Navegación ----------
    protected fun irAInicio(rol: String) {
        val destino = when (rol) {
            Rol.PACIENTE -> PacienteActivity::class.java
            Rol.DOCTOR -> DoctorActivity::class.java
            else -> AdminActivity::class.java
        }
        startActivity(Intent(this, destino).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    protected fun cerrarSesion() {
        lifecycleScope.launch {
            appVm.cerrarSesion()
            startActivity(
                Intent(this@BaseActivity, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }
}

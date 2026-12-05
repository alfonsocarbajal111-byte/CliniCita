package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.PacienteEntity
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.util.Fotos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class PerfilViewModel(app: Application, private val estado: SavedStateHandle) : BaseViewModel(app) {

    val paciente: StateFlow<PacienteEntity?> = dataStore.sesion.filterNotNull()
        .flatMapLatest { repo.observarPaciente(it.usuarioId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** true cuando el formulario ya se llenó con los datos de la BD (para no pisar lo que el usuario escribió al rotar). */
    var formularioCargado: Boolean
        get() = estado[CLAVE_FORM] ?: false
        set(v) { estado[CLAVE_FORM] = v }

    /** Uri del archivo donde la cámara deja la foto; debe sobrevivir si Android recrea la pantalla. */
    var uriFoto: Uri?
        get() = estado[CLAVE_URI]
        set(v) { estado[CLAVE_URI] = v }

    private val _passwordCambiada = Channel<Unit>(Channel.BUFFERED)
    val passwordCambiada: Flow<Unit> = _passwordCambiada.receiveAsFlow()

    private suspend fun id(): Long = dataStore.sesion.first()?.usuarioId ?: 0L

    fun guardarContacto(
        telefono: String, celular: String, email: String,
        calle: String, numExt: String, numInt: String, cp: String, municipio: String
    ) {
        viewModelScope.launch {
            when (val r = repo.actualizarContacto(id(), telefono, celular, email, calle, numExt, numInt, cp, municipio)) {
                is Resultado.Ok -> avisar("Información actualizada")
                is Resultado.Error -> avisar(r.mensaje)
            }
        }
    }

    fun cambiarPassword(actual: String, nueva: String, confirmar: String) {
        viewModelScope.launch {
            when (val r = repo.cambiarPassword(id(), actual, nueva, confirmar)) {
                is Resultado.Ok -> {
                    avisar("Contraseña actualizada")
                    _passwordCambiada.send(Unit)
                }
                is Resultado.Error -> avisar(r.mensaje)
            }
        }
    }

    /** Comprime la foto en un hilo de fondo y la deja en cola para subirla a la nube. */
    fun fotoTomada() {
        val origen = uriFoto ?: return
        viewModelScope.launch {
            val pacienteId = id()
            val ruta = withContext(Dispatchers.IO) {
                runCatching { Fotos.comprimirYGuardar(ctx, origen, pacienteId) }.getOrNull()
            }
            uriFoto = null
            if (ruta == null) {
                avisar("No se pudo procesar la foto. Intenta de nuevo")
                return@launch
            }
            when (val r = repo.guardarFotoPerfil(pacienteId, ruta)) {
                is Resultado.Ok -> avisar("Foto de perfil actualizada")
                is Resultado.Error -> avisar(r.mensaje)
            }
        }
    }

    companion object {
        private const val CLAVE_FORM = "formCargado"
        private const val CLAVE_URI = "uriFoto"
    }
}

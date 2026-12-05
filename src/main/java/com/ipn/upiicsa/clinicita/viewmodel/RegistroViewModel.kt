package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.DatosDoctor
import com.ipn.upiicsa.clinicita.data.DatosPaciente
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.util.Validaciones
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Registro de pacientes (2 pasos) y solicitud de alta de médicos. El paso actual sobrevive a la rotación. */
class RegistroViewModel(app: Application, private val estado: SavedStateHandle) : BaseViewModel(app) {

    val paso: StateFlow<Int> = estado.getStateFlow(CLAVE_PASO, 1)

    private val _terminado = Channel<Unit>(Channel.BUFFERED)
    val terminado: Flow<Unit> = _terminado.receiveAsFlow()

    fun irAlPaso2(
        nss: String, password: String, confirmar: String,
        nombres: String, apPaterno: String, apMaterno: String, curp: String
    ) {
        val error = Validaciones.errorPaso1(nss, password, confirmar, nombres, apPaterno, apMaterno, curp)
        if (error != null) avisar(error) else estado[CLAVE_PASO] = 2
    }

    fun regresarAlPaso1() {
        estado[CLAVE_PASO] = 1
    }

    fun registrarPaciente(datos: DatosPaciente) {
        viewModelScope.launch {
            when (val r = repo.registrarPaciente(datos)) {
                is Resultado.Ok -> {
                    avisar("¡Cuenta creada! Ya puedes iniciar sesión con tu NSS")
                    _terminado.send(Unit)
                }
                is Resultado.Error -> avisar(r.mensaje)
            }
        }
    }

    fun solicitarAltaDoctor(datos: DatosDoctor) {
        viewModelScope.launch {
            when (val r = repo.solicitarAltaDoctor(datos)) {
                is Resultado.Ok -> {
                    avisar("Solicitud enviada. Podrás ingresar cuando el administrador la valide")
                    _terminado.send(Unit)
                }
                is Resultado.Error -> avisar(r.mensaje)
            }
        }
    }

    companion object {
        private const val CLAVE_PASO = "paso"
    }
}

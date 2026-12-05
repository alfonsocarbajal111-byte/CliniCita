package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.ipn.upiicsa.clinicita.data.Resultado
import com.ipn.upiicsa.clinicita.data.Rol
import com.ipn.upiicsa.clinicita.data.nombreCompleto
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class LoginViewModel(app: Application) : BaseViewModel(app) {

    private val _cargando = MutableStateFlow(false)
    val cargando: StateFlow<Boolean> = _cargando

    /** Rol al que se debe navegar cuando el inicio de sesión fue correcto. */
    private val _ingreso = Channel<String>(Channel.BUFFERED)
    val ingreso: Flow<String> = _ingreso.receiveAsFlow()

    suspend fun ultimoNss(): String = dataStore.ultimoNss.first()

    fun ingresar(rol: String, usuario: String, password: String) {
        if (usuario.isBlank() || password.isEmpty()) {
            avisar("Escribe tu usuario y contraseña")
            return
        }
        if (_cargando.value) return
        _cargando.value = true
        viewModelScope.launch {
            try {
                when (rol) {
                    Rol.PACIENTE -> when (val r = repo.loginPaciente(usuario, password)) {
                        is Resultado.Ok -> {
                            dataStore.guardarUltimoNss(usuario.trim())
                            dataStore.iniciarSesion(Rol.PACIENTE, r.valor.id, r.valor.nombres)
                            _ingreso.send(Rol.PACIENTE)
                        }
                        is Resultado.Error -> avisar(r.mensaje)
                    }
                    Rol.DOCTOR -> when (val r = repo.loginDoctor(usuario, password)) {
                        is Resultado.Ok -> {
                            dataStore.iniciarSesion(Rol.DOCTOR, r.valor.id, r.valor.nombreCompleto)
                            _ingreso.send(Rol.DOCTOR)
                        }
                        is Resultado.Error -> avisar(r.mensaje)
                    }
                    else -> when (val r = repo.loginAdmin(usuario, password)) {
                        is Resultado.Ok -> {
                            dataStore.iniciarSesion(Rol.ADMIN, 0L, "Administrador")
                            _ingreso.send(Rol.ADMIN)
                        }
                        is Resultado.Error -> avisar(r.mensaje)
                    }
                }
            } finally {
                _cargando.value = false
            }
        }
    }
}

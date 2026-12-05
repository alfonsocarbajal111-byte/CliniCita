package com.ipn.upiicsa.clinicita.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ipn.upiicsa.clinicita.data.ClinicaRepository
import com.ipn.upiicsa.clinicita.data.DataStoreManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Capa ViewModel (MVVM): las Activities solo dibujan y reenvían eventos;
 * aquí se llama al Repository y se guarda el estado que debe sobrevivir a la rotación.
 */
abstract class BaseViewModel(app: Application) : AndroidViewModel(app) {

    protected val repo: ClinicaRepository = ClinicaRepository.obtener(app)
    protected val dataStore: DataStoreManager = DataStoreManager(app)

    /** Mensajes de una sola vez (Toast). Un Channel evita que se repitan al rotar la pantalla. */
    private val _mensajes = Channel<String>(Channel.BUFFERED)
    val mensajes: Flow<String> = _mensajes.receiveAsFlow()

    protected fun avisar(texto: String) {
        _mensajes.trySend(texto)
    }

    protected val ctx: Application get() = getApplication()
}

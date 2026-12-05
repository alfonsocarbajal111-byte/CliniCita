package com.ipn.upiicsa.clinicita.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(
    name = "configuracion_clinicita"
)

data class SesionActual(val rol: String, val usuarioId: Long, val nombre: String)

class DataStoreManager(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private val ROL_KEY = stringPreferencesKey("sesion_rol")
        private val ID_KEY = longPreferencesKey("sesion_usuario_id")
        private val NOMBRE_KEY = stringPreferencesKey("sesion_nombre")
        private val ULTIMO_NSS_KEY = stringPreferencesKey("ultimo_nss")
    }

    /** Sesión abierta (rol, id y nombre) o null si nadie ha iniciado sesión. */
    val sesion: Flow<SesionActual?> =
        appContext.dataStore.data.map { preferences ->
            val rol = preferences[ROL_KEY]
            if (rol == null) {
                null
            } else {
                SesionActual(
                    rol = rol,
                    usuarioId = preferences[ID_KEY] ?: 0L,
                    nombre = preferences[NOMBRE_KEY] ?: ""
                )
            }
        }

    val ultimoNss: Flow<String> =
        appContext.dataStore.data.map { preferences ->
            preferences[ULTIMO_NSS_KEY] ?: ""
        }

    suspend fun iniciarSesion(rol: String, usuarioId: Long, nombre: String) {
        appContext.dataStore.edit { preferences ->
            preferences[ROL_KEY] = rol
            preferences[ID_KEY] = usuarioId
            preferences[NOMBRE_KEY] = nombre
        }
    }

    suspend fun cerrarSesion() {
        appContext.dataStore.edit { preferences ->
            preferences.remove(ROL_KEY)
            preferences.remove(ID_KEY)
            preferences.remove(NOMBRE_KEY)
        }
    }

    suspend fun guardarUltimoNss(nss: String) {
        appContext.dataStore.edit { preferences ->
            preferences[ULTIMO_NSS_KEY] = nss
        }
    }
}

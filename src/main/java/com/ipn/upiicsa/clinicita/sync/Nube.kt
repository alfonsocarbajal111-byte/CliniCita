package com.ipn.upiicsa.clinicita.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.ipn.upiicsa.clinicita.BuildConfig
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.data.PacienteEntity
import com.ipn.upiicsa.clinicita.data.nombreCompleto
import com.ipn.upiicsa.clinicita.util.Fotos
import java.util.concurrent.TimeUnit

/**
 * Backend en la nube: Cloud Firestore (NoSQL).
 * Las claves de Firebase NO están en el código: se leen de secrets.properties (no se sube a Git)
 * y llegan como BuildConfig. Si faltan, la app funciona 100 % local y deja los cambios en cola.
 *
 * Colecciones:
 *   citas/{folio}      -> datos de la cita, estado, expediente y check-in GPS
 *   pacientes/{nss}    -> contacto y foto de perfil (Base64). Nunca se suben contraseñas ni hashes.
 */
object Nube {

    private const val TAG = "CliniCitaSync"
    private const val ESPERA_SEG = 30L

    val configurada: Boolean
        get() = BuildConfig.FIREBASE_PROJECT_ID.isNotBlank() &&
            BuildConfig.FIREBASE_APP_ID.isNotBlank() &&
            BuildConfig.FIREBASE_API_KEY.isNotBlank()

    /** Inicializa Firebase sin google-services.json. Devuelve false si no hay configuración. */
    @Synchronized
    fun inicializar(ctx: Context): Boolean {
        if (!configurada) return false
        if (FirebaseApp.getApps(ctx).isEmpty()) {
            val opciones = FirebaseOptions.Builder()
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .build()
            FirebaseApp.initializeApp(ctx.applicationContext, opciones)
        }
        return true
    }

    /** Sesión anónima para que las reglas de Firestore exijan request.auth != null. Bloquea: solo desde el Worker. */
    fun autenticar() {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser != null) return
        try {
            Tasks.await(auth.signInAnonymously(), ESPERA_SEG, TimeUnit.SECONDS)
        } catch (e: Exception) {
            // Si el acceso anónimo no está habilitado se intenta escribir igual (reglas abiertas de prueba)
            Log.w(TAG, "No se pudo iniciar sesión anónima: ${e.message}")
        }
    }

    fun subirCita(c: CitaEntity) {
        val datos = hashMapOf<String, Any?>(
            "folio" to c.folio,
            "pacienteNss" to c.pacienteNss,
            "pacienteNombre" to c.pacienteNombre,
            "doctorNombre" to c.doctorNombre,
            "consultorio" to c.consultorio,
            "fecha" to c.fecha,
            "hora" to c.hora,
            "estado" to c.estado,
            "diagnostico" to c.diagnostico,
            "receta" to c.receta,
            "concluidaEn" to c.concluidaEn,
            "llegadaEn" to c.llegadaEn,
            "llegadaLat" to c.llegadaLat,
            "llegadaLng" to c.llegadaLng,
            "creadoEn" to c.creadoEn,
            "actualizadoEn" to System.currentTimeMillis()
        )
        val tarea = FirebaseFirestore.getInstance().collection("citas").document(c.folio)
            .set(datos, SetOptions.merge())
        Tasks.await(tarea, ESPERA_SEG, TimeUnit.SECONDS)
        Log.d(TAG, "Cita ${c.folio} sincronizada (${c.estado})")
    }

    fun subirPaciente(p: PacienteEntity) {
        val datos = hashMapOf<String, Any?>(
            "nss" to p.nss,
            "nombre" to p.nombreCompleto,
            "celular" to p.celular,
            "email" to p.email,
            "municipio" to p.municipio,
            "cp" to p.cp,
            "actualizadoEn" to System.currentTimeMillis()
        )
        p.fotoRuta?.let { ruta -> Fotos.aBase64(ruta)?.let { datos["fotoBase64"] = it } }
        val tarea = FirebaseFirestore.getInstance().collection("pacientes").document(p.nss)
            .set(datos, SetOptions.merge())
        Tasks.await(tarea, ESPERA_SEG, TimeUnit.SECONDS)
        Log.d(TAG, "Paciente ${p.nss} sincronizado")
    }
}

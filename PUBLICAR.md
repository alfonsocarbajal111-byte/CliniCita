# CliniCita 2.0: guía para compilar, configurar la nube y publicar

## 0. Abrir y compilar
1. Abre la carpeta `CliniCita` en Android Studio y espera el *Gradle Sync* (descarga WorkManager, Lifecycle y Firebase).
2. Ejecuta las pruebas: clic derecho en `app/src/test/.../ReglasTest.kt` > **Run 'ReglasTest'** (deben salir 8 pruebas en verde; guarda la captura para el reporte).
3. Corre la app en tu teléfono. **Sin configurar Firebase la app funciona igual**: guarda todo en Room y el banner dice "Modo local".

> La base de datos subió a la versión 2 y se agregó una **migración** (no se borran datos al actualizar).

## 1. Nube: Firebase (gratis, plan Spark)
1. Entra a https://console.firebase.google.com > **Agregar proyecto** (ej. `clinicita-6nm61`; desactiva Analytics).
2. **Agregar app > Android**: nombre del paquete `com.ipn.upiicsa.clinicita`. Descarga el `google-services.json` (**no lo metas al proyecto**; solo vas a copiar 3 valores).
3. Copia `secrets.properties.example` a `secrets.properties` (en la raíz de `CliniCita`) y llena:
   - `FIREBASE_PROJECT_ID` = `project_info.project_id`
   - `FIREBASE_APP_ID` = `client[0].client_info.mobilesdk_app_id`
   - `FIREBASE_API_KEY` = `client[0].api_key[0].current_key`
4. **Compilación > Authentication > Comenzar > Anónimo > Habilitar.**
5. **Compilación > Firestore Database > Crear base de datos** (modo producción, ubicación `nam5`). En **Reglas** pega esto y publica:
   ```
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /{coleccion}/{doc} {
         allow read, write: if request.auth != null && coleccion in ['citas', 'pacientes'];
       }
     }
   }
   ```
6. Recompila. El banner verde "✓ Todo sincronizado con la nube" confirma que funciona. En Firestore verás las colecciones `citas` (por folio) y `pacientes` (por NSS, con `fotoBase64`).

**Seguridad de credenciales:** las claves viven en `secrets.properties` (está en `.gitignore`) y llegan al código como `BuildConfig`. Nunca se suben contraseñas ni hashes a la nube. La contraseña del admin ya no aparece en el código: solo se guarda su hash PBKDF2.

## 2. Firma digital y APK de producción
**Opción A (asistente):** *Build > Generate Signed App Bundle or APK > APK > Create new...*
- Guarda el keystore en `CliniCita/keystore/clinicita.jks` (ya está en `.gitignore`), alias `clinicita`, validez de 25 años y tus datos (OU: UPIICSA, O: IPN, L: CDMX, C: MX).
- Destino **release** > Create. El APK queda en `app/release/app-release.apk`.
- **Toma capturas** de la ventana del keystore y de la ventana de firma: son la evidencia del punto 5.2.

**Opción B (automática):** llena `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD` en `secrets.properties` y ejecuta *Build > Build APK(s)* con la variante `release`, o `./gradlew assembleRelease` (sale en `app/build/outputs/apk/release/`).

Verifica la firma: `apksigner verify --print-certs app-release.apk` (captura para el reporte).

⚠ **No pierdas el `.jks` ni sus contraseñas**: sin ellos no puedes publicar actualizaciones. Guárdalos fuera de Git (USB o Drive privado).

## 3. Distribución
1. **GitHub:** *VCS > Share Project on GitHub* (o `git init` y `git push`). Antes del primer commit revisa que **no** aparezcan `secrets.properties`, `*.jks` ni `google-services.json`.
2. **APK:** crea un *Release* en GitHub (`v2.0`) y adjunta `app-release.apk`; ese enlace va en el punto 5.3.
3. **Condición 3 de la rúbrica:** desinstala la versión debug del teléfono antes de instalar `app-release.apk` (las firmas son distintas y Android no deja actualizar una sobre la otra).

## 4. Demo en el pitch (5 min)
1. Paciente > agenda una cita > notificación de confirmación.
2. Activa **Modo Avión** > aparece el banner naranja ✈ > agenda o cancela otra cita: se guarda al instante con la insignia "Pendiente de sincronizar".
3. Quita el Modo Avión > el banner cambia a "Sincronizando..." y luego a "✓ Todo sincronizado"; las insignias pasan a verde. Muestra Firestore en la laptop.
4. Mi perfil > **Tomar foto** (cámara). Niega el permiso una vez para mostrar el diálogo que explica para qué se usa.
5. Si la cita es para hoy: Mis citas > **Registrar mi llegada (GPS)**. En el salón de UPIICSA queda registrada (radio de 500 m) y funciona incluso en Modo Avión. Luego entra como médico y verás "📍 El paciente llegó a las...".
6. Rota el teléfono a mitad de "Agendar cita": se conservan el médico, la fecha y el horario.

> Para probar el GPS en casa, cambia `CLINICA_LAT`/`CLINICA_LNG` en `util/Ubicacion.kt` por tus coordenadas (recuerda regresarlas antes del APK final).

## 5. Matriz de casos de prueba (3 integrantes: mínimo 6)
Ejecútenlas sobre `app-release.apk` en un teléfono físico y sustituyan "Resultado obtenido" por lo que realmente vean, con su captura (Fig. 5.x) o su extracto de Logcat (filtro `CliniCitaSync`).

| ID | Categoría | Caso de prueba | Entrada / condición | Resultado esperado | Estado |
|---|---|---|---|---|---|
| CP-01 | Validación de entradas (U. II/III) | Registro con NSS incompleto | NSS "12345" > Siguiente | Mensaje "El NSS debe tener exactamente 10 dígitos"; no avanza ni inserta | Fig. 5.1 |
| CP-02 | Validación de entradas (U. II/III) | Correo sin '@' en registro o perfil | "juan.correo.com" > Guardar | Alerta de correo inválido; no guarda | Fig. 5.2 |
| CP-03 | Sensores / Hardware (U. III) | Permiso de cámara denegado | Mi perfil > Tomar foto > "No permitir" | No se cierra; diálogo que explica el permiso con botón Permitir/Abrir ajustes | Fig. 5.3 |
| CP-04 | Sensores / Hardware (U. III) | Foto con cámara y check-in GPS | Tomar foto; registrar llegada en UPIICSA | Foto comprimida visible en el perfil; coordenadas y distancia mostradas | Fig. 5.4 |
| CP-05 | Ciclo de vida (U. I) | Rotación en Agendar cita | Elegir médico y fecha > rotar > cambiar de app y volver | Médico, fecha y horario se conservan | Fig. 5.5 |
| CP-06 | Modo Avión (U. IV) | Agendar sin conexión | Modo Avión > agendar cita | Guardado en Room al instante, banner naranja e insignia "Pendiente" | Fig. 5.6 |
| CP-07 | Sincronización (U. IV) | Reconexión y despacho de la cola | Quitar Modo Avión | La cita aparece en Firestore y la insignia cambia a verde | Fig. 5.7 + Logcat |
| CP-08 | Ciclo de vida: **FALLIDO > corregido** | Rotación en la versión 1.0 | Elegir médico y fecha > rotar | **v1.0: se perdía la selección** (vistas sin ID y estado guardado en la Activity). **Corrección:** `AgendarViewModel` + `SavedStateHandle` e IDs fijos en los campos | Fig. 5.8 (antes/después) |

## 6. Bitácora de auditoría de IA (punto 2.3), para completar
| Módulo generado con IA | Qué se revisó | Problema encontrado / ajuste | Cómo se validó |
|---|---|---|---|
| `viewmodel/*` (MVVM) | Que la Activity no llame a Room directamente | | CP-05, CP-08 |
| `sync/SincronizacionWorker`, `Nube` | Que no se suban hashes ni contraseñas y que reintente sin red | | CP-06, CP-07, Logcat |
| `util/Ubicacion` | Fórmula de Haversine y radio de 500 m | | `ReglasTest.gps_distanciaHaversine` |
| `util/Fotos` | Compresión y rotación EXIF | | CP-04 |
| `AppDatabase.MIGRACION_1_2` | Que no se pierdan datos al actualizar | | Instalar v2 sobre v1 (debug) |

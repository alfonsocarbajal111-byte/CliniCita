# CliniCita (Android)

Versión Android de CliniCita: citas médicas para pacientes, médicos y administración.
**Offline-First:** los datos viven en el teléfono (Room, fuente única de verdad) y se sincronizan con
Cloud Firestore mediante una cola (WorkManager) cuando hay internet. Funciona completa en Modo Avión.

Para compilar, configurar Firebase, firmar el APK y la matriz de pruebas, consulta **PUBLICAR.md**.

## Cuentas de demostración (solo para evaluación; ya no se muestran en la app)
| Rol | Usuario | Contraseña |
|---|---|---|
| Paciente | NSS 1234567890 | Paciente#2026 |
| Médico | Cédula 12345678 | Doctor#2026 |
| Administrador | admin | Admin#2026 |

El médico con cédula 11223344 queda "pendiente de validar" para probar la validación desde Administración.

## Arquitectura: MVVM + Repository
```
ui/ (Activities = Vista)  ->  viewmodel/ (ViewModel + SavedStateHandle)  ->  data/ClinicaRepository
                                                                              |-> Room (AppDatabase, DAOs)
                                                                              |-> DataStore (sesión)
sync/SincronizacionWorker (WorkManager)  ->  Room (pendientes)  ->  sync/Nube (Firestore)
```
- `ui/`: pantallas armadas por código con ayudantes en BaseActivity; solo dibujan y observan flujos (`repeatOnLifecycle`).
- `viewmodel/`: estado de cada pantalla; sobrevive a la rotación y al cierre del proceso.
- `data/`: Room (Entidades, DAOs, migración 1→2), DataStoreManager y ClinicaRepository (reglas de negocio).
- `sync/`: Firebase (Firestore + Auth anónima) y el Worker de la cola de sincronización.
- `util/`: Validaciones, Horarios, Seguridad (PBKDF2), Notificaciones, Formato, Red (Modo Avión), Ubicacion (GPS) y Fotos (cámara).

## Hardware y permisos en tiempo de ejecución
- **Cámara:** foto de perfil (FileProvider + compresión a 640 px). Si el permiso se niega, la app explica para qué se usa y ofrece abrir Ajustes.
- **GPS:** el día de la cita, el paciente registra su llegada; se acepta a 500 m o menos de la clínica. Funciona en Modo Avión.
- **Notificaciones:** confirmación y recordatorios 24 h y 1 h antes.
- **Red:** un banner indica el Modo Avión o la falta de conexión y cuántos cambios esperan sincronizarse.

## Reglas de negocio implementadas
- Registro del paciente en 2 pasos; NSS (10 dígitos), CURP (18) y correo únicos; celular de 10 dígitos; contraseña fuerte.
- Contraseñas con hash PBKDF2 + sal (nunca en texto plano).
- Citas desde 2 días después de hoy; franjas de 09:00 a 14:00 (30 min; 15 min si el paciente ya tuvo una consulta).
- Horario ocupado se rechaza dentro de una transacción (control de concurrencia).
- Cancelar o reprogramar solo con 4 horas de anticipación o más.
- Un médico solo ve y atiende sus propias citas, y solo el día de la cita.
- El expediente (diagnóstico y receta) no se puede modificar al concluir la consulta.
- Un médico solo aparece para los pacientes cuando el administrador lo valida y le asigna consultorio.
- No se elimina un consultorio con médicos vinculados ni se da de baja a un médico con citas activas.
- Notificaciones: confirmación al agendar y recordatorios 24 h y 1 h antes.

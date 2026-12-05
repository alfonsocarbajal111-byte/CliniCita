package com.ipn.upiicsa.clinicita.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ipn.upiicsa.clinicita.R
import com.ipn.upiicsa.clinicita.data.CitaEntity
import com.ipn.upiicsa.clinicita.ui.MainActivity
import java.time.ZoneId

object Notificaciones {
    private const val CANAL_ID = "canal_citas"
    const val EXTRA_ID = "EXTRA_NOTIF_ID"
    const val EXTRA_TITULO = "EXTRA_NOTIF_TITULO"
    const val EXTRA_TEXTO = "EXTRA_NOTIF_TEXTO"

    fun crearCanal(ctx: Context) {
        val canal = NotificationChannel(
            CANAL_ID, "Citas médicas", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Confirmaciones y recordatorios de tus citas" }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    /** En Android 13+ hay que pedir POST_NOTIFICATIONS en tiempo de ejecución. */
    fun tienePermiso(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // se verifica con tienePermiso()
    fun mostrar(ctx: Context, id: Int, titulo: String, texto: String) {
        if (!tienePermiso(ctx)) return
        crearCanal(ctx)
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notificacion = NotificationCompat.Builder(ctx, CANAL_ID)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, notificacion)
    }

    fun mostrarCitaAgendada(ctx: Context, c: CitaEntity) {
        mostrar(
            ctx, (c.id * 10).toInt(), "Cita agendada",
            "${c.doctorNombre} · ${Formato.fechaCorta(c.fecha)} a las ${c.hora} · ${c.consultorio}. Folio ${c.folio}"
        )
    }

    // ---- Recordatorios: 24 h y 1 h antes (AlarmManager inexacto, sin permisos especiales) ----

    private fun pendiente(ctx: Context, codigo: Int, titulo: String?, texto: String?): PendingIntent {
        val intent = Intent(ctx, RecordatorioCitaReceiver::class.java).apply {
            putExtra(EXTRA_ID, codigo)
            putExtra(EXTRA_TITULO, titulo)
            putExtra(EXTRA_TEXTO, texto)
        }
        return PendingIntent.getBroadcast(
            ctx, codigo, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun programarRecordatorios(ctx: Context, c: CitaEntity) {
        val alarmas = ctx.getSystemService(AlarmManager::class.java)
        val momento = Horarios.fechaHora(c.fecha, c.hora)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val ahora = System.currentTimeMillis()
        val avisos = listOf(24L to "mañana", 1L to "en 1 hora")

        avisos.forEachIndexed { i, (horas, cuando) ->
            val disparo = momento - horas * 3_600_000L
            if (disparo > ahora) {
                val codigo = (c.id * 10).toInt() + 1 + i
                alarmas.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, disparo,
                    pendiente(
                        ctx, codigo, "Recordatorio de cita",
                        "Tu cita con ${c.doctorNombre} es $cuando (${c.hora} hrs, ${c.consultorio}). Folio ${c.folio}"
                    )
                )
            }
        }
    }

    fun cancelarRecordatorios(ctx: Context, citaId: Long) {
        val alarmas = ctx.getSystemService(AlarmManager::class.java)
        for (i in 0..1) {
            val pi = pendiente(ctx, (citaId * 10).toInt() + 1 + i, null, null)
            alarmas.cancel(pi)
            pi.cancel()
        }
    }
}

/** Se ejecuta cuando vence una alarma de recordatorio. */
class RecordatorioCitaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val titulo = intent.getStringExtra(Notificaciones.EXTRA_TITULO) ?: return
        val texto = intent.getStringExtra(Notificaciones.EXTRA_TEXTO) ?: return
        Notificaciones.mostrar(context, intent.getIntExtra(Notificaciones.EXTRA_ID, 0), titulo, texto)
    }
}

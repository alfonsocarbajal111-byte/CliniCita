package com.ipn.upiicsa.clinicita.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

/** Cámara: archivo temporal para la foto, compresión (máx. 640 px, JPEG 75 %) y conversión para la nube. */
object Fotos {

    private const val LADO_MAXIMO = 640
    private const val CALIDAD_JPEG = 75

    /** Archivo temporal en caché compartido con la app de cámara mediante FileProvider. */
    fun uriTemporal(ctx: Context): Uri {
        val carpeta = File(ctx.cacheDir, "fotos").apply { mkdirs() }
        val archivo = File(carpeta, "captura_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", archivo)
    }

    /**
     * Lee la foto tomada, la gira según EXIF, la reduce y la guarda en almacenamiento interno.
     * Devuelve la ruta final o null si no se pudo leer. Llamar fuera del hilo principal.
     */
    fun comprimirYGuardar(ctx: Context, origen: Uri, pacienteId: Long): String? {
        val resolver = ctx.contentResolver
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(origen)?.use { BitmapFactory.decodeStream(it, null, limites) } ?: return null
        if (limites.outWidth <= 0 || limites.outHeight <= 0) return null

        var muestra = 1
        while (maxOf(limites.outWidth, limites.outHeight) / (muestra * 2) >= LADO_MAXIMO) muestra *= 2
        val opciones = BitmapFactory.Options().apply { inSampleSize = muestra }
        var bmp = resolver.openInputStream(origen)?.use { BitmapFactory.decodeStream(it, null, opciones) } ?: return null

        val giro = resolver.openInputStream(origen)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val escala = LADO_MAXIMO.toFloat() / maxOf(bmp.width, bmp.height)
        if (giro != 0f || escala < 1f) {
            val m = Matrix().apply {
                if (escala < 1f) postScale(escala, escala)
                if (giro != 0f) postRotate(giro)
            }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }

        val carpeta = File(ctx.filesDir, "fotos").apply { mkdirs() }
        val destino = File(carpeta, "perfil_${pacienteId}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(destino).use { bmp.compress(Bitmap.CompressFormat.JPEG, CALIDAD_JPEG, it) }

        // Borra fotos anteriores del mismo paciente para no acumular archivos
        carpeta.listFiles { f -> f.name.startsWith("perfil_${pacienteId}_") && f != destino }?.forEach { it.delete() }
        File(ctx.cacheDir, "fotos").listFiles()?.forEach { it.delete() }
        return destino.absolutePath
    }

    /** La foto comprimida (~40-80 KB) se manda a Firestore como texto Base64. */
    fun aBase64(ruta: String): String? {
        val archivo = File(ruta)
        if (!archivo.exists()) return null
        return Base64.encodeToString(archivo.readBytes(), Base64.NO_WRAP)
    }

    fun cargar(ruta: String?): Bitmap? =
        ruta?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
}

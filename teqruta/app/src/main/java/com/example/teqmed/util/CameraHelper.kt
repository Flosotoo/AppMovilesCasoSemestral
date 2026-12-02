package com.example.teqmed.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

// Genera URIs seguras dentro del almacenamiento interno privado vía FileProvider
// exclusivamente para comprobantes de peaje, verificando permisos y decodificando miniaturas de forma segura.

object CameraHelper {

    fun tienePermisoCamara(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun crearUriTemporal(context: Context, prefijo: String = "peaje_"): Uri {
        val tempFile = File.createTempFile(prefijo, ".jpg", context.cacheDir).apply {
            createNewFile()
            deleteOnExit()
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
    }

    /**
     * Comprime la foto del ticket a un JPEG chico (lado mayor ~800 px) y lo devuelve en Base64,
     * para enviarlo al servidor junto al peaje. Devuelve null si no se puede leer la foto.
     */
    fun comprimirABase64(context: Context, uriString: String, ladoMaximo: Int = 800, calidad: Int = 60): String? {
        return try {
            val uri = Uri.parse(uriString)
            // 1. Lee solo el tamano para calcular cuanto reducir al decodificar
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
            var muestra = 1
            while (limites.outWidth / (muestra * 2) >= ladoMaximo || limites.outHeight / (muestra * 2) >= ladoMaximo) {
                muestra *= 2
            }
            // 2. Decodifica reducida y comprime a JPEG
            val opciones = BitmapFactory.Options().apply { inSampleSize = muestra }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opciones)
            } ?: return null
            val salida = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, calidad, salida)
            Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    /** Convierte la foto en Base64 (venida del servidor) en una imagen para mostrar. */
    fun bitmapDesdeBase64(base64: String): ImageBitmap? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    fun cargarBitmapDesdeUri(context: Context, uriString: String): ImageBitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val options = BitmapFactory.Options().apply {
                inSampleSize = 2
            }
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream, null, options)?.asImageBitmap()
            }
        } catch (_: Exception) {
            null
        }
    }
}

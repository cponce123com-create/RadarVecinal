package pe.miradar.vecinal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copia la foto como un JPEG nuevo: más liviano y sin los datos ocultos (GPS,
 * modelo, hora) que delatarían dónde vive quien denuncia.
 */
class PhotoPreparer(private val context: Context) {

    suspend fun prepare(source: Uri): File = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(source) { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) throw IOException("No se pudo leer la foto.")

        // Se carga ya reducida para no agotar la memoria en teléfonos modestos.
        val options = BitmapFactory.Options().apply {
            inSampleSize = Integer.highestOneBit(max(1, longest / MAX_SIDE))
        }
        val bitmap = open(source) { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("No se pudo leer la foto.")
        val degrees = open(source) { ExifInterface(it).rotationDegrees }

        val scale = minOf(1f, MAX_SIDE.toFloat() / max(bitmap.width, bitmap.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees.toFloat())
        }
        val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)

        val folder = File(context.filesDir, "pendientes").apply { mkdirs() }
        File(folder, "${UUID.randomUUID()}.jpg").also { file ->
            file.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        }
    }

    private fun <T> open(source: Uri, read: (java.io.InputStream) -> T): T =
        context.contentResolver.openInputStream(source)?.use(read)
            ?: throw IOException("No se pudo abrir la foto.")

    private companion object {
        const val MAX_SIDE = 1600
    }
}

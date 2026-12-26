package com.kartolika.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.kartolika.app.domain.model.MarkerPhoto
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Локальное хранилище фото меток: filesDir/markers/<markerId>/.
 * Полное фото копируется как есть, миниатюра — 256px JPEG с учётом EXIF-поворота.
 */
class ImageStorage(private val context: Context) {

    companion object {
        const val MAX_PHOTOS_PER_MARKER = 5
        private const val THUMB_SIZE = 256
        /** Полное фото перед загрузкой в облако ужимаем до длинной стороны 2048px, JPEG 85. */
        private const val UPLOAD_MAX_SIDE = 2048
        private const val UPLOAD_QUALITY = 85
        private const val TAG = "ImageStorage"
    }

    /** Копирует выбранные фото в filesDir, генерирует миниатюры. Сбой одного фото не рушит остальные. */
    fun persistPickedPhotos(markerId: String, uris: List<String>): List<MarkerPhoto> {
        Log.d(TAG, "persistPickedPhotos: пришло URI = ${uris.size}, markerId=$markerId")
        val dir = File(context.filesDir, "markers/$markerId").apply { mkdirs() }
        val result = mutableListOf<MarkerPhoto>()

        for ((index, uriString) in uris.take(MAX_PHOTOS_PER_MARKER).withIndex()) {
            try {
                val uri = Uri.parse(uriString)
                val fullFile = File(dir, "$index.jpg")
                val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                    fullFile.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
                if (!copied) {
                    Log.e(TAG, "photo[$index]: openInputStream вернул null для $uriString")
                    continue
                }
                val sizeBytes = fullFile.length()
                if (sizeBytes == 0L) {
                    Log.e(TAG, "photo[$index]: файл пустой после копирования")
                    continue
                }

                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(fullFile.absolutePath, opts)
                val width = opts.outWidth.coerceAtLeast(0)
                val height = opts.outHeight.coerceAtLeast(0)

                val thumbPath = createThumbnail(fullFile, dir, index)

                Log.d(
                    TAG,
                    "photo[$index]: OK ${sizeBytes}Б ${width}x$height, " +
                            "full=${fullFile.absolutePath}, thumb=$thumbPath",
                )

                result += MarkerPhoto(
                    path = fullFile.absolutePath,
                    thumbPath = thumbPath,
                    width = width,
                    height = height,
                )
            } catch (e: Exception) {
                Log.e(TAG, "photo[$index]: исключение при копировании: $uriString", e)
            }
        }
        Log.d(TAG, "persistPickedPhotos: сохранено ${result.size} из ${uris.size}")
        return result
    }

    /**
     * Готовит фото к загрузке в облако: полное — пережатое (длинная сторона до
     * 2048px, JPEG 85, EXIF-поворот применён), миниатюра — байты локального файла
     * как есть. Возвращает null, если локальный файл недоступен.
     */
    suspend fun readForUpload(photoPath: String?, thumbPath: String?): Pair<ByteArray, ByteArray>? {
        val src = photoPath?.let(::File) ?: return null
        if (!src.exists()) return null
        return withContext(Dispatchers.IO) { readForUploadOnIo(src, thumbPath) }
    }

    private fun readForUploadOnIo(src: File, thumbPath: String?): Pair<ByteArray, ByteArray>? {
        if (!src.exists()) return null
        val raw = decodeMaxSide(src, UPLOAD_MAX_SIDE) ?: return null
        val rotated = applyExifRotation(src, raw)
        if (rotated !== raw) raw.recycle()
        val full = ByteArrayOutputStream().also {
            rotated.compress(Bitmap.CompressFormat.JPEG, UPLOAD_QUALITY, it)
        }.toByteArray()
        rotated.recycle()
        val thumb = thumbPath?.let(::File)?.takeIf { it.exists() }?.readBytes() ?: full
        Log.d(TAG, "readForUpload: full=${full.size}Б, thumb=${thumb.size}Б (${src.name})")
        return full to thumb
    }

    fun deleteMarkerPhotos(markerId: String) {
        File(context.filesDir, "markers/$markerId").deleteRecursively()
    }

    /** Локальные файлы фото метки (контракт имён — как в persistPickedPhotos). */
    fun photoFile(markerId: String, index: Int): File =
        File(File(context.filesDir, "markers/$markerId"), "$index.jpg")

    fun thumbFile(markerId: String, index: Int): File =
        File(File(context.filesDir, "markers/$markerId"), "${index}_thumb.jpg")

    private fun createThumbnail(source: File, dir: File, index: Int): String? {
        val bitmap = decodeSampled(source, THUMB_SIZE) ?: return null
        val rotated = applyExifRotation(source, bitmap)
        val out = File(dir, "${index}_thumb.jpg")
        out.outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        rotated.recycle()
        return out.absolutePath
    }

    private fun decodeSampled(source: File, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(source.absolutePath, decodeOpts)
    }

    /** Декодирует файл так, чтобы длинная сторона не превышала maxSide. */
    private fun decodeMaxSide(source: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(source.absolutePath, opts)
    }

    /** Поворачивает миниатюру по EXIF, иначе фото с камеры будут на боку. */
    private fun applyExifRotation(source: File, bitmap: Bitmap): Bitmap {
        val orientation = try {
            ExifInterface(source.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
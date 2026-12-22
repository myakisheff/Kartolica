package com.kartolika.app.data.local

import android.os.Handler
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.kartolika.app.data.local.MapThumbnailStorage.findFirst
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale

/**
 * Миниатюры карт: снимок MapView через PixelCopy -> центральный квадрат -> JPEG.
 *
 * Файл хранится только локально: filesDir/thumbnails/<mapId>.jpg. Путь выводится
 * из mapId, поэтому в БД ничего дополнительно хранить не нужно и схема Room
 * не меняется (без миграций). Миниатюра создаётся/обновляется при открытии карты.
 */
object MapThumbnailStorage {

    private const val THUMBNAIL_SIZE = 512

    fun fileFor(context: Context, mapId: String): File =
        File(File(context.filesDir, "thumbnails"), "$mapId.jpg")

    /**
     * Снимает текущее содержимое карты (view) в Bitmap. View должен быть
     * приаттачен к окну и отрисован — вызывать после mapReady и загрузки тайлов.
     *
     * Важно: перегрузка PixelCopy.request(View, ...) появилась только в API 29,
     * поэтому ищем SurfaceView внутри MapView (MapKit рендерит в него) и снимаем
     * с него; если вместо SurfaceView используется TextureView — берём getBitmap().
     */
    suspend fun captureBitmap(view: View): Bitmap? =
        suspendCancellableCoroutine { cont ->
            if (view.width == 0 || view.height == 0) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val surfaceView = view.findFirst(SurfaceView::class.java)
            if (surfaceView != null) {
                copyFromSurfaceView(surfaceView) { cont.resume(it) }
                return@suspendCancellableCoroutine
            }
            val textureView = view.findFirst(TextureView::class.java)
            if (textureView != null) {
                cont.resume(textureView.bitmap)
                return@suspendCancellableCoroutine
            }
            cont.resume(null)
        }

    private fun copyFromSurfaceView(
        surfaceView: SurfaceView,
        onResult: (Bitmap?) -> Unit,
    ) {
        val bitmap = try {
            createBitmap(
                surfaceView.width.coerceAtLeast(1),
                surfaceView.height.coerceAtLeast(1)
            )
        } catch (t: Throwable) {
            onResult(null)
            return
        }
        try {
            PixelCopy.request(
                surfaceView,
                bitmap,
                { result ->
                    onResult(if (result == PixelCopy.SUCCESS) bitmap else null)
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (t: Throwable) {
            onResult(null)
        }
    }

    /** Первый в поддереве view заданного типа (рекурсивно). */
    private fun <T : View> View.findFirst(clazz: Class<T>): T? {
        if (clazz.isInstance(this)) return clazz.cast(this)
        if (this is ViewGroup) {
            for (i in 0 until childCount) {
                getChildAt(i).findFirst(clazz)?.let { return it }
            }
        }
        return null
    }

    /**
     * Вырезает центральный квадрат снимка, уменьшает до THUMBNAIL_SIZE
     * и сохраняет в JPEG. Вызывать с Dispatchers.IO (внутри уже IO).
     */
    suspend fun saveSquare(context: Context, mapId: String, source: Bitmap): File? =
        withContext(Dispatchers.IO) {
            try {
                val side = minOf(source.width, source.height)
                if (side == 0) return@withContext null
                val left = (source.width - side) / 2
                val top = (source.height - side) / 2
                var square = Bitmap.createBitmap(source, left, top, side, side)
                if (square.width != THUMBNAIL_SIZE) {
                    val scaled = square.scale(THUMBNAIL_SIZE, THUMBNAIL_SIZE)
                    square.recycle()
                    square = scaled
                }
                val file = fileFor(context, mapId)
                file.parentFile?.mkdirs()
                FileOutputStream(file).use { out ->
                    square.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                square.recycle()
                file
            } catch (t: Throwable) {
                null
            }
        }
}
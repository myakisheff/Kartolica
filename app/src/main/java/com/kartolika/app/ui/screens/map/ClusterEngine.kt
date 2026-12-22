package com.kartolika.app.ui.screens.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.kartolika.app.domain.model.MapMarkerModel
import com.yandex.mapkit.geometry.Point

/**
 * Результат кластеризации: одиночная метка (size = 1) или группа меток,
 * схлопнутых в одну точку с центром масс (isCluster = true).
 */
data class Cluster(
    val id: String,
    val lat: Double,
    val lng: Double,
    val size: Int,
    val isCluster: Boolean,
    val memberIds: List<String>,
)

/**
 * Сеточная кластеризация меток (раздел 2.10).
 *
 * MapKit lite не включает штатную кластеризацию (ClusterizedPlacemarkCollection —
 * только в Pro-версии), поэтому она реализована на клиенте: экран делится на
 * ячейки фиксированного размера в пикселях, все метки, попавшие в одну ячейку,
 * рисуются как один кластер с числом.
 *
 * Чистая Kotlin-логика без состояния — легко замеряется и тестируется.
 */
object ClusterEngine {

    /**
     * Размер ячейки в градусах для текущего зума: длина градуса по горизонтали
     * (на экваторе), умноженная на долю экрана, приходящуюся на ячейку
     * (gridPx / screenPx). Ячейка сохраняет визуальный размер ~64 dp при любом зуме.
     */
    fun cellSizeDeg(zoom: Double, gridPx: Int = 64, screenPx: Int = 1080): Double {
        if (zoom <= 0) return 360.0
        return 360.0 / Math.pow(2.0, zoom) * (gridPx.toDouble() / screenPx)
    }

    /**
     * Кластеризация реальных меток. Ключ ячейки детерминированный —
     * кластеры стабильны между пересчётами на одном зуме, пул плейсмарков
     * переиспользует иконки.
     */
    fun cluster(markers: List<MapMarkerModel>, zoom: Double, gridPx: Int = 64): List<Cluster> {
        if (markers.isEmpty()) return emptyList()
        val cell = cellSizeDeg(zoom, gridPx)
        val buckets = LinkedHashMap<String, MutableList<MapMarkerModel>>()
        for (m in markers) {
            buckets.getOrPut(cellKey(m.lat, m.lng, cell)) { mutableListOf() }.add(m)
        }
        val result = ArrayList<Cluster>(buckets.size)
        for ((key, group) in buckets) {
            if (group.size == 1) {
                val m = group[0]
                result += Cluster("m:${m.id}", m.lat, m.lng, 1, false, listOf(m.id))
            } else {
                var latSum = 0.0
                var lngSum = 0.0
                for (m in group) {
                    latSum += m.lat
                    lngSum += m.lng
                }
                result += Cluster(
                    id = "c:$key",
                    lat = latSum / group.size,
                    lng = lngSum / group.size,
                    size = group.size,
                    isCluster = true,
                    memberIds = group.map { it.id },
                )
            }
        }
        return result
    }

    /**
     * Вариант для бенчмарка: кластеризация произвольного набора точек
     * без объектов домена. Тот же алгоритм, оптимизированный по памяти
     * (суммы вместо списков).
     */
    fun clusterPoints(points: List<Point>, zoom: Double, gridPx: Int = 64): List<Cluster> {
        if (points.isEmpty()) return emptyList()
        val cell = cellSizeDeg(zoom, gridPx)
        val sums = HashMap<String, Pair<Double, Double>>() // ключ -> (latSum, lngSum)
        val counts = HashMap<String, Int>()
        for (p in points) {
            val key = cellKey(p.latitude, p.longitude, cell)
            val cur = sums[key]
            sums[key] = if (cur == null) {
                Pair(p.latitude, p.longitude)
            } else {
                Pair(cur.first + p.latitude, cur.second + p.longitude)
            }
            counts[key] = (counts[key] ?: 0) + 1
        }
        val result = ArrayList<Cluster>(sums.size)
        for ((key, s) in sums) {
            val n = counts.getValue(key)
            result += Cluster("c:$key", s.first / n, s.second / n, n, n > 1, emptyList())
        }
        return result
    }

    private fun cellKey(lat: Double, lng: Double, cell: Double): String {
        val cx = Math.floor(lat / cell).toLong()
        val cy = Math.floor(lng / cell).toLong()
        return "$cx:$cy"
    }
}

/**
 * Иконка кластера: бирюзовый круг с числом меток, растерянный в Bitmap
 * (VectorDrawable MapKit не рисует, см. фикс растрирования пина).
 * Кэшируется по значению счётчика — сотни одинаковых кластеров
 * не пересоздают Bitmap.
 */
object ClusterIconFactory {
    private val cache = mutableMapOf<Int, Bitmap>()

    fun bitmap(count: Int, density: Float): Bitmap {
        cache[count]?.let { return it }
        val sizePx = (56 * density).toInt().coerceAtLeast(24)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Кремовая обводка — читаемость на карте (палитра Картолики)
        paint.color = 0xFFF2EFE9.toInt()
        canvas.drawCircle(cx, cy, sizePx / 2f, paint)
        paint.color = 0xFF2E7D6B.toInt()
        canvas.drawCircle(cx, cy, sizePx / 2f - 2 * density, paint)

        val label = if (count > 99) "99+" else count.toString()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * (if (label.length > 2) 0.32f else 0.40f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, baseline, textPaint)
        cache[count] = bmp
        return bmp
    }
}

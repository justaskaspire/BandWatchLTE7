package com.justaskaspire.bandwatch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import java.util.Locale
import kotlin.math.max

data class PerformanceChartPoint(
    val timestamp: Long,
    val downloadBytesPerSecond: Long,
    val uploadBytesPerSecond: Long
)

/** Compact, offline chart of recent minute-averaged mobile download and upload rates. */
class PerformanceHistoryChart @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    var points: List<PerformanceChartPoint> = emptyList()
        set(value) { field = value.takeLast(60); invalidate() }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x334F6685
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }
    private val downloadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3EDCFF.toInt()
        strokeWidth = 3f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val uploadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3DE29E.toInt()
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF97A9C4.toInt()
        textSize = 10f * resources.displayMetrics.scaledDensity
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val left = 48f * density
        val right = width - 8f * density
        val top = 12f * density
        val bottom = height - 22f * density
        if (right <= left || bottom <= top) return

        val valid = points.takeLast(60)
        val maximum = max(1L, valid.maxOfOrNull {
            max(it.downloadBytesPerSecond, it.uploadBytesPerSecond)
        } ?: 1L).toDouble()
        for (i in 0..3) {
            val y = top + (bottom - top) * i / 3f
            canvas.drawLine(left, y, right, y, gridPaint)
            val rate = maximum * (3 - i) / 3.0
            canvas.drawText(formatAxis(rate.toLong()), 0f, y + textPaint.textSize / 3f, textPaint)
        }
        if (valid.isEmpty()) {
            canvas.drawText("Waiting for performance samples…", left, (top + bottom) / 2f, textPaint)
            return
        }
        if (valid.size > 1) {
            val step = (right - left) / (valid.size - 1).toFloat()
            drawSeries(canvas, valid, left, bottom, step, maximum, true, downloadPaint)
            drawSeries(canvas, valid, left, bottom, step, maximum, false, uploadPaint)
        } else {
            val p = valid.first()
            canvas.drawCircle((left + right) / 2f, yFor(p.downloadBytesPerSecond.toDouble(), top, bottom, maximum), 4f * density, downloadPaint)
            canvas.drawCircle((left + right) / 2f, yFor(p.uploadBytesPerSecond.toDouble(), top, bottom, maximum), 3f * density, uploadPaint)
        }
        canvas.drawText("60 min ago", left, height.toFloat() - 4f, textPaint)
        val now = "Now"
        canvas.drawText(now, right - textPaint.measureText(now), height.toFloat() - 4f, textPaint)
    }

    private fun drawSeries(
        canvas: Canvas,
        values: List<PerformanceChartPoint>,
        left: Float,
        bottom: Float,
        step: Float,
        maximum: Double,
        download: Boolean,
        paint: Paint
    ) {
        val top = 12f * resources.displayMetrics.density
        for (i in 1 until values.size) {
            val a = if (download) values[i - 1].downloadBytesPerSecond else values[i - 1].uploadBytesPerSecond
            val b = if (download) values[i].downloadBytesPerSecond else values[i].uploadBytesPerSecond
            canvas.drawLine(
                left + (i - 1) * step, yFor(a.toDouble(), top, bottom, maximum),
                left + i * step, yFor(b.toDouble(), top, bottom, maximum), paint
            )
        }
    }

    private fun yFor(value: Double, top: Float, bottom: Float, maximum: Double): Float =
        bottom - (value.coerceAtLeast(0.0) / maximum).toFloat().coerceIn(0f, 1f) * (bottom - top)

    private fun formatAxis(value: Long): String = when {
        value >= 1024L * 1024L -> String.format(Locale.US, "%.1fM", value / (1024.0 * 1024.0))
        value >= 1024L -> String.format(Locale.US, "%.0fK", value / 1024.0)
        else -> value.toString()
    }
}

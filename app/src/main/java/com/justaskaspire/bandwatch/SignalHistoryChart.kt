package com.justaskaspire.bandwatch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

data class SignalHistoryPoint(val timestamp: Long, val band: String, val rsrp: Int)

/** Lightweight, offline RSRP history chart. */
class SignalHistoryChart @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    var points: List<SignalHistoryPoint> = emptyList()
        set(value) { field = value; invalidate() }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x334F6685
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 3f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF97A9C4.toInt()
        textSize = 10f * resources.displayMetrics.scaledDensity
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 42f * resources.displayMetrics.density
        val right = width - 10f * resources.displayMetrics.density
        val top = 14f * resources.displayMetrics.density
        val bottom = height - 24f * resources.displayMetrics.density
        if (right <= left || bottom <= top) return

        val minDbm = -125f
        val maxDbm = -70f
        for (i in 0..3) {
            val y = top + (bottom - top) * i / 3f
            canvas.drawLine(left, y, right, y, gridPaint)
            val value = (maxDbm - (maxDbm - minDbm) * i / 3f).toInt()
            canvas.drawText(value.toString(), 0f, y + textPaint.textSize / 3f, textPaint)
        }
        val valid = points.filter { it.rsrp in -160..0 }.takeLast(120)
        if (valid.isEmpty()) {
            canvas.drawText("Waiting for signal samples…", left, (top + bottom) / 2f, textPaint)
            return
        }
        if (valid.size == 1) {
            val y = yFor(valid[0].rsrp.toFloat(), top, bottom, minDbm, maxDbm)
            dotPaint.color = colorFor(valid[0].band)
            canvas.drawCircle((left + right) / 2f, y, 4f * resources.displayMetrics.density, dotPaint)
            return
        }

        val xStep = (right - left) / (valid.size - 1).toFloat()
        for (i in 1 until valid.size) {
            val previous = valid[i - 1]
            val current = valid[i]
            linePaint.color = colorFor(current.band)
            val x1 = left + (i - 1) * xStep
            val x2 = left + i * xStep
            val y1 = yFor(previous.rsrp.toFloat(), top, bottom, minDbm, maxDbm)
            val y2 = yFor(current.rsrp.toFloat(), top, bottom, minDbm, maxDbm)
            canvas.drawLine(x1, y1, x2, y2, linePaint)
            dotPaint.color = colorFor(current.band)
            canvas.drawCircle(x2, y2, 3f * resources.displayMetrics.density, dotPaint)
        }
        canvas.drawText("Oldest", left, height.toFloat() - 4f, textPaint)
        val newest = "Newest"
        canvas.drawText(newest, right - textPaint.measureText(newest), height.toFloat() - 4f, textPaint)
    }

    private fun yFor(value: Float, top: Float, bottom: Float, min: Float, max: Float): Float {
        val normalized = ((value.coerceIn(min, max) - min) / (max - min))
        return bottom - normalized * (bottom - top)
    }

    private fun colorFor(band: String): Int =
        if (band == "Band 7") 0xFF2DD682.toInt() else 0xFF2D8BFF.toInt()
}

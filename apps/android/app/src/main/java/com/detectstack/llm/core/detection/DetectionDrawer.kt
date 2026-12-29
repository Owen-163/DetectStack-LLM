package com.detectstack.llm.core.detection

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.detectstack.llm.core.data.model.Detection

/**
 * 检测框绘制工具
 */
object DetectionDrawer {

    private val COLOR_MAP = mapOf(
        "Black_rot" to Color.RED,
        "Downey_mildew" to Color.BLUE,
        "Esca" to Color.parseColor("#FFA500"),
        "Leaf_blight" to Color.GREEN,
        "Healthy" to Color.parseColor("#00FF00")
    )

    private val LABEL_BG_COLOR = Color.parseColor("#CC000000")
    private val DEFAULT_COLOR = Color.WHITE

    fun draw(
        source: Bitmap,
        detections: List<Detection>,
        highlightIndex: Int = -1
    ): Bitmap {
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val boxPaint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            isAntiAlias = true
        }

        val labelPaint = Paint().apply {
            color = Color.WHITE
            textSize = 32f
            isAntiAlias = true
            isFakeBoldText = true
        }

        val labelBgPaint = Paint().apply {
            color = LABEL_BG_COLOR
            style = Paint.Style.FILL
        }

        for ((index, det) in detections.withIndex()) {
            val box = det.toBoundingBox() ?: continue
            val color = if (index == highlightIndex) Color.YELLOW
                else COLOR_MAP[det.className] ?: DEFAULT_COLOR

            boxPaint.color = color
            val rect = RectF(box.x1, box.y1, box.x2, box.y2)
            canvas.drawRect(rect, boxPaint)

            val label = "${det.displayName} ${(det.confidence * 100).toInt()}%"
            val textWidth = labelPaint.measureText(label)
            val textHeight = labelPaint.textSize
            val labelLeft = box.x1
            val labelTop = box.y1 - textHeight - 8f
            val labelRect = RectF(
                labelLeft, labelTop.coerceAtLeast(0f),
                labelLeft + textWidth + 12f, box.y1.coerceAtMost(result.height.toFloat())
            )
            canvas.drawRect(labelRect, labelBgPaint)
            canvas.drawText(label, labelLeft + 6f, labelTop.coerceAtLeast(0f) + textHeight, labelPaint)
        }

        return result
    }

    fun getColorForClass(className: String): Int {
        return COLOR_MAP[className] ?: DEFAULT_COLOR
    }

    fun toJpegBytes(bitmap: Bitmap, quality: Int = 85): ByteArray {
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }

    fun toPngBytes(bitmap: Bitmap): ByteArray {
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return stream.toByteArray()
    }
}

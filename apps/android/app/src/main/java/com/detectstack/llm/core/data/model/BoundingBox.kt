package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * 检测框坐标，对应原始项目中 box 字段 [x1, y1, x2, y2]
 */
data class BoundingBox(
    @SerializedName("x1") val x1: Float,
    @SerializedName("y1") val y1: Float,
    @SerializedName("x2") val x2: Float,
    @SerializedName("y2") val y2: Float
) {
    val width: Float get() = x2 - x1
    val height: Float get() = y2 - y1
    val centerX: Float get() = (x1 + x2) / 2f
    val centerY: Float get() = (y1 + y2) / 2f
}

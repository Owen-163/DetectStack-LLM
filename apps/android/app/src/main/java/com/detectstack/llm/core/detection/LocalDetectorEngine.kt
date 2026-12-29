package com.detectstack.llm.core.detection

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.detectstack.llm.core.data.model.Detection
import com.detectstack.llm.core.data.model.ModelMapping

/**
 * Metadata describing the currently available local detection model.
 */
data class LocalModelInfo(
    val source: String,       // "imported" | "asset" | "none"
    val fileName: String,
    val sizeBytes: Long,
    val labelCount: Int,
    val labelsSource: String  // "imported" | "default" | "dynamic"
)

/**
 * Pluggable interface for on-device object detection engines (e.g., ONNX Runtime).
 *
 * No proprietary model weights are bundled in the open-source APK. Users can either:
 *   1. Import a standard YOLO-format `.onnx` file (and optional `labels.txt`) at runtime via Settings.
 *   2. Place an authorized `best.onnx` under `app/src/main/assets/models/best.onnx` at build time.
 */
interface LocalDetectorEngine {
    fun isModelAvailable(context: Context): Boolean
    fun getModelInfo(context: Context): LocalModelInfo
    suspend fun loadModel(context: Context): Result<Unit>
    suspend fun importModel(context: Context, modelUri: Uri, displayName: String? = null): Result<LocalModelInfo>
    suspend fun importLabels(context: Context, labelsUri: Uri): Result<Int>
    fun clearImportedModel(context: Context)
    suspend fun detect(
        bitmap: Bitmap,
        conf: Float = ModelMapping.DEFAULT_CONF,
        iou: Float = ModelMapping.DEFAULT_IOU
    ): Result<Pair<List<Detection>, Float>>
    fun release()
}

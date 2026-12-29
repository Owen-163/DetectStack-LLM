package com.detectstack.llm.core.detection

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.TensorInfo
import ai.onnxruntime.OnnxJavaType
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.detectstack.llm.core.data.model.Detection
import com.detectstack.llm.core.data.model.ModelMapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer

/**
 * Pluggable ONNX Runtime local detector (supports user-imported `.onnx` or build-time asset).
 *
 * Compatible with standard YOLO-format single-output ONNX tensors of shape:
 *   - `[1, 4 + numClasses, numBoxes]` (YOLOv8/v11 default export)
 *   - `[1, numBoxes, 4 + numClasses]` (transposed export)
 */
class YOLODetector : LocalDetectorEngine {

    companion object {
        private const val MODELS_DIR = "models"
        private const val IMPORTED_MODEL_FILE = "custom.onnx"
        private const val ASSET_MODEL_PATH = "models/best.onnx"
        private const val CACHED_ASSET_MODEL_FILE = "best.onnx"
        private const val LABELS_FILE = "labels.txt"
        private const val PREFS_NAME = "local_model_settings"
        private const val KEY_MODEL_NAME = "imported_model_name"
        private const val INPUT_SIZE = ModelMapping.MODEL_INPUT_SIZE
        private const val ASSET_LABELS_PATH = "models/labels.txt"
    }

    private fun validateModel(session: OrtSession, labels: Int) {
        val input = session.inputInfo.values.singleOrNull()?.info as? TensorInfo
        val output = session.outputInfo.values.singleOrNull()?.info as? TensorInfo
        val expected = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        require(input != null && input.type == OnnxJavaType.FLOAT &&
            input.shape.size == 4 && input.shape.zip(expected).all { (v, e) -> v == e || v < 0 }) {
            "本地检测需要单个 FP32 输入 [1, 3, 640, 640]"
        }
        require(output != null && output.type == OnnxJavaType.FLOAT && output.shape.size == 3) {
            "请使用单输出 FP32 YOLO 模型（不含 NMS）"
        }
        if (output.shape.all { it > 0 }) yoloChannelsFirst(output.shape, labels)
    }

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var loadedModelPath: String? = null
    private var loadedModelMtime: Long = 0L
    private var activeLabels: List<String> = emptyList()

    override fun isModelAvailable(context: Context): Boolean {
        return getImportedModelFile(context).exists() || hasAssetModel(context)
    }

    override fun getModelInfo(context: Context): LocalModelInfo {
        val imported = getImportedModelFile(context)
        val labelsFile = getLabelsFile(context)
        val customLabels = if (labelsFile.exists()) readLabelsFile(labelsFile) else emptyList()
        val bundledLabels = if (!imported.exists() && hasAssetModel(context)) readAssetLabels(context) else emptyList()
        val labelsSource = when {
            customLabels.isNotEmpty() -> "imported"
            bundledLabels.isNotEmpty() -> "asset"
            else -> "dynamic"
        }
        val labelCount = customLabels.ifEmpty { bundledLabels }.size

        if (imported.exists()) {
            val savedName = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MODEL_NAME, IMPORTED_MODEL_FILE) ?: IMPORTED_MODEL_FILE
            return LocalModelInfo(
                source = "imported",
                fileName = savedName,
                sizeBytes = imported.length(),
                labelCount = labelCount,
                labelsSource = labelsSource
            )
        }
        if (hasAssetModel(context)) {
            val len = try {
                context.assets.openFd(ASSET_MODEL_PATH).use { it.length }
            } catch (_: Exception) {
                getCachedAssetModelFile(context).takeIf { it.exists() }?.length() ?: 0L
            }
            return LocalModelInfo(
                source = "asset",
                fileName = "best.onnx (built-in asset)",
                sizeBytes = len,
                labelCount = labelCount,
                labelsSource = labelsSource
            )
        }
        return LocalModelInfo(
            source = "none",
            fileName = "",
            sizeBytes = 0L,
            labelCount = customLabels.size,
            labelsSource = if (customLabels.isNotEmpty()) "imported" else "dynamic"
        )
    }

    override suspend fun loadModel(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val modelFile = resolveActiveModelFile(context)
                ?: return@withContext Result.failure(
                    Exception("未找到本地检测模型。请在「我的 → 设置 → 本地模型管理」导入 .onnx 文件，或在构建时放入 app/src/main/assets/models/best.onnx。")
                )

            val labelsFile = getLabelsFile(context)
            activeLabels = when {
                labelsFile.exists() -> readLabelsFile(labelsFile)
                modelFile == getImportedModelFile(context) -> emptyList()
                else -> readAssetLabels(context)
            }

            if (ortSession != null && loadedModelPath == modelFile.absolutePath && loadedModelMtime == modelFile.lastModified()) {
                return@withContext Result.success(Unit)
            }

            release()
            ortEnv = OrtEnvironment.getEnvironment()
            ortSession = ortEnv!!.createSession(modelFile.absolutePath)
            validateModel(ortSession!!, activeLabels.size)
            loadedModelPath = modelFile.absolutePath
            loadedModelMtime = modelFile.lastModified()
            Result.success(Unit)
        } catch (e: Exception) {
            release()
            Result.failure(Exception("本地模型加载失败: ${e.message}"))
        }
    }

    override suspend fun importModel(context: Context, modelUri: Uri, displayName: String?): Result<LocalModelInfo> =
        withContext(Dispatchers.IO) {
            try {
                val modelDir = ensureModelsDir(context)
                val tmpFile = File(modelDir, "custom.onnx.tmp")
                val target = getImportedModelFile(context)
                context.contentResolver.openInputStream(modelUri)?.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext Result.failure(Exception("无法读取所选模型文件"))

                if (tmpFile.length() < 1024L) {
                    tmpFile.delete()
                    return@withContext Result.failure(Exception("所选文件过小，可能不是有效的 ONNX 模型"))
                }

                // Validate session can actually open before committing
                val env = OrtEnvironment.getEnvironment()
                env.createSession(tmpFile.absolutePath).use { validateModel(it, 0) }

                // Never reuse a previous model's class order, even for the same class count.
                val labels = File(modelDir, LABELS_FILE)
                val backup = File(modelDir, "labels.previous")
                val hadLabels = labels.exists()
                if (hadLabels) Files.move(labels.toPath(), backup.toPath(), ATOMIC_MOVE)
                try {
                    Files.move(tmpFile.toPath(), target.toPath(), ATOMIC_MOVE)
                } catch (e: Exception) {
                    if (hadLabels) Files.move(backup.toPath(), labels.toPath(), ATOMIC_MOVE)
                    throw e
                }
                backup.delete()
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_MODEL_NAME, displayName?.takeIf { it.isNotBlank() } ?: IMPORTED_MODEL_FILE)
                    .apply()

                release() // force reload on next detect
                Result.success(getModelInfo(context))
            } catch (e: Exception) {
                File(ensureModelsDir(context), "custom.onnx.tmp").delete()
                Result.failure(Exception("导入模型失败（请确认文件为兼容的 ONNX 模型）: ${e.message}"))
            }
        }

    override suspend fun importLabels(context: Context, labelsUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                val target = getLabelsFile(context)
                val raw = context.contentResolver.openInputStream(labelsUri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText().removePrefix("\uFEFF")
                }
                    ?: return@withContext Result.failure(Exception("无法读取标签文件"))
                val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                if (lines.isEmpty()) {
                    return@withContext Result.failure(Exception("标签文件为空（请每行填写一个类别名）"))
                }
                require(lines.distinct().size == lines.size) { "标签不能重复" }
                val model = resolveActiveModelFile(context) ?: error("请先导入 ONNX 模型")
                OrtEnvironment.getEnvironment().createSession(model.absolutePath).use {
                    validateModel(it, lines.size)
                }
                val tmp = File(target.parentFile, "labels.tmp")
                tmp.writeText(lines.joinToString("\n"), Charsets.UTF_8)
                Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE)
                activeLabels = lines
                Result.success(lines.size)
            } catch (e: Exception) {
                Result.failure(Exception("导入标签失败: ${e.message}"))
            }
        }

    override fun clearImportedModel(context: Context) {
        release()
        getLabelsFile(context).delete()
        getImportedModelFile(context).delete()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(KEY_MODEL_NAME).apply()
        activeLabels = emptyList()
    }

    override suspend fun detect(
        bitmap: Bitmap,
        conf: Float,
        iou: Float
    ): Result<Pair<List<Detection>, Float>> = withContext(Dispatchers.Default) {
        try {
            val session = ortSession ?: return@withContext Result.failure(Exception("本地模型未加载"))
            val env = ortEnv ?: return@withContext Result.failure(Exception("ONNX 运行时未初始化"))
            val startTime = System.currentTimeMillis()
            preprocessImage(env, bitmap).use { inputTensor ->
                val inputName = session.inputNames.first()
                session.run(mapOf(inputName to inputTensor)).use { results ->
                    val outputTensor = results.first().value as OnnxTensor
                    val shape = outputTensor.info.shape
                    val fb = outputTensor.floatBuffer.duplicate()
                    fb.rewind()
                    val output = FloatArray(fb.remaining())
                    fb.get(output)
                    val detections = postprocess(output, shape, bitmap.width, bitmap.height, conf, iou)
                    val inferenceTime = (System.currentTimeMillis() - startTime).toFloat()
                    Result.success(detections to inferenceTime)
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("本地检测失败: ${e.message}"))
        }
    }

    override fun release() {
        try { ortSession?.close() } catch (_: Exception) {}
        ortSession = null
        ortEnv = null
        loadedModelPath = null
        loadedModelMtime = 0L
    }

    private fun preprocessImage(env: OrtEnvironment, bitmap: Bitmap): OnnxTensor {
        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        resized.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val floatValues = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
        val channelSize = INPUT_SIZE * INPUT_SIZE
        for (i in pixels.indices) {
            val pixel = pixels[i]
            floatValues[i] = ((pixel shr 16) and 0xFF) / 255.0f
            floatValues[i + channelSize] = ((pixel shr 8) and 0xFF) / 255.0f
            floatValues[i + 2 * channelSize] = (pixel and 0xFF) / 255.0f
        }
        if (resized !== bitmap) resized.recycle()
        val shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(floatValues), shape)
    }

    private fun postprocess(
        output: FloatArray,
        shape: LongArray,
        imgWidth: Int,
        imgHeight: Int,
        confThreshold: Float,
        iouThreshold: Float
    ): List<Detection> {
        val channelFirst = yoloChannelsFirst(shape, activeLabels.size)
        val dim1 = shape[1].toInt()
        val dim2 = shape[2].toInt()
        val numClasses = if (channelFirst) dim1 - 4 else dim2 - 4
        val numDetections = if (channelFirst) dim2 else dim1
        val scaleX = imgWidth.toFloat() / INPUT_SIZE
        val scaleY = imgHeight.toFloat() / INPUT_SIZE

        val candidates = mutableListOf<Detection>()
        for (i in 0 until numDetections) {
            var maxConf = 0f
            var maxClassIdx = 0
            for (c in 0 until numClasses) {
                val score = if (channelFirst) output[(c + 4) * numDetections + i] else output[i * dim2 + c + 4]
                if (score > maxConf) {
                    maxConf = score
                    maxClassIdx = c
                }
            }
            if (maxConf < confThreshold) continue
            val cx = if (channelFirst) output[i] else output[i * dim2]
            val cy = if (channelFirst) output[numDetections + i] else output[i * dim2 + 1]
            val w = if (channelFirst) output[2 * numDetections + i] else output[i * dim2 + 2]
            val h = if (channelFirst) output[3 * numDetections + i] else output[i * dim2 + 3]
            val x1 = (cx - w / 2f) * scaleX
            val y1 = (cy - h / 2f) * scaleY
            val x2 = (cx + w / 2f) * scaleX
            val y2 = (cy + h / 2f) * scaleY
            val label = activeLabels.getOrNull(maxClassIdx) ?: "class_$maxClassIdx"
            candidates.add(
                Detection(
                    className = label,
                    confidence = maxConf,
                    box = listOf(
                        x1.coerceIn(0f, imgWidth.toFloat()),
                        y1.coerceIn(0f, imgHeight.toFloat()),
                        x2.coerceIn(0f, imgWidth.toFloat()),
                        y2.coerceIn(0f, imgHeight.toFloat())
                    )
                )
            )
        }
        return nms(candidates, iouThreshold)
    }

    private fun nms(detections: List<Detection>, iouThreshold: Float): List<Detection> {
        if (detections.isEmpty()) return emptyList()
        val sorted = detections.sortedByDescending { it.confidence }
        val result = mutableListOf<Detection>()
        val suppressed = BooleanArray(sorted.size)
        for (i in sorted.indices) {
            if (suppressed[i]) continue
            result.add(sorted[i])
            for (j in i + 1 until sorted.size) {
                if (suppressed[j] || sorted[i].className != sorted[j].className) continue
                if (calculateIoU(sorted[i].box!!, sorted[j].box!!) > iouThreshold) {
                    suppressed[j] = true
                }
            }
        }
        return result
    }

    private fun calculateIoU(box1: List<Float>, box2: List<Float>): Float {
        val x1 = maxOf(box1[0], box2[0])
        val y1 = maxOf(box1[1], box2[1])
        val x2 = minOf(box1[2], box2[2])
        val y2 = minOf(box1[3], box2[3])
        val inter = maxOf(0f, x2 - x1) * maxOf(0f, y2 - y1)
        val area1 = (box1[2] - box1[0]) * (box1[3] - box1[1])
        val area2 = (box2[2] - box2[0]) * (box2[3] - box2[1])
        val union = area1 + area2 - inter
        return if (union > 0f) inter / union else 0f
    }

    private fun ensureModelsDir(context: Context): File {
        val dir = File(context.filesDir, MODELS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun getImportedModelFile(context: Context) = File(ensureModelsDir(context), IMPORTED_MODEL_FILE)
    private fun getCachedAssetModelFile(context: Context) = File(ensureModelsDir(context), CACHED_ASSET_MODEL_FILE)
    @Suppress("DEPRECATION")
    private fun assetVersion(context: Context) =
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime

    private fun getLabelsFile(context: Context) = File(ensureModelsDir(context),
        if (getImportedModelFile(context).exists()) LABELS_FILE else "asset-${assetVersion(context)}.labels.txt")

    private fun readAssetLabels(context: Context): List<String> {
        if (context.assets.list(MODELS_DIR)?.contains("labels.txt") != true) return emptyList()
        val labels = context.assets.open(ASSET_LABELS_PATH).bufferedReader(Charsets.UTF_8).use { it.readLines() }
            .map { it.removePrefix("\uFEFF").trim() }.filter { it.isNotEmpty() }
        return labels
    }

    private fun hasAssetModel(context: Context): Boolean {
        return try {
            context.assets.list(MODELS_DIR)?.contains("best.onnx") == true
        } catch (_: Exception) {
            false
        }
    }

    private fun readLabelsFile(file: File): List<String> {
        return try {
            file.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun resolveActiveModelFile(context: Context): File? {
        val imported = getImportedModelFile(context)
        if (imported.exists()) return imported
        if (hasAssetModel(context)) {
            val cached = getCachedAssetModelFile(context)
            val version = assetVersion(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!cached.exists() || prefs.getLong("cached_asset_version", -1L) != version) {
                val temp = File.createTempFile("bundled-", ".onnx", cached.parentFile)
                try {
                    context.assets.open(ASSET_MODEL_PATH).use { input ->
                        FileOutputStream(temp).use { output -> input.copyTo(output) }
                    }
                    Files.move(temp.toPath(), cached.toPath(), ATOMIC_MOVE)
                    prefs.edit().putLong("cached_asset_version", version).apply()
                } finally {
                    temp.delete()
                }
            }
            return cached
        }
        return null
    }
}

internal fun yoloChannelsFirst(shape: LongArray, labels: Int): Boolean {
    require(shape.size == 3 && shape[0] == 1L && shape[1] > 0 && shape[2] > 0 &&
        shape[1] != shape[2]) { "无法确定 YOLO 输出布局" }
    val first = shape[1] < shape[2]
    val classes = minOf(shape[1], shape[2]) - 4
    require(classes > 0) { "无效的 YOLO 类别通道" }
    require(labels == 0 || classes == labels.toLong()) {
        "模型有 $classes 类，标签有 $labels 行，请按模型顺序导入配套标签"
    }
    return first
}

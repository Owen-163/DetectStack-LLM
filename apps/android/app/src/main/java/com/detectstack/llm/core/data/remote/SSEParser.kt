package com.detectstack.llm.core.data.remote

import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.model.Detection
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.ResponseBody

/**
 * SSE (Server-Sent Events) 流解析器。
 * 使用 Okio BufferedSource 直接读取，避免 BufferedReader 缓冲。
 */
object SSEParser {

    private val gson = Gson()

    fun parse(responseBody: ResponseBody): Flow<SSEEvent> = flow {
        responseBody.use { body ->
            val source = body.source()
            while (true) {
                // Decode a whole UTF-8 line so non-ASCII model output survives chunk boundaries.
                val line = source.readUtf8Line()
                if (line == null) {
                    emit(SSEEvent.Error("连接已断开，未收到完成标志"))
                    break
                }
                if (!line.startsWith("data:")) continue
                val payload = line.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                if (payload == "[DONE]") {
                    emit(SSEEvent.Done)
                    break
                }
                val events: List<SSEEvent> = try {
                    val json = gson.fromJson(payload, JsonObject::class.java)
                    val type = json.get("type")?.asString ?: continue
                    if (type == "ai_diagnosis") {
                        buildList {
                            json.get("thinking")?.asString?.takeIf { it.isNotEmpty() }
                                ?.let { add(SSEEvent.Thinking(it, true)) }
                            add(SSEEvent.AdviceDone(json.get("advice")?.asString.orEmpty()))
                        }
                    } else if (type == "done" && json.get("analysis_status")?.asString == "unavailable") {
                        listOf(SSEEvent.Warning("VIDEO_ADVICE_UNAVAILABLE", "检测统计有效，AI 分析暂不可用"), SSEEvent.Done)
                    } else listOfNotNull(parseEvent(type, json, payload))
                } catch (_: RuntimeException) {
                    listOf(SSEEvent.Error("无法解析服务端事件"))
                }
                // Do not swallow collector exceptions or cancellation.
                for (event in events) emit(event)
                if (events.any { it is SSEEvent.Done || it is SSEEvent.Error }) break
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun parseEvent(type: String, json: JsonObject, jsonStr: String): SSEEvent? {
        return when (type) {
            "detection" -> {
                val detList = try {
                    val arr = json.getAsJsonArray("detections")
                    arr.map { gson.fromJson(it, Detection::class.java) }
                } catch (_: Exception) { emptyList() }
                SSEEvent.DetectionEvent(
                    filename = json.get("filename")?.asString ?: "",
                    originalImageBase64 = json.get("original_image")?.asString ?: "",
                    annotatedImageBase64 = json.get("image")?.asString ?: "",
                    detections = detList,
                    timeMs = json.get("time_ms")?.asFloat ?: 0f
                )
            }
            "thinking" -> SSEEvent.Thinking(
                content = json.get("content")?.asString ?: "",
                done = json.get("done")?.asBoolean ?: false
            )
            "advice_chunk" -> SSEEvent.AdviceChunk(
                content = json.get("content")?.asString ?: ""
            )
            "advice_done" -> SSEEvent.AdviceDone(
                content = json.get("content")?.asString ?: ""
            )
            "info" -> SSEEvent.VideoInfo(
                fps = json.get("fps")?.asFloat ?: 0f,
                totalFrames = json.get("total_frames")?.asInt ?: 0,
                width = json.get("width")?.asInt ?: 0,
                height = json.get("height")?.asInt ?: 0,
                duration = json.get("duration")?.asFloat ?: 0f
            )
            "frame" -> {
                val detList = try {
                    val arr = json.getAsJsonArray("detections")
                    arr.map { gson.fromJson(it, Detection::class.java) }
                } catch (_: Exception) { emptyList() }
                val statsMap = try {
                    val obj = json.getAsJsonObject("stats")
                    obj.entrySet().associate { it.key to it.value.asInt }
                } catch (_: Exception) { emptyMap() }
                SSEEvent.VideoFrame(
                    frameIdx = json.get("frame_idx")?.asInt ?: 0,
                    timestamp = json.get("timestamp")?.asFloat ?: 0f,
                    imageBase64 = json.get("image")?.asString ?: "",
                    detections = detList,
                    timeMs = json.get("time_ms")?.asFloat ?: 0f,
                    progress = json.get("progress")?.asInt ?: 0,
                    stats = statsMap
                )
            }
            "warning" -> SSEEvent.Warning(
                code = json.get("code")?.asString.orEmpty(),
                message = json.get("content")?.asString ?: json.get("message")?.asString ?: "AI 分析暂不可用"
            )
            "error" -> SSEEvent.Error(
                message = json.get("content")?.asString ?: json.get("message")?.asString ?: "未知错误",
                code = json.get("code")?.asString.orEmpty()
            )
            "done" -> SSEEvent.Done
            else -> SSEEvent.Unknown(raw = jsonStr)
        }
    }
}

package com.detectstack.llm.feature.detection

import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * 手机本地语音合成（Android TextToSpeech 引擎）。
 * 完全离线，不依赖电脑后端，断网也能朗读。
 */
class LocalTts(
    private val engine: TextToSpeech?,
    val ready: Boolean,
    val initError: String? = null
) {
    fun speak(text: String): Boolean {
        if (!ready || engine == null) return false
        engine.stop()
        return engine.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "tts_${System.currentTimeMillis()}"
        ) == TextToSpeech.SUCCESS
    }

    fun stop() {
        engine?.stop()
    }
}

@Composable
fun rememberLocalTts(): LocalTts {
    val context = LocalContext.current
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }
    var initError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        var ttsRef: TextToSpeech? = null
        val tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                try {
                    ttsRef?.language = Locale.CHINESE
                } catch (_: Exception) { }
                ready = true
            } else {
                initError = "本地语音引擎初始化失败，请检查手机是否安装了语音合成服务"
            }
        }
        ttsRef = tts
        engine = tts
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    return remember(ready, initError) { LocalTts(engine, ready, initError) }
}

package com.detectstack.llm.core.data.model

import android.content.Context

/** Use the store where released builds actually saved the user's selection. */
object DetectorSettings {
    private const val STORE = "profile_settings"
    private const val KEY = "detection_model"
    const val LOCAL = "本地模型"
    const val REMOTE = "联网模型"
    fun get(context: Context): String =
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString(KEY, null)
            ?: context.getSharedPreferences("model_settings", Context.MODE_PRIVATE).getString(KEY, null)
            ?: REMOTE

    fun set(context: Context, mode: String) {
        require(mode == LOCAL || mode == REMOTE)
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putString(KEY, mode).apply()
    }
}

package com.detectstack.llm.core.data.remote

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 网络模块（手动单例）
 *
 * 当前手机端通过局域网与电脑服务端通信。
 * 默认不内置任何服务器地址、不回连原服务、不自动扫描局域网；
 * 请在「我的 → 设置」中手动填写您的电脑局域网 IP 或服务地址。
 */
object NetworkModule {

    private const val PREFS_NAME = "server_settings"
    private const val KEY_BASE_URL = "server_base_url"

    /** 默认为空（未配置状态），避免默认连接任何私有或原生产地址 */
    const val DEFAULT_BASE_URL = ""

    /** Retrofit 构建占位（拦截器会在未配置时直接拒绝请求并给出清晰提示） */
    private const val UNCONFIGURED_PLACEHOLDER = "http://unconfigured.invalid/"

    @Volatile
    private var currentBaseUrl: String = DEFAULT_BASE_URL

    @Volatile
    private var retrofit: Retrofit? = null

    @Volatile
    private var api: ApiService? = null

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                if (!isConfigured()) {
                    throw IOException("尚未配置局域网服务器地址，请前往「我的 → 设置」手动输入电脑 IP（例如 http://192.168.1.100:7860）")
                }
                chain.proceed(chain.request())
            }
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.NONE
                }
            )
            .build()
    }

    /** APP 启动时加载用户手动保存的服务器地址 */
    fun init(context: Context) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        currentBaseUrl = runCatching {
            normalize(prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL).orEmpty())
        }.getOrDefault(DEFAULT_BASE_URL)
    }

    fun isConfigured(): Boolean = currentBaseUrl.isNotBlank() &&
        (currentBaseUrl.startsWith("http://") || currentBaseUrl.startsWith("https://"))

    fun getBaseUrl(): String = currentBaseUrl

    /** 保存用户手动输入的服务器地址，留空则清除配置 */
    fun setBaseUrl(context: Context, rawUrl: String) {
        val normalized = if (rawUrl.isBlank()) "" else normalize(rawUrl)
        currentBaseUrl = normalized
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, normalized)
            .apply()
        retrofit = null
        api = null
    }

    /**
     * 规范化用户输入：
     * "192.168.1.100"        -> "http://192.168.1.100:7860/"
     * "192.168.1.100:7860"   -> "http://192.168.1.100:7860/"
     * "http://127.0.0.1:7860" -> "http://127.0.0.1:7860/"
     */
    fun normalize(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        val address = if ("://" in value) value else "http://$value"
        val url = address.toHttpUrlOrNull()
        require(url != null && url.username.isEmpty() && url.password.isEmpty() &&
            url.query == null && url.fragment == null && url.encodedPath == "/") {
            "请输入有效的 HTTP 或 HTTPS 服务地址，不包含路径、登录信息或查询参数"
        }
        val authority = address.substringAfter("://").substringBefore('/')
        val explicitPort = authority.substringAfterLast(']').contains(':')
        return if (!url.isHttps && !explicitPort) url.newBuilder().port(7860).build().toString()
            else url.toString()
    }

    val apiService: ApiService
        get() {
            api?.let { return it }
            synchronized(this) {
                api?.let { return it }
                val base = if (isConfigured()) currentBaseUrl else UNCONFIGURED_PLACEHOLDER
                val r = retrofit ?: Retrofit.Builder()
                    .baseUrl(base)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .also { retrofit = it }
                return r.create(ApiService::class.java).also { api = it }
            }
        }
}

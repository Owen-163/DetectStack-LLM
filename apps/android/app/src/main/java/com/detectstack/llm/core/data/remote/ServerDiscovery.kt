package com.detectstack.llm.core.data.remote

/**
 * 局域网自动扫描已在开源脱敏版本中默认禁用，避免后台主动探测内网设备。
 *
 * 当前手机端通过局域网与电脑服务端通信，请在「我的 → 设置」中手动填写电脑 IP。
 */
object ServerDiscovery {
    suspend fun discover(): String? = null
}

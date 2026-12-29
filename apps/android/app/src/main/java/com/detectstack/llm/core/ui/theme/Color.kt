package com.detectstack.llm.core.ui.theme

import androidx.compose.ui.graphics.Color

// ==================== 主色调 - 绿色系（参考 Web 版 #10b981/#059669/#047857） ====================
// Primary Green (亮绿)
val Primary100 = Color(0xFFECFDF5)   // 最浅 - 背景渐变
val Primary200 = Color(0xFFD1FAE5)   // 浅绿 - 背景渐变
val Primary300 = Color(0xFFA7F3D0)   // 中浅 - 背景渐变
val Primary400 = Color(0xFF6EE7B7)   // 边框色 - 呼吸动画
val Primary500 = Color(0xFF10B981)   // 主色 - Web 版 primary
val Primary600 = Color(0xFF059669)   // 深主色 - 渐变
val Primary700 = Color(0xFF047857)   // 最深 - 文字/渐变

// Accent (金色)
val Accent400 = Color(0xFFFBBF24)   // 金色 - Hero 粒子
val Accent500 = Color(0xFFF59E0B)   // 金色 - 标题装饰

// 用于 Light/Dark 主题
val Green80 = Color(0xFFA7F3D0)      // Light 主题 primary (从 Primary300)
val GreenGrey80 = Color(0xFFB0BEC5)
val Teal80 = Color(0xFF80CBC4)

val Green40 = Primary500              // Dark 主题 primary
val GreenGrey40 = Color(0xFF607D8B)
val Teal40 = Primary600               // Dark 主题 tertiary

// ==================== 病害颜色映射 ====================
val BlackRotColor = Color(0xFFDC2626)     // 红色 - 黑腐病 (对应 severity-high)
val DowneyMildewColor = Color(0xFF8B5CF6) // 紫色 - 霜霉病 (对应 Web 版 purple)
val EscaColor = Color(0xFFD97706)         // 琥珀色 - 褐斑病 (对应 Web 版 amber)
val LeafBlightColor = Color(0xFFEA580C)   // 橙色 - 叶枯病 (对应 Web 版 orange)
val HealthyColor = Color(0xFF16A34A)      // 绿色 - 健康

// ==================== 风险等级颜色 ====================
val HighRiskColor = Color(0xFFDC2626)     // severity-high
val MediumRiskColor = Color(0xFFD97706)   // severity-mid
val LowRiskColor = Color(0xFF16A34A)      // severity-low

// ==================== 背景色 ====================
// Light 背景渐变（参考 Web 版 body gradient: 135deg, #ecfdf5, #d1fae5, #a7f3d0）
val GradientStart = Color(0xFFECFDF5)
val GradientMid = Color(0xFFD1FAE5)
val GradientEnd = Color(0xFFA7F3D0)

// Glass 效果色
val GlassWhite = Color(0xFFFFFFFF).copy(alpha = 0.75f)
val GlassWhiteStrong = Color(0xFFFFFFFF).copy(alpha = 0.85f)
val GlassBorder = Color(0xFFFFFFFF).copy(alpha = 0.3f)

// Dark 主题背景
val DarkBackground = Color(0xFF0A1F14)   // 深绿色背景（代替纯黑）
val DarkSurface = Color(0xFF102A1C)       // 卡片表面
val DarkCard = Color(0xFF163D28)          // 强调卡片

// ==================== 状态色 ====================
val SuccessColor = Color(0xFF10B981)
val ErrorColor = Color(0xFFEF4444)
val InfoColor = Color(0xFF3B82F6)
val WarningColor = Color(0xFFF59E0B)

// ==================== 阴影色 ====================
val ShadowGreen = Color(0x1F10B981)  // 绿色阴影
val ShadowBlack = Color(0x1A000000)  // 黑色阴影

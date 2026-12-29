package com.detectstack.llm.core.data.model

/**
 * 类别映射常量，与原始项目 agent.py 中 CLASS_CN 一致
 */
object ModelMapping {

    val CLASS_CN: Map<String, String> = mapOf(
        "Black_rot" to "黑腐病",
        "Downey_mildew" to "霜霉病",
        "Esca" to "褐斑病",
        "Leaf_blight" to "叶枯病",
        "Healthy" to "健康"
    )

    /** 每种病害的特征描述（用于视频分析报告） */
    val DISEASE_DESCRIPTION: Map<String, String> = mapOf(
        "Black_rot" to "高温高湿型病害，雨季高发，病斑呈圆形褐色，边缘深中央灰",
        "Downey_mildew" to "低温高湿型病害，春秋易发，叶面黄斑，叶背灰紫霉层",
        "Esca" to "温暖潮湿型病害，病斑有轮纹，后期中央灰白",
        "Leaf_blight" to "高温多湿型病害，夏季高发，叶缘枯萎呈V形扩展"
    )

    /** 病害详细特征（用于 PDF 报告） */
    val DISEASE_INFO: Map<String, DiseaseInfo> = mapOf(
        "Black_rot" to DiseaseInfo(
            name = "黑腐病",
            feature = "叶片出现圆形或不规则褐色病斑，边缘深褐色，中央灰白色，后期病斑上可见黑色小点（分生孢子器）。",
            condition = "高温高湿环境（25-30°C，湿度>85%）易发，尤其在雨季。",
            spread = "通过雨水溅射、灌溉水和农具传播，潜伏期3-7天。"
        ),
        "Downey_mildew" to DiseaseInfo(
            name = "霜霉病",
            feature = "叶片正面出现黄色斑块，背面生灰紫色霉层，严重时叶片枯黄脱落。",
            condition = "低温高湿环境（15-22°C，湿度>80%）易发，春秋季节转换期高风险。",
            spread = "通过气流传播，高湿环境利于孢子萌发，潜伏期4-12天。"
        ),
        "Esca" to DiseaseInfo(
            name = "褐斑病",
            feature = "叶片出现圆形或椭圆形褐色病斑，有明显轮纹，后期病斑中央变灰白色。",
            condition = "温暖潮湿环境（20-30°C，湿度>75%）易发，通风不良加重。",
            spread = "通过风雨传播，病残体是主要越冬场所。"
        ),
        "Leaf_blight" to DiseaseInfo(
            name = "叶枯病",
            feature = "叶片边缘或尖端开始枯萎，逐渐向内扩展，病斑呈V形或不规则形。",
            condition = "高温多湿环境（25-35°C，湿度>70%）易发，夏季高发。",
            spread = "通过雨水和灌溉水传播，高温高湿加速病害发展。"
        )
    )

    /** AI 诊断报告的 7 个模块名（与原始 agent.py 一致） */
    val MODULE_NAMES = listOf(
        "病害描述", "发病原因", "不治疗后果",
        "救治措施", "预防管理", "易混淆病害区分", "安全注意事项"
    )

    /** 健康叶片的 7 个模块名 */
    val HEALTHY_MODULE_NAMES = listOf(
        "当前状态", "可能风险", "预防建议",
        "日常管理", "施肥建议", "浇水建议", "注意事项"
    )

    /** YOLO 模型输入尺寸（像素） */
    const val MODEL_INPUT_SIZE = 640

    /** 默认检测置信度阈值 */
    const val DEFAULT_CONF = 0.9f

    /** 默认 IoU 阈值 */
    const val DEFAULT_IOU = 0.45f
}

data class DiseaseInfo(
    val name: String,
    val feature: String,
    val condition: String,
    val spread: String
)

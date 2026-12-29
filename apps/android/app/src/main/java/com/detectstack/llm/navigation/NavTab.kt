package com.detectstack.llm.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.ui.graphics.vector.ImageVector

enum class NavTab(
    val title: String,
    val icon: ImageVector
) {
    ENCYCLOPEDIA("首页", Icons.Default.Book),
    DETECTION("检测", Icons.Default.CameraAlt),
    STATISTICS("统计", Icons.Default.PieChart),
    PROFILE("我的", Icons.Default.Person)
}

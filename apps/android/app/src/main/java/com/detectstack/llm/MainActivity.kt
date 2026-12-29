package com.detectstack.llm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.detectstack.llm.core.data.remote.NetworkModule
import com.detectstack.llm.core.ui.theme.DetectStackTheme
import com.detectstack.llm.feature.about.AboutSystemScreen
import com.detectstack.llm.feature.crop.CropDiseaseScreen
import com.detectstack.llm.feature.crop.CropIdentifyScreen
import com.detectstack.llm.feature.crop.CropSelectionScreen
import com.detectstack.llm.feature.crop.ImageIdentifyScreen
import com.detectstack.llm.feature.detection.DetectionScreen
import com.detectstack.llm.feature.encyclopedia.EncyclopediaScreen
import com.detectstack.llm.feature.profile.ProfileScreen
import com.detectstack.llm.feature.splash.SplashScreen
import com.detectstack.llm.feature.statistics.StatisticsScreen
import com.detectstack.llm.navigation.BottomNavBar
import com.detectstack.llm.navigation.NavTab

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NetworkModule.init(this)  // 加载已保存的服务器地址
        enableEdgeToEdge()
        setContent {
            DetectStackTheme {
                DetectStackAppContent()
            }
        }
    }
}

@Composable
private fun DetectStackAppContent() {
    var showSplash by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableStateOf(NavTab.ENCYCLOPEDIA) }

    // 子页面状态
    var showAboutSystem by remember { mutableStateOf(false) }
    var showCropSelection by remember { mutableStateOf(false) }
    var showCropDisease by remember { mutableStateOf(false) }
    var showCropIdentify by remember { mutableStateOf(false) }
    var showImageIdentify by remember { mutableStateOf(false) }
    var useCameraMode by remember { mutableStateOf(false) }
    var selectedCrop by remember { mutableStateOf("") }

    if (showSplash) {
        SplashScreen(
            onSplashFinished = { showSplash = false }
        )
    } else if (showAboutSystem) {
        // 系统介绍页面
        AboutSystemScreen(
            onBack = { showAboutSystem = false }
        )
    } else if (showCropSelection) {
        // 作物选择页面
        CropSelectionScreen(
            onCropSelected = { crop ->
                selectedCrop = crop
                showCropSelection = false
                showCropDisease = true
            },
            onBack = { showCropSelection = false }
        )
    } else if (showCropDisease) {
        // 作物病害页面
        CropDiseaseScreen(
            cropName = selectedCrop,
            onBack = {
                showCropDisease = false
                showCropSelection = true
            }
        )
    } else if (showCropIdentify) {
        // 识别作物选择页面
        CropIdentifyScreen(
            onSelectCrop = {
                showCropIdentify = false
                showCropSelection = true
            },
            onImageIdentify = {
                showCropIdentify = false
                useCameraMode = false
                showImageIdentify = true
            },
            onCameraIdentify = {
                showCropIdentify = false
                useCameraMode = true
                showImageIdentify = true
            },
            onBack = { showCropIdentify = false }
        )
    } else if (showImageIdentify) {
        // 图片识别页面（支持相册和摄像头）
        ImageIdentifyScreen(
            onStartDetection = {
                showImageIdentify = false
                selectedTab = NavTab.DETECTION
            },
            onBack = {
                showImageIdentify = false
                showCropIdentify = true
            },
            useCamera = useCameraMode
        )
    } else {
        // 主界面
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                BottomNavBar(
                    currentTab = selectedTab,
                    onTabSelected = { selectedTab = it }
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { paddingValues ->
            when (selectedTab) {
                NavTab.ENCYCLOPEDIA -> EncyclopediaScreen(
                    modifier = Modifier.padding(paddingValues),
                    onFunctionItemClick = { index ->
                        when (index) {
                            0 -> { showCropIdentify = true } // 识别作物
                            1 -> { showAboutSystem = true } // 系统介绍
                            2 -> { showCropSelection = true } // 常见作物病害
                            3 -> { selectedTab = NavTab.STATISTICS } // 数据统计
                        }
                    }
                )
                NavTab.DETECTION -> DetectionScreen(modifier = Modifier.padding(paddingValues))
                NavTab.STATISTICS -> StatisticsScreen(modifier = Modifier.padding(paddingValues))
                NavTab.PROFILE -> ProfileScreen(modifier = Modifier.padding(paddingValues))
            }
        }
    }
}

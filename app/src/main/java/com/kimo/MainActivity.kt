package com.kimo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.kimo.application.KimoApplication
import com.kimo.application.LastCrashReportDialogHost
import com.kimo.core.ai.configureAppCheck
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.data.camera.CameraWarmupHolder
import com.kimo.features.MainViewModel
import com.kimo.navigation.KimoApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory((application as KimoApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Warm up CameraX provider immediately off the main thread so the default Camera screen binds fast.
        lifecycleScope.launch(Dispatchers.Default) {
            runCatching { CameraWarmupHolder.warmup(applicationContext) }
        }
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            KimoTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColorEnabled,
                accentPalette = settings.accentPalette,
                customAccentArgb = settings.customAccentArgb,
                reducedMotion = settings.reducedMotion
            ) {
                KimoApp(viewModel = viewModel)
                LastCrashReportDialogHost()
            }
        }
    }
}

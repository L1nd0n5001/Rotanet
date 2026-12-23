package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppThemeMode
import com.example.network.TermuxBridge
import com.example.network.TermuxBridgeBus
import com.example.ui.components.RotanetIntroOverlay
import com.example.ui.components.RotanetPresentationOverlay
import com.example.ui.screens.MainScreen
import com.example.ui.theme.RotaNetTheme
import com.example.viewmodel.TraceViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: TraceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launchedFromBridge = TermuxBridge.extractIntentPayload(intent) != null
        handleBridgeIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            // 0 = Intro animation (draws immediately without touching ViewModel/DB)
            // 1 = Interactive Presentation (warms up ViewModel + MainScreen smoothly)
            // 2 = Main App
            var launchStage by rememberSaveable { mutableIntStateOf(if (launchedFromBridge) 2 else 0) }
            val themeMode = if (launchStage >= 1) {
                viewModel.uiState.collectAsStateWithLifecycle().value.appPreferences.themeMode
            } else {
                AppThemeMode.DARK
            }

            RotaNetTheme(themeMode = themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (launchStage >= 1) {
                        MainScreen(viewModel = viewModel)
                    }
                    AnimatedVisibility(
                        visible = launchStage == 1,
                        enter = fadeIn(animationSpec = tween(220)),
                        exit = fadeOut(animationSpec = tween(240)) + scaleOut(
                            targetScale = 1.03f,
                            animationSpec = tween(240)
                        )
                    ) {
                        RotanetPresentationOverlay(onOpenApp = { launchStage = 2 })
                    }
                    AnimatedVisibility(
                        visible = launchStage == 0,
                        exit = fadeOut(animationSpec = tween(220)) + scaleOut(
                            targetScale = 1.04f,
                            animationSpec = tween(220)
                        )
                    ) {
                        RotanetIntroOverlay(onFinished = { launchStage = 1 })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleBridgeIntent(intent)
        handleNotificationDeepLink(intent)
    }

    private fun handleBridgeIntent(intent: Intent?) {
        handleNotificationDeepLink(intent)
        TermuxBridge.extractIntentPayload(intent)?.let { payload ->
            TermuxBridgeBus.emitIncoming(payload)
        }
    }

    private fun handleNotificationDeepLink(intent: Intent?) {
        if (intent?.getStringExtra(com.example.network.NetworkAlertNotifier.EXTRA_OPEN_TAB) ==
            com.example.network.NetworkAlertNotifier.TAB_SECURITY
        ) {
            viewModel.selectTab(com.example.model.VisualizationTab.SECURITY)
        }
    }
}

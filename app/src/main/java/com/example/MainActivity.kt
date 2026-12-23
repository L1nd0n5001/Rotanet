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
            val state = viewModel.uiState.collectAsStateWithLifecycle()
            // 0 = Intro animation, 1 = Interactive Presentation, 2 = Main App
            var launchStage by rememberSaveable { mutableIntStateOf(if (launchedFromBridge) 2 else 0) }
            RotaNetTheme(themeMode = state.value.appPreferences.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    MainScreen(viewModel = viewModel)
                    AnimatedVisibility(
                        visible = launchStage == 1,
                        enter = fadeIn(animationSpec = tween(360)),
                        exit = fadeOut(animationSpec = tween(380)) + scaleOut(
                            targetScale = 1.04f,
                            animationSpec = tween(380)
                        )
                    ) {
                        RotanetPresentationOverlay(onOpenApp = { launchStage = 2 })
                    }
                    AnimatedVisibility(
                        visible = launchStage == 0,
                        exit = fadeOut(animationSpec = tween(420)) + scaleOut(
                            targetScale = 1.06f,
                            animationSpec = tween(420)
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
    }

    private fun handleBridgeIntent(intent: Intent?) {
        TermuxBridge.extractIntentPayload(intent)?.let { payload ->
            TermuxBridgeBus.emitIncoming(payload)
        }
    }
}

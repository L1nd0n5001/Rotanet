package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.network.TermuxBridge
import com.example.network.TermuxBridgeBus
import com.example.ui.screens.MainScreen
import com.example.ui.theme.RotaNetTheme
import com.example.viewmodel.TraceViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: TraceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleBridgeIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val state = viewModel.uiState.collectAsStateWithLifecycle()
            RotaNetTheme(themeMode = state.value.appPreferences.themeMode) {
                MainScreen(viewModel = viewModel)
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

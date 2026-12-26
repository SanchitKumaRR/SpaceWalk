package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.agent.AgentEventBus
import com.example.ui.screens.AuroraMainScaffold
import com.example.ui.theme.AuroraSpaceWalkTheme
import com.example.viewmodel.AuroraViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: AuroraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            AuroraSpaceWalkTheme {
                AuroraMainScaffold(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("open_latest_report", false) == true) {
            AgentEventBus.latestReport.value?.let { viewModel.openReport(it) }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.motion.AuroraMotionCanvas
import com.example.motion.AuroraMotionState
import com.example.ui.theme.AuroraBrandBadge
import com.example.ui.theme.AuroraLogoLockup
import com.example.ui.theme.AuroraObsidianBackdrop
import com.example.ui.theme.AuroraSprings
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun SplashScreenOverlay(
    onFinished: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
        delay(1350L)
        visible = false
        delay(300L)
        onFinished()
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = AuroraSprings.expand(),
        label = "splash_alpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.90f,
        animationSpec = AuroraSprings.expand(),
        label = "splash_scale",
    )

    AuroraObsidianBackdrop(
        modifier = Modifier.graphicsLayer { this.alpha = alpha },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.size(124.dp)) {
                AuroraMotionCanvas(
                    state = AuroraMotionState(),
                    showOmniEyes = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            AuroraLogoLockup()
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Aurora — SpaceWalk • v1.0.0",
                style = MaterialTheme.typography.titleMedium,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(28.dp))
            AuroraBrandBadge()
        }
    }
}

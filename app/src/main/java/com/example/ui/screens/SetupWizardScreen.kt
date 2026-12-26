package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.agent.AgentEventBus
import com.example.data.EncryptedSettingsStore
import com.example.data.ProviderCatalog
import com.example.data.ProviderPreset
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SkyBackdrop
import com.example.ui.theme.SkyBackdropDeep
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.SkyFill
import com.example.ui.theme.SkyIce
import com.example.ui.theme.SkyOk
import com.example.ui.theme.SkyOnLight
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyRim
import com.example.ui.theme.SkyRimSubtle
import com.example.ui.theme.SkySurfaceSolid
import com.example.ui.theme.SkyText
import com.example.ui.theme.SkyText2
import com.example.ui.theme.SkyText3
import com.example.ui.theme.SkyViolet
import com.example.ui.theme.SkyWarn
import com.example.ui.theme.SkyWell
import com.example.ui.theme.SpaceWalkAltimeterRuler
import com.example.ui.theme.SpaceWalkBackCircle
import com.example.ui.theme.SpaceWalkCreditCard
import com.example.ui.theme.SpaceWalkLogoBadge
import com.example.ui.theme.SpaceWalkMountainWaveform
import com.example.ui.theme.SpaceWalkPrimaryButton
import com.example.ui.theme.SpaceWalkSecondaryButton
import com.example.ui.theme.SpaceWalkStatusDot
import com.example.viewmodel.AuroraViewModel
import kotlinx.coroutines.launch

private enum class SetupStep(val progress: Float) {
    WELCOME(0.06f),
    MIC(0.20f),
    VOICE_TRY(0.34f),
    VOICE_HEARD(0.46f),
    AI_BYOK(0.60f),
    ACCESS(0.74f),
    SHORTCUT(0.88f),
    READY(1.0f),
}

/**
 * Full Opensky-inspired multi-step Setup wizard for SpaceWalk (complete BYOK).
 * Every refusal, skipped step, or failed key still allows continuing (no dead ends).
 */
@Composable
fun SpaceWalkSetupWizard(
    viewModel: AuroraViewModel,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    val isListening by viewModel.voiceEngine.isListening.collectAsState()
    val voiceAmp by viewModel.voiceEngine.amplitude.collectAsState()
    val accConnected by AgentEventBus.isAccessibilityConnected.collectAsState()

    var step by remember { mutableStateOf(SetupStep.WELCOME) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var micDeniedOnce by remember { mutableStateOf(false) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var shortcutTested by remember { mutableStateOf(false) }
    var heardSample by remember { mutableStateOf("") }

    // Refresh permissions automatically whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                micGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                overlayGranted = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        micGranted = granted
        if (granted) {
            step = SetupStep.VOICE_TRY
        } else {
            micDeniedOnce = true
        }
    }

    val goBack: () -> Unit = {
        viewModel.voiceEngine.stopListening()
        step = when (step) {
            SetupStep.WELCOME -> SetupStep.WELCOME
            SetupStep.MIC -> SetupStep.WELCOME
            SetupStep.VOICE_TRY -> SetupStep.MIC
            SetupStep.VOICE_HEARD -> SetupStep.VOICE_TRY
            SetupStep.AI_BYOK -> if (micGranted) SetupStep.VOICE_HEARD else SetupStep.MIC
            SetupStep.ACCESS -> SetupStep.AI_BYOK
            SetupStep.SHORTCUT -> SetupStep.ACCESS
            SetupStep.READY -> SetupStep.SHORTCUT
        }
    }

    if (step != SetupStep.WELCOME) {
        BackHandler { goBack() }
    }

    val finishSetup: () -> Unit = {
        viewModel.voiceEngine.stopListening()
        viewModel.updateSettings { it.copy(setupCompleted = true) }
        onFinish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(SkyBackdropDeep, SkyBackdrop, SkyBackdropDeep),
                ),
            ),
    ) {
        // Iridescent cyan-violet obsidian atmosphere matching the SpaceWalk orb logo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SkyBlue.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * 0.22f, h * 0.14f),
                    radius = w * 0.85f,
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.22f, h * 0.14f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SkyViolet.copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(w * 0.82f, h * 0.78f),
                    radius = w * 0.90f,
                ),
                radius = w * 0.90f,
                center = Offset(w * 0.82f, h * 0.78f),
            )
        }

        // Left-edge vertical altimeter ruler
        SpaceWalkAltimeterRuler(
            progress = step.progress,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 10.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(start = 34.dp, end = 22.dp, top = 12.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: close/skip to home + live contextual preview pill on certain steps
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpaceWalkLogoBadge(size = 24.dp, cornerRadius = 7.dp)
                    Text(
                        text = "SpaceWalk",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        ),
                        color = SkyText,
                    )
                }

                IconButton(
                    onClick = finishSetup,
                    modifier = Modifier.testTag("setup_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Skip setup", tint = SkyText2)
                }
            }

            // Contextual floating bar preview at top (matching Opensky reference frames!)
            if (step == SetupStep.VOICE_TRY || step == SetupStep.VOICE_HEARD || (step == SetupStep.SHORTCUT && shortcutTested)) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = CircleShape,
                    color = SkySurfaceSolid.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, if (step == SetupStep.VOICE_HEARD) SkyOk.copy(alpha = 0.55f) else SkyRim),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SpaceWalkLogoBadge(size = 26.dp, cornerRadius = 7.dp)
                        when (step) {
                            SetupStep.VOICE_TRY -> {
                                SpaceWalkMountainWaveform(
                                    amplitude = if (isListening) voiceAmp else 0.55f,
                                    active = true,
                                    modifier = Modifier.width(120.dp).height(20.dp),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = SkyPrimary,
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Stop, null, tint = SkyOnLight, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                            SetupStep.VOICE_HEARD -> {
                                Text(
                                    text = heardSample.ifBlank { "Scrolled down" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                                    color = SkyText,
                                )
                                SpaceWalkStatusDot(ok = true, modifier = Modifier.size(22.dp))
                            }
                            else -> {
                                Text(
                                    text = "Ask SpaceWalk…",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                                    color = SkyText2,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(SkyBlue),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Mic, null, tint = SkyPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Animated main step body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 16 }) togetherWith
                            (fadeOut() + slideOutVertically { -it / 16 })
                    },
                    label = "setup_step_anim",
                ) { current ->
                    when (current) {
                        SetupStep.WELCOME -> WelcomeStepContent()
                        SetupStep.MIC -> MicStepContent(
                            micGranted = micGranted,
                            micDeniedOnce = micDeniedOnce,
                            onMicButtonClick = {
                                if (micGranted) {
                                    step = SetupStep.VOICE_TRY
                                } else {
                                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        )
                        SetupStep.VOICE_TRY -> VoiceTryStepContent(
                            isListening = isListening,
                            onStartListen = {
                                viewModel.voiceEngine.startListening(
                                    onResult = { heard ->
                                        heardSample = heard.ifBlank { "Scrolled down" }
                                        step = SetupStep.VOICE_HEARD
                                    },
                                )
                            },
                            onSimulatedHeard = { phrase ->
                                viewModel.voiceEngine.stopListening()
                                heardSample = phrase
                                step = SetupStep.VOICE_HEARD
                            },
                        )
                        SetupStep.VOICE_HEARD -> VoiceHeardStepContent(
                            heardText = heardSample.ifBlank { "Scrolled down" },
                        )
                        SetupStep.AI_BYOK -> ByokSetupStepContent(
                            viewModel = viewModel,
                            onConnected = { step = SetupStep.ACCESS },
                        )
                        SetupStep.ACCESS -> AccessStepContent(
                            accConnected = accConnected,
                            overlayGranted = overlayGranted,
                            onOpenAccessibility = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }
                            },
                            onOpenAppInfo = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                }
                            },
                            onOpenOverlay = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                }
                            },
                        )
                        SetupStep.SHORTCUT -> ShortcutStepContent(
                            tested = shortcutTested,
                            onTestTrigger = { shortcutTested = true },
                        )
                        SetupStep.READY -> ReadyStepContent(
                            micOn = micGranted,
                            aiProviderLabel = if (settings.apiKey.isNotBlank() || EncryptedSettingsStore.isLocalServerUrl(settings.baseUrl)) {
                                "${settings.provider.label} · ${settings.model.substringAfterLast('/')}"
                            } else {
                                "Not added yet (open More → Your AI)"
                            },
                            aiReady = settings.apiKey.isNotBlank() || EncryptedSettingsStore.isLocalServerUrl(settings.baseUrl),
                            accOn = accConnected,
                            overlayOn = overlayGranted,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Footer controls — Opensky rule: back circle bottom-left, quiet action optional, ONE white main button bottom-right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (step == SetupStep.WELCOME) {
                    Spacer(modifier = Modifier.width(48.dp))
                } else {
                    SpaceWalkBackCircle(onClick = goBack)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (step) {
                        SetupStep.WELCOME -> {
                            SpaceWalkPrimaryButton(
                                text = "Set up SpaceWalk",
                                onClick = { step = SetupStep.MIC },
                                modifier = Modifier.testTag("setup_start_button"),
                            )
                        }
                        SetupStep.MIC -> {
                            Text(
                                text = "Continue without voice",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.5.sp,
                                    textDecoration = TextDecoration.Underline,
                                ),
                                color = SkyText2,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { step = SetupStep.AI_BYOK }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                            SpaceWalkPrimaryButton(
                                text = if (micGranted) "Continue" else "Turn on microphone",
                                onClick = {
                                    if (micGranted) step = SetupStep.VOICE_TRY
                                    else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                modifier = Modifier.testTag("setup_mic_button"),
                            )
                        }
                        SetupStep.VOICE_TRY -> {
                            Text(
                                text = "Skip",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.5.sp,
                                    textDecoration = TextDecoration.Underline,
                                ),
                                color = SkyText2,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.voiceEngine.stopListening()
                                        step = SetupStep.AI_BYOK
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                            )
                        }
                        SetupStep.VOICE_HEARD -> {
                            SpaceWalkPrimaryButton(
                                text = "Continue",
                                onClick = { step = SetupStep.AI_BYOK },
                            )
                        }
                        SetupStep.AI_BYOK -> {
                            Text(
                                text = "Decide later",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.5.sp,
                                    textDecoration = TextDecoration.Underline,
                                ),
                                color = SkyText2,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { step = SetupStep.ACCESS }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                                    .testTag("setup_ai_skip_button"),
                            )
                            if (settings.apiKey.isNotBlank() || EncryptedSettingsStore.isLocalServerUrl(settings.baseUrl)) {
                                SpaceWalkPrimaryButton(
                                    text = "Continue",
                                    onClick = { step = SetupStep.ACCESS },
                                )
                            }
                        }
                        SetupStep.ACCESS -> {
                            SpaceWalkPrimaryButton(
                                text = if (accConnected && overlayGranted) "Continue" else "Continue later",
                                onClick = { step = SetupStep.SHORTCUT },
                            )
                        }
                        SetupStep.SHORTCUT -> {
                            if (!shortcutTested) {
                                Text(
                                    text = "Skip",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.5.sp,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                    color = SkyText2,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { step = SetupStep.READY }
                                        .padding(horizontal = 10.dp, vertical = 12.dp),
                                )
                            } else {
                                SpaceWalkPrimaryButton(
                                    text = "Continue",
                                    onClick = { step = SetupStep.READY },
                                )
                            }
                        }
                        SetupStep.READY -> {
                            SpaceWalkPrimaryButton(
                                text = "Open SpaceWalk",
                                onClick = finishSetup,
                                modifier = Modifier.testTag("setup_finish_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStepContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.Start,
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        // Glowing iridescent SpaceWalk orb centerpiece
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(198.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                SkyBlue.copy(alpha = 0.24f),
                                SkyViolet.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SpaceWalkLogoBadge(size = 148.dp, cornerRadius = 74.dp)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "SpaceWalk",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 38.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.9).sp,
            ),
            color = SkyText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Gemini Live voice and ${ProviderCatalog.count}+ BYOK AI providers in one calm, obsidian workspace.",
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp, lineHeight = 22.sp),
            color = SkyText2,
        )
        Spacer(modifier = Modifier.height(18.dp))
        SpaceWalkCreditCard()
        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun MicStepContent(
    micGranted: Boolean,
    micDeniedOnce: Boolean,
    onMicButtonClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(144.dp)
                    .clip(CircleShape)
                    .background(SkyBlue.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(106.dp)
                        .shadow(24.dp, CircleShape, ambientColor = SkyBlue, spotColor = SkyViolet)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(SkyBlue, SkyAccent, SkyViolet)))
                        .clickable(onClick = onMicButtonClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (micGranted) Icons.Rounded.Check else Icons.Rounded.Mic,
                        contentDescription = "Turn on microphone",
                        tint = Color.White,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }
        }
        Column(modifier = Modifier.padding(bottom = 14.dp)) {
            Text(
                text = "Let SpaceWalk hear you",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 31.sp, fontWeight = FontWeight.Bold),
                color = SkyText,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when {
                    micGranted -> "Microphone is ready. Next, try saying a quick command."
                    micDeniedOnce -> "Microphone is off. You can still type everything, or enable it in Android Settings."
                    else -> "Tap the button and start talking. Speech turns into text right on this phone."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = SkyText2,
            )
        }
    }
}

@Composable
private fun VoiceTryStepContent(
    isListening: Boolean,
    onStartListen: () -> Unit,
    onSimulatedHeard: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        // White "Things you can say" card matching voice-try.jpg!
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 14.dp)) {
                Text(
                    text = "Things you can say",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = SkyOnLight,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE7ECF4)))
                ThingToSayRow(
                    icon = Icons.Rounded.Contrast,
                    accent = Color(0xFF4BA6FF),
                    title = "“Turn on dark mode”",
                    subtitle = "Changes a setting without the hunt.",
                    onClick = { onSimulatedHeard("Turn on dark mode") },
                )
                ThingToSayRow(
                    icon = Icons.Rounded.GpsFixed,
                    accent = Color(0xFF2E6BE6),
                    title = "“Where do I turn on captions?”",
                    subtitle = "Points to it on your screen.",
                    onClick = { onSimulatedHeard("Captions found") },
                )
                ThingToSayRow(
                    icon = Icons.Rounded.BarChart,
                    accent = Color(0xFF2B62D6),
                    title = "“Scroll down”",
                    subtitle = "Runs right away on this phone.",
                    onClick = { onSimulatedHeard("Scrolled down") },
                )
            }
        }
        Column(modifier = Modifier.padding(top = 20.dp, bottom = 14.dp)) {
            Text(
                text = "Say “Scroll down”",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 31.sp, fontWeight = FontWeight.Bold),
                color = SkyText,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isListening) "Go ahead. It’s listening." else "Tap any phrase above, or start the mic below.",
                style = MaterialTheme.typography.bodyLarge,
                color = SkyText2,
            )
            Spacer(modifier = Modifier.height(12.dp))
            SpaceWalkSecondaryButton(
                text = if (isListening) "Listening…" else "Listen now",
                onClick = onStartListen,
            )
        }
    }
}

@Composable
private fun VoiceHeardStepContent(heardText: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 14.dp)) {
                Text(
                    text = "Things you can say",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = SkyOnLight,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE7ECF4)))
                ThingToSayRow(
                    icon = Icons.Rounded.Folder,
                    accent = Color(0xFF4AA7FF),
                    title = "“Put my screenshots in a folder”",
                    subtitle = "Tidies up, and checks before moving anything.",
                    onClick = {},
                )
                ThingToSayRow(
                    icon = Icons.Rounded.Description,
                    accent = Color(0xFF4B7CF5),
                    title = "“Fill in this form from the PDF”",
                    subtitle = "Copies details from one app to another.",
                    onClick = {},
                )
                ThingToSayRow(
                    icon = Icons.Rounded.WarningAmber,
                    accent = Color(0xFFE8615C),
                    title = "“What does this error mean?”",
                    subtitle = "Tells you in plain words, and what to do next.",
                    onClick = {},
                )
            }
        }
        Column(modifier = Modifier.padding(top = 20.dp, bottom = 14.dp)) {
            Text(
                text = "It heard you",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 31.sp, fontWeight = FontWeight.Bold),
                color = SkyText,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Heard “$heardText”. Nothing was sent to any cloud AI.",
                style = MaterialTheme.typography.bodyLarge,
                color = SkyText2,
            )
        }
    }
}

@Composable
private fun ThingToSayRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 62.dp, height = 46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                color = SkyOnLight,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = Color(0xFF4C5E7A),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ByokSetupStepContent(
    viewModel: AuroraViewModel,
    onConnected: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    var selectedPreset by remember { mutableStateOf(settings.provider) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var selectedName by remember {
        mutableStateOf(settings.providerDisplayName.ifBlank { settings.provider.label })
    }
    var keyHint by remember { mutableStateOf(settings.provider.keyHint) }
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var model by remember { mutableStateOf(settings.model) }
    var showKey by remember { mutableStateOf(false) }
    var showDirectory by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
    val detected = remember(apiKey) { ProviderCatalog.detectFromKey(apiKey) }

    if (showDirectory) {
        ProviderDirectoryDialog(
            onSelect = { item ->
                selectedPreset = ProviderPreset.entries.firstOrNull { it.id == item.id } ?: ProviderPreset.CUSTOM
                selectedName = item.name
                keyHint = item.keyHint
                baseUrl = item.baseUrl
                model = item.defaultModel
                statusMsg = null
                showDirectory = false
            },
            onDismiss = { showDirectory = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Bring your own key",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
            color = SkyText,
        )
        Text(
            text = "Choose from ${ProviderCatalog.count}+ providers — including Google Gemini Live, OpenRouter, Groq, OpenAI, and Ollama.",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
            color = SkyText2,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SkySurfaceSolid.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, SkyRimSubtle),
                modifier = Modifier.weight(1f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(selectedName, style = MaterialTheme.typography.titleSmall, color = SkyText, maxLines = 1)
                    Text(
                        if (baseUrl.contains("generativelanguage.googleapis.com")) "Gemini Live ready" else "BYOK endpoint",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (baseUrl.contains("generativelanguage.googleapis.com")) SkyIce else SkyText3,
                    )
                }
            }
            SpaceWalkSecondaryButton(
                text = "Browse ${ProviderCatalog.count}+",
                onClick = { showDirectory = true },
                modifier = Modifier.testTag("setup_browse_providers_button"),
            )
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SkySurfaceSolid.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, SkyRimSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (detected != null && !detected.name.equals(selectedName, ignoreCase = true)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SkyAccent.copy(alpha = 0.22f))
                            .clickable {
                                selectedPreset = ProviderPreset.entries.firstOrNull { it.id == detected.id } ?: ProviderPreset.CUSTOM
                                selectedName = detected.name
                                keyHint = detected.keyHint
                                baseUrl = detected.baseUrl
                                model = detected.defaultModel
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = SkyIce, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Looks like a ${detected.name} key — tap to switch",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = SkyIce,
                        )
                    }
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        statusMsg = null
                        val auto = ProviderCatalog.detectFromKey(it)
                        if (auto != null) {
                            selectedPreset = ProviderPreset.entries.firstOrNull { p -> p.id == auto.id } ?: ProviderPreset.CUSTOM
                            selectedName = auto.name
                            keyHint = auto.keyHint
                            baseUrl = auto.baseUrl
                            model = auto.defaultModel
                        }
                    },
                    label = { Text("API Key ($keyHint)", color = SkyText3) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Key, null, tint = SkyIce) },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Hide key" else "Show key",
                                tint = SkyText2,
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = SkyText),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBlue,
                        unfocusedBorderColor = SkyRimSubtle,
                        focusedContainerColor = SkyWell,
                        unfocusedContainerColor = SkyWell,
                        cursorColor = SkyBlue,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("setup_api_key_input"),
                )

                if (selectedPreset == ProviderPreset.CUSTOM) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Server address (Ollama, LM Studio, vLLM…)", color = SkyText3) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = SkyText),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SkyBlue,
                            unfocusedBorderColor = SkyRimSubtle,
                            focusedContainerColor = SkyWell,
                            unfocusedContainerColor = SkyWell,
                            cursorColor = SkyBlue,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model", color = SkyText3) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = SkyText),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBlue,
                        unfocusedBorderColor = SkyRimSubtle,
                        focusedContainerColor = SkyWell,
                        unfocusedContainerColor = SkyWell,
                        cursorColor = SkyBlue,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Only ${selectedPreset.hostLabel.ifBlank { selectedPreset.label }} receives your key and requests.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = SkyText3,
                )

                if (statusMsg != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpaceWalkStatusDot(ok = statusOk, modifier = Modifier.size(20.dp))
                        Text(
                            text = statusMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = if (statusOk) SkyOk else SkyWarn,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpaceWalkPrimaryButton(
                        text = "Check & save key",
                        loading = checking,
                        onClick = {
                            checking = true
                            statusMsg = null
                            scope.launch {
                                val res = viewModel.verifyCandidateProvider(
                                    providerName = selectedPreset.hostLabel.ifBlank { selectedPreset.label },
                                    baseUrl = baseUrl,
                                    apiKey = apiKey.trim(),
                                    model = model.trim(),
                                )
                                checking = false
                                res.onSuccess { msg ->
                                    statusOk = true
                                    statusMsg = msg
                                    viewModel.updateSettings {
                                        it.copy(
                                            provider = selectedPreset,
                                            providerDisplayName = selectedName,
                                            baseUrl = EncryptedSettingsStore.normalizeBaseUrl(baseUrl),
                                            apiKey = apiKey.trim(),
                                            model = model.trim().ifBlank { selectedPreset.defaultModel },
                                        )
                                    }
                                    onConnected()
                                }.onFailure { err ->
                                    statusOk = false
                                    statusMsg = err.message ?: "Couldn’t connect. Check your key and try again."
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("setup_save_key_button"),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun AccessStepContent(
    accConnected: Boolean,
    overlayGranted: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenOverlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Click and type",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 31.sp, fontWeight = FontWeight.Bold),
            color = SkyText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Turn these on so SpaceWalk can float over apps and tap buttons when you ask.",
            style = MaterialTheme.typography.bodyLarge,
            color = SkyText2,
        )
        Spacer(modifier = Modifier.height(20.dp))

        AccessRowCard(
            icon = Icons.Rounded.TouchApp,
            title = "Screen control",
            subtitle = "Read screen layout and tap or scroll for you.",
            enabled = accConnected,
            onClick = onOpenAccessibility,
        )
        Spacer(modifier = Modifier.height(12.dp))
        AccessRowCard(
            icon = Icons.Rounded.Layers,
            title = "Floating bar",
            subtitle = "Show the Ask SpaceWalk bar above other apps.",
            enabled = overlayGranted,
            onClick = onOpenOverlay,
        )

        if (!accConnected) {
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SkySurfaceSolid.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, SkyWarn.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Restricted settings note",
                            tint = SkyWarn,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Accessibility not available?",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = SkyText,
                        )
                    }
                    Text(
                        text = "On Android 13+, enable Allow restricted settings first:\n1. Open App info below\n2. Tap ⋮ (top right) → Allow restricted settings\n3. Come back to Accessibility → SpaceWalk → Turn on",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                        color = SkyText2,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    SpaceWalkSecondaryButton(
                        text = "Open App info",
                        onClick = onOpenAppInfo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_open_app_info_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SkySurfaceSolid.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, if (enabled) SkyOk.copy(alpha = 0.55f) else SkyRimSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SkyFill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = SkyIce, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp), color = SkyText)
                Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SkyText2)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpaceWalkStatusDot(ok = enabled, modifier = Modifier.size(22.dp))
                Text(
                    text = if (enabled) "On" else "Turn on",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = if (enabled) SkyOk else SkyWarn,
                )
            }
        }
    }
}

@Composable
private fun ShortcutStepContent(
    tested: Boolean,
    onTestTrigger: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            // Crisp white 3D keycap tiles inspired by shortcut.jpg / shortcut-done.jpg!
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (tested) Color(0xFFEAF4FF) else Color.White,
                    modifier = Modifier
                        .size(width = 108.dp, height = 108.dp)
                        .shadow(16.dp, RoundedCornerShape(18.dp))
                        .clickable(onClick = onTestTrigger),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SpaceWalkLogoBadge(size = 28.dp, cornerRadius = 8.dp)
                        Text(
                            text = "tap",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = SkyOnLight,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (tested) Color(0xFFEAF4FF) else Color.White,
                    modifier = Modifier
                        .size(width = 190.dp, height = 108.dp)
                        .shadow(16.dp, RoundedCornerShape(18.dp))
                        .clickable(onClick = onTestTrigger),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = "floating bar",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = SkyOnLight,
                        )
                    }
                }
            }
        }
        Column(modifier = Modifier.padding(bottom = 14.dp)) {
            Text(
                text = if (tested) "There it is" else "Call it from anywhere",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 31.sp, fontWeight = FontWeight.Bold),
                color = SkyText,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (tested) {
                    "Tap it anytime over any app to speak, type, or point. You can also pin the Quick Tile."
                } else {
                    "Tap the tiles above to preview the SpaceWalk bar."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = SkyText2,
            )
        }
    }
}

@Composable
private fun ReadyStepContent(
    micOn: Boolean,
    aiProviderLabel: String,
    aiReady: Boolean,
    accOn: Boolean,
    overlayOn: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "SpaceWalk is ready",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold),
            color = SkyText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Everything skipped can be turned on later from More.",
            style = MaterialTheme.typography.bodyLarge,
            color = SkyText2,
        )
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = SkySurfaceSolid.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, SkyRimSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                ReadySummaryRow("Microphone", if (micOn) "Ready" else "Off (type mode)", micOn)
                ReadySummaryRow("Your AI (BYOK)", aiProviderLabel, aiReady)
                ReadySummaryRow("Screen control", if (accOn) "On" else "Turn on later", accOn)
                ReadySummaryRow("Floating bar", if (overlayOn) "On" else "Turn on later", overlayOn)
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        SpaceWalkCreditCard()
    }
}

@Composable
private fun ReadySummaryRow(
    title: String,
    value: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpaceWalkStatusDot(ok = ok, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = SkyText)
            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SkyText2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

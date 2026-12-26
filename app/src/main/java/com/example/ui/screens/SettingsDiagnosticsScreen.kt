package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import com.example.agent.AgentEventBus
import com.example.agent.PersonalityMode
import com.example.audio.MessageSoundPreset
import com.example.audio.MultilingualVoiceRouter
import com.example.audio.SoundEffectEngine
import com.example.data.EncryptedSettingsStore
import com.example.data.MessageFrequency
import com.example.data.NeuralVoicePreset
import com.example.data.ProviderPreset
import com.example.data.VoiceEngineMode
import com.example.data.WakeSensitivity
import com.example.presence.ProactiveNotifier
import com.example.ui.theme.AuroraBrandBadge
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AuroraViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDiagnosticsScreen(
    viewModel: AuroraViewModel,
    onLaunchFloatingOrb: () -> Unit,
    onOpenMotionLab: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val connStatus by viewModel.connectionStatus.collectAsState()
    val screenDiag by viewModel.screenDiagStatus.collectAsState()
    val accConnected by AgentEventBus.isAccessibilityConnected.collectAsState()
    val overlayOn by AgentEventBus.isOverlayRunning.collectAsState()
    val wakeStatus by AgentEventBus.wakeStatusLabel.collectAsState()
    val voiceSource by viewModel.voiceEngine.activeVoiceSource.collectAsState()
    val memories by viewModel.memories.collectAsState()
    val dailyCtx by viewModel.dailyContextEntries.collectAsState()
    var newMemoryText by remember { mutableStateOf("") }
    var showAdStudio by remember { mutableStateOf(false) }
    var showProviderDirectory by remember { mutableStateOf(false) }

    if (showProviderDirectory) {
        ProviderDirectoryDialog(
            onSelect = { item ->
                val matched = ProviderPreset.entries.firstOrNull { it.id == item.id } ?: ProviderPreset.CUSTOM
                viewModel.updateSettings {
                    it.copy(
                        provider = matched,
                        providerDisplayName = item.name,
                        baseUrl = item.baseUrl,
                        model = item.defaultModel,
                    )
                }
                showProviderDirectory = false
            },
            onDismiss = { showProviderDirectory = false },
        )
    }

    val customSoundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.updateSettings {
                it.copy(
                    messageSoundPreset = MessageSoundPreset.CUSTOM_URI.id,
                    customMessageSoundUri = uri.toString(),
                )
            }
            SoundEffectEngine.playMessageAlert(context, MessageSoundPreset.CUSTOM_URI, uri.toString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Settings & Diagnostics", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text("SpaceWalk v${EncryptedSettingsStore.APP_VERSION_NAME} • Encrypted on-device config", style = MaterialTheme.typography.bodySmall, color = TextSecondary)

            // 1. Diagnostics Hub
            LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.30f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(Icons.Rounded.PlayArrow, "Diagnostics Hub", AuroraCyan)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiagActionButton("Test Connection", AuroraCyan) { viewModel.testConnection() }
                        DiagActionButton("Test Screen Read", AuroraEmerald) { viewModel.testScreenReadAndTap() }
                        DiagActionButton(if (overlayOn) "Omni Active" else "Launch Floating Blob", AuroraViolet) { onLaunchFloatingOrb() }
                        DiagActionButton("Preview Motion Lab", Color(0xFFFFB4A8)) { onOpenMotionLab() }
                        DiagActionButton("Open Ad Studio", AuroraCyan) { showAdStudio = true }
                    }
                    connStatus?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = if (it.startsWith("✓")) AuroraEmerald else Color(0xFFFF7A8F))
                    }
                    screenDiag?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }

            // 2. Provider Presets & OpenAI-Compatible API
            LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.25f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(Icons.Rounded.Api, "AI Provider (${com.example.data.ProviderCatalog.count}+ BYOK)", AuroraViolet)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.providerDisplayName.ifBlank { settings.provider.label },
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = settings.model,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                            )
                        }
                        DiagActionButton("Browse ${com.example.data.ProviderCatalog.count}+", AuroraCyan) {
                            showProviderDirectory = true
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProviderPreset.entries.forEach { preset ->
                            val isSel = settings.provider == preset && settings.providerDisplayName.isBlank()
                            Surface(
                                shape = CircleShape,
                                color = if (isSel) AuroraViolet.copy(alpha = 0.26f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (isSel) AuroraViolet else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.clickable {
                                    viewModel.selectProviderPreset(preset)
                                    viewModel.updateSettings { it.copy(providerDisplayName = preset.label) }
                                },
                            ) {
                                Text(preset.label, style = MaterialTheme.typography.labelMedium, color = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                            }
                        }
                    }
                    GlassField(
                        label = "Base URL (auto-normalizes /v1)",
                        value = settings.baseUrl,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(baseUrl = v) } },
                    )
                    Text(
                        text = "Resolved: ${EncryptedSettingsStore.buildChatCompletionsEndpoint(settings.baseUrl)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuroraCyan,
                    )
                    GlassField(
                        label = "API Key (Android Keystore AES-256 encrypted)",
                        value = settings.apiKey,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(apiKey = v) } },
                        secret = true,
                    )
                    GlassField(
                        label = "Model ID",
                        value = settings.model,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(model = v) } },
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        settings.provider.suggestedModels.forEach { m ->
                            Surface(
                                shape = CircleShape,
                                color = Color(0x7718223A),
                                modifier = Modifier.clickable { viewModel.updateSettings { it.copy(model = m) } },
                            ) {
                                Text(m.substringAfterLast('/'), style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                    GlassField(
                        label = "Gemini Live Model (BYOK WebSocket)",
                        value = settings.geminiLiveModel,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(geminiLiveModel = v) } },
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.example.audio.GeminiLiveClient.AVAILABLE_VOICES.forEach { v ->
                            val active = settings.geminiLiveVoice.equals(v, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (active) AuroraCyan.copy(alpha = 0.25f) else Color(0x7718223A),
                                modifier = Modifier.clickable { viewModel.updateSettings { it.copy(geminiLiveVoice = v) } },
                            ) {
                                Text("Live: $v", style = MaterialTheme.typography.labelSmall, color = if (active) AuroraCyan else TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                    ToggleRow("Infinite Steps (∞)", settings.infiniteSteps) { v ->
                        viewModel.updateSettings { it.copy(infiniteSteps = v) }
                    }
                    if (!settings.infiniteSteps) {
                        Text("Max ReAct Steps: ${settings.maxSteps}", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        Slider(
                            value = settings.maxSteps.toFloat().coerceIn(1f, 100f),
                            onValueChange = { v -> viewModel.updateSettings { it.copy(maxSteps = v.toInt()) } },
                            valueRange = 1f..100f,
                            colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan),
                        )
                    }
                    Text("Step Delay Gap: ${settings.stepDelayMs} ms (default 1,000 ms)", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.stepDelayMs.toFloat().coerceIn(0f, 5000f),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(stepDelayMs = v.toLong()) } },
                        valueRange = 0f..5000f,
                        colors = SliderDefaults.colors(thumbColor = AuroraViolet, activeTrackColor = AuroraViolet),
                    )
                    GlassField(
                        label = "Vision Model (optional, Circle-to-Search)",
                        value = settings.visionModel,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(visionModel = v) } },
                    )
                    GlassField(
                        label = "Fallback Model (optional, auto 503 failover)",
                        value = settings.fallbackModel,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(fallbackModel = v) } },
                    )
                    ToggleRow("Require approval for shell / sensitive taps", settings.requireShellApproval) { v ->
                        viewModel.updateSettings { it.copy(requireShellApproval = v) }
                    }
                    Text(
                        "Daily Context Ledger: ${dailyCtx.size} events tracked today (auto-resets daily or at 5,000 chars).",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuroraEmerald,
                    )
                }
            }

            // 3. Neural Voice, Wake Word & Liquid Glass
            LiquidGlassCard(accentGlow = AuroraEmerald, accentAlpha = 0.22f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(Icons.Rounded.VolumeUp, "Neural Voice, Wake Word & Motion", AuroraEmerald)
                    Text("Voice Output: $voiceSource", style = MaterialTheme.typography.labelSmall, color = AuroraCyan)
                    ToggleRow("Mute Omni voice", settings.voiceMuted) { v -> viewModel.updateSettings { it.copy(voiceMuted = v) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceEngineMode.entries.forEach { vm ->
                            Surface(
                                shape = CircleShape,
                                color = if (settings.voiceMode == vm) AuroraEmerald.copy(alpha = 0.24f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (settings.voiceMode == vm) AuroraEmerald else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.clickable { viewModel.updateSettings { it.copy(voiceMode = vm) } },
                            ) {
                                Text(vm.label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        }
                    }
                    if (settings.voiceMode == VoiceEngineMode.NEURAL_STREAM) {
                        Text("Neural Voice", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NeuralVoicePreset.entries.forEach { preset ->
                                val selected = settings.neuralVoiceId == preset.voiceId
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) AuroraCyan.copy(alpha = 0.22f) else Color(0x77131726),
                                    border = androidx.compose.foundation.BorderStroke(
                                        0.75.dp,
                                        if (selected) AuroraCyan else Color.White.copy(alpha = 0.14f),
                                    ),
                                    modifier = Modifier.clickable { viewModel.updateSettings { it.copy(neuralVoiceId = preset.voiceId) } },
                                ) {
                                    Text("${preset.displayName} • ${preset.vibe}", style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                                }
                            }
                        }
                    }
                    Text("Voice Speed: ${"%.2f".format(settings.voiceSpeed)}x", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.voiceSpeed,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(voiceSpeed = v) } },
                        valueRange = 0.7f..1.6f,
                        colors = SliderDefaults.colors(thumbColor = AuroraEmerald, activeTrackColor = AuroraEmerald),
                    )
                    Text("Voice Pitch: ${"%.2f".format(settings.voicePitch)}x", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.voicePitch,
                        onValueChange = { v -> viewModel.updateSettings { it.copy(voicePitch = v) } },
                        valueRange = 0.75f..1.35f,
                        colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan),
                    )
                    Button(
                        onClick = { viewModel.voiceEngine.speak("Hello! I am Omni inside Aurora SpaceWalk version two point zero.") },
                        colors = ButtonDefaults.buttonColors(containerColor = AuroraEmerald.copy(alpha = 0.2f), contentColor = AuroraEmerald),
                        shape = CircleShape,
                    ) { Text("Test Neural Voice") }
                    ToggleRow("Synthesized AudioTrack sound effects", settings.sfxEnabled) { v ->
                        viewModel.updateSettings { it.copy(sfxEnabled = v) }
                        if (v) SoundEffectEngine.playWakeChime()
                    }
                    ToggleRow("Elastic haptic choreography", settings.hapticsEnabled) { v -> viewModel.updateSettings { it.copy(hapticsEnabled = v) } }
                    ToggleRow("Full-screen frosted lock during AI control", settings.takeoverLockEnabled) { v ->
                        viewModel.updateSettings { it.copy(takeoverLockEnabled = v) }
                    }
                    ToggleRow("Auto-switch 100+ idle personalities", settings.autoIdlePersonality) { v -> viewModel.updateSettings { it.copy(autoIdlePersonality = v) } }
                    ToggleRow("Show expressive Omni eyes when idle", settings.showOmniEyes) { v -> viewModel.updateSettings { it.copy(showOmniEyes = v) } }
                    val wakeMicLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission(),
                    ) { granted ->
                        viewModel.updateSettings { it.copy(wakeWordEnabled = granted) }
                    }
                    ToggleRow("Hands-free \"Omni\" wake word (overlay)", settings.wakeWordEnabled) { wantOn ->
                        if (wantOn) {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                viewModel.updateSettings { it.copy(wakeWordEnabled = true) }
                            } else {
                                wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            viewModel.updateSettings { it.copy(wakeWordEnabled = false) }
                        }
                    }
                    Text("Wake Status: $wakeStatus", style = MaterialTheme.typography.labelSmall, color = AuroraCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WakeSensitivity.entries.forEach { sens ->
                            Surface(
                                shape = CircleShape,
                                color = if (settings.wakeSensitivity == sens) AuroraCyan.copy(alpha = 0.22f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (settings.wakeSensitivity == sens) AuroraCyan else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.clickable { viewModel.updateSettings { it.copy(wakeSensitivity = sens) } },
                            ) {
                                Text("Sens: ${sens.label}", style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                            }
                        }
                    }
                    Text(
                        text = "Say \"Omni\" to activate voice listening, or \"Omni, open Gemini\" in one phrase. (Shows a glowing cyan dot on the orb.)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                    Text("Overlay Report Blur (API 31+): ${settings.blurRadiusDp}dp", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.blurRadiusDp.toFloat(),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(blurRadiusDp = v.toInt()) } },
                        valueRange = 0f..56f,
                        colors = SliderDefaults.colors(thumbColor = AuroraViolet, activeTrackColor = AuroraViolet),
                    )
                }
            }

            // 3a. Personality, Multilingual Voice, Custom TTS/STT, Dynamic Island & Gaming HUD
            LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(Icons.Rounded.Tune, "Personality, Island & Gaming", AuroraCyan)
                    Text("Omni Personality Mode", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PersonalityMode.entries.forEach { mode ->
                            val selected = settings.personalityMode.equals(mode.label, ignoreCase = true) ||
                                settings.personalityMode.equals(mode.id, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (selected) AuroraViolet.copy(alpha = 0.28f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (selected) AuroraViolet else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier
                                    .clickable {
                                        viewModel.updateSettings {
                                            it.copy(
                                                personalityMode = mode.label,
                                                humorLevel = mode.defaultHumor,
                                                concisenessLevel = mode.defaultConciseness,
                                            )
                                        }
                                    }
                                    .testTag("personality_chip_${mode.id}"),
                            ) {
                                Text(mode.label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
                            }
                        }
                    }
                    Text("Humor: ${settings.humorLevel}%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.humorLevel.toFloat(),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(humorLevel = v.toInt()) } },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = AuroraViolet, activeTrackColor = AuroraViolet),
                    )
                    Text("Conciseness: ${settings.concisenessLevel}%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.concisenessLevel.toFloat(),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(concisenessLevel = v.toInt()) } },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan),
                    )

                    SectionHeader(Icons.Rounded.Translate, "Voice Language (18+ & Hinglish)", AuroraEmerald)
                    val quickLanguages = remember {
                        listOf("auto" to "Auto") + MultilingualVoiceRouter.PROFILES.take(10).map { it.code to it.displayName }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickLanguages.forEach { (code, name) ->
                            val selected = settings.preferredLanguageCode.equals(code, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (selected) AuroraEmerald.copy(alpha = 0.24f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (selected) AuroraEmerald else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.clickable { viewModel.updateSettings { it.copy(preferredLanguageCode = code) } },
                            ) {
                                Text(name, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                            }
                        }
                    }

                    Text("Optional Custom Speech Endpoints", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    GlassField("Custom TTS URL (OpenAI /v1/audio/speech)", settings.customTtsEndpoint, { v -> viewModel.updateSettings { it.copy(customTtsEndpoint = v) } })
                    GlassField("Custom TTS API Key (encrypted)", settings.customTtsApiKey, { v -> viewModel.updateSettings { it.copy(customTtsApiKey = v) } }, secret = true)
                    GlassField("Custom STT URL (Whisper /v1/audio/transcriptions)", settings.customSttEndpoint, { v -> viewModel.updateSettings { it.copy(customSttEndpoint = v) } })
                    GlassField("Custom STT API Key (encrypted)", settings.customSttApiKey, { v -> viewModel.updateSettings { it.copy(customSttApiKey = v) } }, secret = true)

                    ToggleRow("Dynamic Island morph (notch & idle)", settings.dynamicIslandEnabled) { v ->
                        viewModel.updateSettings { it.copy(dynamicIslandEnabled = v) }
                    }
                    Text("Idle Auto-Morph: ${settings.dynamicIslandIdleSeconds}s", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = settings.dynamicIslandIdleSeconds.toFloat(),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(dynamicIslandIdleSeconds = v.toInt()) } },
                        valueRange = 10f..120f,
                        colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan),
                    )
                    ToggleRow("Ghost Rehearsal dry-run target previews", settings.ghostRehearsalEnabled) { v ->
                        viewModel.updateSettings { it.copy(ghostRehearsalEnabled = v) }
                    }
                    SectionHeader(Icons.Rounded.SportsEsports, "Gaming Control HUD", AuroraViolet)
                    ToggleRow("Compact Game Reticle & dual-stick overlay", settings.gameHudMode) { v ->
                        viewModel.updateSettings { it.copy(gameHudMode = v) }
                    }
                    Button(
                        onClick = { showAdStudio = true },
                        colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan.copy(alpha = 0.2f), contentColor = AuroraCyan),
                        shape = CircleShape,
                        modifier = Modifier.testTag("open_ad_studio_button"),
                    ) {
                        Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Open Ad Studio (PNG & MP4)")
                    }
                }
            }

            // 3b. Persistent Memory Manager
            LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(Icons.Rounded.Psychology, "Persistent Memory (${memories.size})", AuroraViolet)
                    Text(
                        text = "Facts and preferences Omni remembers across every chat and autonomous task.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newMemoryText,
                            onValueChange = { newMemoryText = it },
                            placeholder = { Text("e.g. Always reply concisely in bullets", color = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AuroraViolet,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                            ),
                        )
                        Surface(
                            shape = CircleShape,
                            color = AuroraViolet.copy(alpha = 0.22f),
                            modifier = Modifier.clickable {
                                if (newMemoryText.isNotBlank()) {
                                    viewModel.addMemory(newMemoryText)
                                    newMemoryText = ""
                                }
                            },
                        ) {
                            androidx.compose.material3.Icon(Icons.Rounded.Add, "Add memory", tint = AuroraViolet, modifier = Modifier.padding(12.dp).size(20.dp))
                        }
                    }
                    memories.forEach { mem ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Switch(
                                checked = mem.enabled,
                                onCheckedChange = { viewModel.toggleMemory(mem.id, it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF060A14), checkedTrackColor = AuroraViolet),
                            )
                            Text(mem.content, style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.weight(1f))
                            androidx.compose.material3.IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                androidx.compose.material3.Icon(Icons.Rounded.DeleteOutline, "Delete memory", tint = TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 4. Away Mode & Proactive Notifications
            LiquidGlassCard(accentGlow = Color(0xFFFFB4A8), accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(Icons.Rounded.NotificationsActive, "Away Mode & Proactive Messaging", Color(0xFFFFB4A8))
                    ToggleRow("Send rich lock-screen updates when away", settings.awayNotificationsEnabled) { v ->
                        viewModel.updateSettings { it.copy(awayNotificationsEnabled = v) }
                    }
                    ToggleRow("Quiet Hours (${settings.quietStartHour}:00 – ${settings.quietEndHour}:00)", settings.quietHoursEnabled) { v ->
                        viewModel.updateSettings { it.copy(quietHoursEnabled = v) }
                    }
                    Text("Message Frequency", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MessageFrequency.entries.forEach { freq ->
                            Surface(
                                shape = CircleShape,
                                color = if (settings.messageFrequency == freq) AuroraCyan.copy(alpha = 0.22f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (settings.messageFrequency == freq) AuroraCyan else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.clickable { viewModel.setMessageFrequency(freq) },
                            ) {
                                Text(freq.label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                            }
                        }
                    }

                    // Telegram Bot Reach-Out
                    ToggleRow("Mirror updates to Telegram Bot", settings.telegramEnabled) { v ->
                        viewModel.updateSettings { it.copy(telegramEnabled = v) }
                    }
                    if (settings.telegramEnabled) {
                        GlassField("Telegram Bot Token", settings.telegramBotToken, { v -> viewModel.updateSettings { it.copy(telegramBotToken = v) } }, secret = true)
                        GlassField("Telegram Chat ID", settings.telegramChatId, { v -> viewModel.updateSettings { it.copy(telegramChatId = v) } })
                    }

                    // ntfy.sh / Webhook
                    ToggleRow("Mirror updates to ntfy.sh", settings.ntfyEnabled) { v ->
                        viewModel.updateSettings { it.copy(ntfyEnabled = v) }
                    }
                    if (settings.ntfyEnabled) {
                        GlassField("ntfy Server URL", settings.ntfyServerUrl, { v -> viewModel.updateSettings { it.copy(ntfyServerUrl = v) } })
                        GlassField("ntfy Topic", settings.ntfyTopic, { v -> viewModel.updateSettings { it.copy(ntfyTopic = v) } })
                    }
                    GlassField("Custom JSON / Discord Webhook (optional)", settings.customWebhookUrl, { v -> viewModel.updateSettings { it.copy(customWebhookUrl = v) } })

                    Text(
                        text = "SMS Self-Fallback is disabled by default because Android restricts silent background SMS unless explicitly granted. Telegram & ntfy.sh are recommended.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )

                    Text("Custom Message / Build-Complete Sound", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MessageSoundPreset.entries.forEach { preset ->
                            val selected = settings.messageSoundPreset.equals(preset.id, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (selected) AuroraViolet.copy(alpha = 0.28f) else Color(0x77131726),
                                border = androidx.compose.foundation.BorderStroke(
                                    0.75.dp,
                                    if (selected) AuroraViolet else Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.clickable {
                                    if (preset == MessageSoundPreset.CUSTOM_URI) {
                                        customSoundPicker.launch(arrayOf("audio/*"))
                                    } else {
                                        viewModel.updateSettings { it.copy(messageSoundPreset = preset.id) }
                                        SoundEffectEngine.playMessageAlert(context, preset, settings.customMessageSoundUri)
                                    }
                                },
                            ) {
                                Text(preset.label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp))
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiagActionButton("Preview Sound", AuroraViolet) {
                            val preset = MessageSoundPreset.entries.firstOrNull {
                                it.id.equals(settings.messageSoundPreset, ignoreCase = true)
                            } ?: MessageSoundPreset.AURORA_CHIME
                            SoundEffectEngine.playMessageAlert(context, preset, settings.customMessageSoundUri)
                        }
                        DiagActionButton("Test Notification", AuroraCyan) {
                            ProactiveNotifier.notifyTaskComplete(
                                context = context,
                                settings = settings,
                                title = "SpaceWalk Check-In",
                                summary = "Omni completed a test background notification. Reply right here!",
                                forceNotify = true,
                            )
                        }
                    }
                }
            }

            // 5. Android Restricted Settings & Permissions Guide
            LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.22f, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(Icons.Rounded.Info, "Android Permissions & Restricted Settings Guide", AuroraCyan)
                    Text(
                        text = "If Accessibility is greyed out after sideloading the APK:\n1. Tap App Info below\n2. Tap the 3-dot menu (top right) → Allow restricted settings\n3. Return to Accessibility → SpaceWalk → Turn On",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PermissionShortcutChip(Icons.Rounded.AccessibilityNew, if (accConnected) "Accessibility ✓" else "Accessibility") {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        PermissionShortcutChip(Icons.Rounded.Info, "App Info") {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }
                        PermissionShortcutChip(Icons.Rounded.Layers, if (Settings.canDrawOverlays(context)) "Overlay ✓" else "Overlay") {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                        }
                        PermissionShortcutChip(Icons.Rounded.Mic, "Mic Settings") {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                AuroraBrandBadge()
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showAdStudio) {
        AdStudioSheet(onDismiss = { showAdStudio = false })
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
    }
}

@Composable
private fun DiagActionButton(label: String, tint: Color, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.16f),
        border = androidx.compose.foundation.BorderStroke(0.75.dp, tint.copy(alpha = 0.55f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun PermissionShortcutChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = Color(0x88141A2D),
        border = androidx.compose.foundation.BorderStroke(0.75.dp, Color.White.copy(alpha = 0.15f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, tint = AuroraCyan, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF060A14), checkedTrackColor = AuroraCyan),
        )
    }
}

@Composable
private fun GlassField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    secret: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AuroraCyan.copy(alpha = 0.7f),
            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = AuroraCyan,
        ),
    )
}

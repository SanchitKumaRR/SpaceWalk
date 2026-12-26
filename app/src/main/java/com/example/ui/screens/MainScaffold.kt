package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.agent.AgentEventBus
import com.example.overlay.FloatingAuroraService
import com.example.ui.theme.AuroraObsidianBackdrop
import com.example.ui.theme.AuroraSprings
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SkyBackdropDeep
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.SkyFill
import com.example.ui.theme.SkySurfaceSolid
import com.example.ui.theme.SkyText
import com.example.ui.theme.SkyText2
import com.example.ui.theme.SkyText3
import com.example.ui.theme.SpaceWalkCreditCard
import com.example.ui.theme.SpaceWalkLogoBadge
import com.example.viewmodel.AuroraViewModel
import kotlinx.coroutines.launch

enum class AuroraTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    SPACEWALK("SpaceWalk", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    STUDIO("Studio", Icons.Rounded.Widgets, Icons.Outlined.Widgets),
    REPORTS("Reports", Icons.Rounded.Description, Icons.Outlined.Description),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable
fun AuroraMainScaffold(viewModel: AuroraViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val settings by viewModel.settings.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val activeReport by viewModel.activeReportModal.collectAsState()
    val activeGame by AgentEventBus.activeGameToPlay.collectAsState()
    val voiceStageVisible by AgentEventBus.voiceStageVisible.collectAsState()
    val voiceAmp by viewModel.voiceEngine.amplitude.collectAsState()
    val isListening by viewModel.voiceEngine.isListening.collectAsState()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsState()
    val vadState by viewModel.voiceEngine.vadState.collectAsState()
    val voiceSource by viewModel.voiceEngine.activeVoiceSource.collectAsState()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsState()
    val needsManualFallback by viewModel.voiceEngine.needsManualFallbackText.collectAsState()

    val geminiLiveStatus by viewModel.geminiLiveClient.status.collectAsState()
    val geminiLiveAmp by viewModel.geminiLiveClient.amplitude.collectAsState()
    val geminiLiveTranscript by viewModel.geminiLiveClient.transcript.collectAsState()
    val geminiLiveUserTranscript by viewModel.geminiLiveClient.userTranscript.collectAsState()
    val geminiLiveError by viewModel.geminiLiveClient.error.collectAsState()
    val geminiLiveMuted by viewModel.geminiLiveClient.isMicMuted.collectAsState()
    val hasGeminiKey = settings.apiKey.trim().startsWith("AIza")

    var showSetupWizard by remember(settings.setupCompleted) { mutableStateOf(!settings.setupCompleted) }
    var showPhoneCheck by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showByokEditor by remember { mutableStateOf(false) }
    var showMotionLab by remember { mutableStateOf(false) }
    var openVoiceInGeminiLive by remember { mutableStateOf(false) }
    var currentTab by remember { mutableStateOf(AuroraTab.SPACEWALK) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.voiceEngine.startListening(
                onResult = { text -> viewModel.sendPrompt(text, attachUrl = true) },
            )
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    LaunchedEffect(showSetupWizard) {
        if (!showSetupWizard && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!ok) notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val triggerMic = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.voiceEngine.startListening(
                onResult = { text -> viewModel.sendPrompt(text, attachUrl = true) },
            )
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val launchFloatingOrb = {
        if (!Settings.canDrawOverlays(context)) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
            )
        } else {
            if (AgentEventBus.isOverlayRunning.value) {
                FloatingAuroraService.stop(context)
            } else {
                FloatingAuroraService.start(context)
            }
        }
    }

    // Show the Opensky-style mountain Setup screen at start (and anytime via More -> Set up again)
    if (showSetupWizard) {
        SpaceWalkSetupWizard(
            viewModel = viewModel,
            onFinish = { showSetupWizard = false },
        )
        return
    }

    if (showMotionLab) {
        BackHandler { showMotionLab = false }
    } else if (currentTab != AuroraTab.SPACEWALK) {
        BackHandler { currentTab = AuroraTab.SPACEWALK }
    }

    AuroraObsidianBackdrop {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = SkySurfaceSolid,
                    drawerContentColor = SkyText,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 16.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SpaceWalkLogoBadge(size = 34.dp, cornerRadius = 10.dp)
                            Column {
                                Text(
                                    text = "SpaceWalk",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SkyText,
                                )
                                Text(
                                    text = "BYOK Voice & Screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SkyText3,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SkyFill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.newChat()
                                    currentTab = AuroraTab.SPACEWALK
                                    scope.launch { drawerState.close() }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = SkyText, modifier = Modifier.size(18.dp))
                                Text("New conversation", style = MaterialTheme.typography.labelLarge, color = SkyText)
                            }
                        }

                        Text("Recent", style = MaterialTheme.typography.labelSmall, color = SkyText3)
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(sessions, key = { it.id }) { s ->
                                Text(
                                    text = s.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                                    color = SkyText2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.selectSession(s.id)
                                            currentTab = AuroraTab.SPACEWALK
                                            scope.launch { drawerState.close() }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 11.dp),
                                )
                            }
                        }

                        SpaceWalkCreditCard(compact = true)
                    }
                }
            },
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                val expanded = maxWidth >= 600.dp

                val contentBlock: @Composable (Modifier) -> Unit = { mod ->
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            fadeIn(AuroraSprings.expand()) togetherWith fadeOut(AuroraSprings.collapse())
                        },
                        label = "tab_morph",
                        modifier = mod,
                    ) { tab ->
                        when (tab) {
                            AuroraTab.SPACEWALK -> HomeChatScreen(
                                viewModel = viewModel,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onLaunchFloatingOrb = launchFloatingOrb,
                                onRequestMicVoice = {
                                    openVoiceInGeminiLive = false
                                    AgentEventBus.voiceStageVisible.value = true
                                    triggerMic()
                                },
                                onRequestGeminiLive = {
                                    openVoiceInGeminiLive = true
                                    AgentEventBus.voiceStageVisible.value = true
                                },
                                onOpenMoreMenu = { showMoreMenu = true },
                                onOpenPhoneCheck = { showPhoneCheck = true },
                                onOpenByokEditor = { showByokEditor = true },
                                onOpenSetup = { showSetupWizard = true },
                            )
                            AuroraTab.STUDIO -> ToolkitsStudioScreen(viewModel = viewModel)
                            AuroraTab.REPORTS -> ReportsScreen(
                                viewModel = viewModel,
                                onOpenSessionInChat = { id ->
                                    viewModel.selectSession(id)
                                    currentTab = AuroraTab.SPACEWALK
                                },
                            )
                            AuroraTab.SETTINGS -> if (showMotionLab) {
                                AnimationGalleryScreen()
                            } else {
                                SettingsDiagnosticsScreen(
                                    viewModel = viewModel,
                                    onLaunchFloatingOrb = launchFloatingOrb,
                                    onOpenMotionLab = { showMotionLab = true },
                                )
                            }
                        }
                    }
                }

                if (expanded) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        NavigationRail(
                            containerColor = SkyBackdropDeep.copy(alpha = 0.88f),
                            contentColor = SkyText,
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            SpaceWalkLogoBadge(size = 32.dp, cornerRadius = 9.dp)
                            Spacer(modifier = Modifier.height(16.dp))
                            AuroraTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SkyText,
                                        indicatorColor = SkyAccent.copy(alpha = 0.35f),
                                        unselectedIconColor = SkyText3,
                                        unselectedTextColor = SkyText3,
                                    ),
                                )
                            }
                        }
                        contentBlock(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        contentBlock(Modifier.weight(1f).fillMaxWidth())
                        NavigationBar(
                            containerColor = SkyBackdropDeep.copy(alpha = 0.94f),
                            contentColor = SkyText,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            AuroraTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SkyText,
                                        indicatorColor = SkyAccent.copy(alpha = 0.35f),
                                        unselectedIconColor = SkyText3,
                                        unselectedTextColor = SkyText3,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Opensky-style diagnostic & More & BYOK dialogs
        if (showPhoneCheck) {
            PhoneCheckDialog(onDismiss = { showPhoneCheck = false })
        }
        if (showMoreMenu) {
            MoreMenuDialog(
                viewModel = viewModel,
                onDismiss = { showMoreMenu = false },
                onOpenPhoneCheck = { showPhoneCheck = true },
                onOpenSetupAgain = { showSetupWizard = true },
                onOpenByokEditor = { showByokEditor = true },
            )
        }
        if (showByokEditor) {
            ByokEditorDialog(
                viewModel = viewModel,
                onDismiss = { showByokEditor = false },
            )
        }

        // Full-Screen Report Modal
        activeReport?.let { report ->
            ReportModalOverlay(
                report = report,
                onReadAloud = { text -> viewModel.voiceEngine.speak(text) },
                onDismiss = { viewModel.closeReportModal() },
            )
        }

        // Full-Screen Sandboxed HTML5 Game Player Modal
        activeGame?.let { (gameTitle, gameHtml) ->
            GamePlayerModal(
                title = gameTitle,
                html = gameHtml,
                onDismiss = { AgentEventBus.closeGamePlayer() },
            )
        }

        // Full-Screen Voice & Gemini Live Stage
        if (voiceStageVisible) {
            VoiceStageOverlay(
                amplitude = voiceAmp,
                isListening = isListening,
                isSpeaking = isSpeaking,
                vadState = vadState,
                voiceSource = voiceSource,
                partialTranscript = partialTranscript,
                needsManualFallback = needsManualFallback,
                onStartListening = triggerMic,
                onStopAllVoice = {
                    viewModel.voiceEngine.stopListening()
                    viewModel.voiceEngine.stopSpeaking()
                },
                onSubmitFallbackText = { text ->
                    viewModel.voiceEngine.dismissManualFallback()
                    AgentEventBus.voiceStageVisible.value = false
                    viewModel.sendPrompt(text, attachUrl = true)
                },
                onDismiss = {
                    viewModel.geminiLiveClient.disconnect()
                    viewModel.voiceEngine.stopListening()
                    AgentEventBus.voiceStageVisible.value = false
                },
                initialGeminiLiveTab = openVoiceInGeminiLive,
                geminiLiveStatus = geminiLiveStatus,
                geminiLiveAmplitude = geminiLiveAmp,
                geminiLiveTranscript = geminiLiveTranscript,
                geminiLiveUserTranscript = geminiLiveUserTranscript,
                geminiLiveError = geminiLiveError,
                geminiLiveMicMuted = geminiLiveMuted,
                geminiLiveVoice = settings.geminiLiveVoice,
                hasGeminiKey = hasGeminiKey,
                onSelectGeminiVoice = { voice -> viewModel.updateSettings { it.copy(geminiLiveVoice = voice) } },
                onStartGeminiLive = {
                    val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    if (!micOk) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.geminiLiveClient.connect(
                            apiKey = settings.apiKey,
                            model = settings.geminiLiveModel,
                            voiceName = settings.geminiLiveVoice,
                        )
                    }
                },
                onStopGeminiLive = { viewModel.geminiLiveClient.disconnect() },
                onToggleGeminiMute = { viewModel.geminiLiveClient.toggleMute() },
                onSendGeminiLiveText = { text -> viewModel.geminiLiveClient.sendTextMessage(text) },
                onOpenByokEditor = { showByokEditor = true },
            )
        }
    }
}

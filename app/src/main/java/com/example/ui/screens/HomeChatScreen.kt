package com.example.ui.screens

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agent.AgentEventBus
import com.example.agent.BlobAskUserPayload
import com.example.agent.BlobCodeExecPayload
import com.example.agent.BlobMorphHelpers
import com.example.agent.BlobMorphMode
import com.example.agent.OverlayCommand
import com.example.agent.ReportPayload
import com.example.agent.ToolDisplayMapper
import com.example.audio.HapticEngine
import com.example.data.AgentStepEntity
import com.example.data.ChatMessageEntity
import com.example.data.EncryptedSettingsStore
import com.example.overlay.BlobAskUserPanel
import com.example.overlay.BlobCodeExecPanel
import com.example.overlay.BlobDrawCanvasPanel
import com.example.ui.theme.AuroraMarkdownView
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.SkyFill
import com.example.ui.theme.SkyIce
import com.example.ui.theme.SkyOk
import com.example.ui.theme.SkyOnLight
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyRim
import com.example.ui.theme.SkyRimSubtle
import com.example.ui.theme.SkyStop
import com.example.ui.theme.SkySurfaceSolid
import com.example.ui.theme.SkyText
import com.example.ui.theme.SkyText2
import com.example.ui.theme.SkyText3
import com.example.ui.theme.SkyWarn
import com.example.ui.theme.SkyWell
import com.example.ui.theme.SpaceWalkLogoBadge
import com.example.ui.theme.SpaceWalkPrimaryButton
import com.example.ui.theme.SpaceWalkSecondaryButton
import com.example.ui.theme.SpaceWalkSheet
import com.example.viewmodel.AuroraViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeChatScreen(
    viewModel: AuroraViewModel,
    onOpenDrawer: () -> Unit,
    onLaunchFloatingOrb: () -> Unit,
    onRequestMicVoice: () -> Unit,
    onRequestGeminiLive: () -> Unit = {},
    onOpenMoreMenu: () -> Unit,
    onOpenPhoneCheck: () -> Unit,
    onOpenByokEditor: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val steps by viewModel.activeSteps.collectAsState()
    val streamingContent by viewModel.streamingContent.collectAsState()
    val streamingThinking by viewModel.streamingThinking.collectAsState()
    val isRunning by AgentEventBus.isRunning.collectAsState()
    val isPaused by AgentEventBus.isPaused.collectAsState()
    val queuedFollowUps by AgentEventBus.queuedFollowUps.collectAsState()
    val isOverlayOn by AgentEventBus.isOverlayRunning.collectAsState()
    val accConnected by AgentEventBus.isAccessibilityConnected.collectAsState()
    val pendingApproval by AgentEventBus.pendingApproval.collectAsState()
    val capturedBitmap by AgentEventBus.capturedBitmap.collectAsState()
    val voiceAmp by viewModel.voiceEngine.amplitude.collectAsState()
    val isListening by viewModel.voiceEngine.isListening.collectAsState()
    val statusText by AgentEventBus.statusText.collectAsState()

    val hasByok = settings.apiKey.isNotBlank() || EncryptedSettingsStore.isLocalServerUrl(settings.baseUrl)
    val overlayGranted = remember(isOverlayOn) { Settings.canDrawOverlays(context) }

    var promptInput by remember { mutableStateOf("") }
    var showEraseDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingContent.length) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.size) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Minimal Opensky-style top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_menu_button"),
            ) {
                Icon(Icons.Rounded.Menu, contentDescription = "History", tint = SkyText)
            }
            Text(
                text = "SpaceWalk",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = SkyText,
                modifier = Modifier
                    .clickable { viewModel.newChat() }
                    .padding(horizontal = 4.dp),
            )
            Spacer(modifier = Modifier.weight(1f))

            // Active BYOK provider pill
            Surface(
                shape = CircleShape,
                color = SkyFill.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, SkyRimSubtle),
                modifier = Modifier
                    .clickable(onClick = onOpenByokEditor)
                    .testTag("byok_status_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (hasByok) SkyOk else SkyWarn),
                    )
                    Text(
                        text = if (hasByok) {
                            settings.providerDisplayName.ifBlank { settings.provider.hostLabel.ifBlank { settings.provider.label } }
                        } else "Add key",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                        color = SkyText,
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = { showEraseDialog = true },
                modifier = Modifier.testTag("erase_context_button"),
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Erase context", tint = SkyText2)
            }
            IconButton(
                onClick = onOpenPhoneCheck,
                modifier = Modifier.testTag("phone_check_button"),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = "Phone check", tint = SkyText2)
            }
            IconButton(
                onClick = onOpenMoreMenu,
                modifier = Modifier.testTag("top_overflow_settings_button"),
            ) {
                Icon(Icons.Rounded.MoreHoriz, contentDescription = "More", tint = SkyText)
            }
        }

        // Erase Context Confirmation Dialog
        if (showEraseDialog) {
            AlertDialog(
                onDismissRequest = { showEraseDialog = false },
                containerColor = SkySurfaceSolid,
                title = { Text("Erase context?", color = SkyText) },
                text = {
                    Text(
                        "Clears this conversation, today’s context memory, queued follow-ups, and any open Canvas or Code panel.",
                        color = SkyText2,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showEraseDialog = false
                            viewModel.eraseAllContext()
                        },
                        modifier = Modifier.testTag("confirm_erase_context_button"),
                    ) {
                        Text("Erase", color = SkyStop, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEraseDialog = false }) {
                        Text("Cancel", color = SkyText2)
                    }
                },
            )
        }

        // Main Body: Clean serene iridescent orb hero OR live conversation feed
        if (messages.isEmpty()) {
            val morphMode by AgentEventBus.blobMorphMode.collectAsState()
            val canvasPayload by AgentEventBus.blobCanvasPayload.collectAsState()
            val codePayload by AgentEventBus.blobCodeExecPayload.collectAsState()
            val askPayload by AgentEventBus.blobAskUserPayload.collectAsState()

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 620.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = if (morphMode == BlobMorphMode.NONE) Arrangement.Center else Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Active Canvas / Code Console / Ask morph panel (only when a tool opens it)
                when (morphMode) {
                    BlobMorphMode.DRAW_CANVAS -> item("morph_canvas") {
                        BlobDrawCanvasPanel(
                            payload = canvasPayload ?: BlobMorphHelpers.starterCanvasPayload(),
                            onCollapse = { AgentEventBus.dismissBlobMorph() },
                        )
                    }
                    BlobMorphMode.CODE_EXEC -> item("morph_code") {
                        BlobCodeExecPanel(
                            payload = codePayload ?: BlobCodeExecPayload(
                                title = "SpaceWalk Code Console",
                                language = "python",
                                code = "print(9272928**28)",
                                output = "Tap Play to run",
                            ),
                            onCollapse = { AgentEventBus.dismissBlobMorph() },
                        )
                    }
                    BlobMorphMode.ASK_USER -> askPayload?.let { q ->
                        item("morph_ask") {
                            BlobAskUserPanel(
                                payload = q,
                                onSubmitAnswer = { ans -> AgentEventBus.submitAskUserAnswer(ans) },
                                onDismiss = { AgentEventBus.dismissBlobMorph() },
                            )
                        }
                    }
                    BlobMorphMode.NONE -> {
                        item("orb_hero") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(134.dp)
                                        .clickable(onClick = onRequestGeminiLive),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SpaceWalkLogoBadge(size = 124.dp, cornerRadius = 62.dp)
                                }
                                Text(
                                    text = "SpaceWalk",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SkyText,
                                )
                                Text(
                                    text = if (hasByok) {
                                        val activeName = settings.providerDisplayName.ifBlank { settings.provider.label }
                                        "$activeName · Gemini Live ready"
                                    } else {
                                        "Gemini Live · ${com.example.data.ProviderCatalog.count}+ providers"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SkyText3,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SpaceWalkPrimaryButton(
                                        text = "Gemini Live",
                                        onClick = onRequestGeminiLive,
                                        modifier = Modifier.testTag("home_gemini_live_button"),
                                    )
                                    SpaceWalkSecondaryButton(
                                        text = if (isOverlayOn) "Stop bar" else "Floating bar",
                                        onClick = onLaunchFloatingOrb,
                                        modifier = Modifier.testTag("launch_omni_pill"),
                                    )
                                }
                                if (!hasByok) {
                                    Text(
                                        text = "Add API key",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = SkyIce,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onOpenByokEditor)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                } else if (!accConnected || !overlayGranted) {
                                    Text(
                                        text = "Finish phone check",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = SkyText2,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onOpenPhoneCheck)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isLatestAssistant = msg.role == "assistant" && msg.id == messages.lastOrNull()?.id
                    val displayContent = if (isLatestAssistant && isRunning && streamingContent.isNotEmpty()) {
                        streamingContent
                    } else msg.content
                    val displayThinking = if (isLatestAssistant && isRunning && streamingThinking.isNotEmpty()) {
                        streamingThinking
                    } else msg.thinking

                    SpaceWalkMessageBubble(
                        message = msg,
                        content = displayContent,
                        thinking = displayThinking,
                        onExpandReport = {
                            viewModel.openReport(
                                ReportPayload(
                                    sessionId = msg.sessionId,
                                    title = msg.attachedUrl ?: "SpaceWalk Report",
                                    markdown = displayContent,
                                    sourceUrl = msg.attachedUrl,
                                ),
                            )
                        },
                    )
                }

                if (steps.isNotEmpty()) {
                    item(key = "steps_card") {
                        SpaceWalkStepsCard(
                            steps = steps,
                            isRunning = isRunning,
                            isPaused = isPaused,
                            onTogglePause = { AgentEventBus.togglePause() },
                            onSaveRoutine = { viewModel.saveLastPromptAsRoutine() },
                        )
                    }
                }

                // Opensky-style Approval Card
                pendingApproval?.let { gate ->
                    item(key = "approval_gate") {
                        SpaceWalkSheet(shape = RoundedCornerShape(20.dp)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = gate.displayTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = SkyText,
                                )
                                Text(
                                    text = gate.argsPreview.ifBlank { gate.description },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                                    color = SkyText2,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    SpaceWalkSecondaryButton(
                                        text = "Don’t allow",
                                        onClick = { AgentEventBus.resolveApproval(false) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    SpaceWalkPrimaryButton(
                                        text = "Allow",
                                        onClick = { AgentEventBus.resolveApproval(true) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer bar styled in Opensky night-blue well
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            capturedBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(SkyFill.copy(alpha = 0.72f))
                        .border(1.dp, SkyIce.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured region",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Text("Screen region attached", style = MaterialTheme.typography.bodySmall, color = SkyText, modifier = Modifier.weight(1f))
                    IconButton(onClick = { AgentEventBus.clearCapturedImage() }) {
                        Icon(Icons.Rounded.Close, "Remove", tint = SkyText2, modifier = Modifier.size(18.dp))
                    }
                }
            }

            AnimatedVisibility(visible = queuedFollowUps.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    queuedFollowUps.forEachIndexed { idx, item ->
                        Surface(
                            shape = CircleShape,
                            color = SkyOk.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, SkyOk.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Queued: ${item.take(24)}", style = MaterialTheme.typography.labelSmall, color = SkyOk)
                                Icon(
                                    Icons.Rounded.Close,
                                    "Remove",
                                    tint = SkyOk,
                                    modifier = Modifier.size(16.dp).clickable { AgentEventBus.removeQueuedFollowUp(idx) },
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SkyWell,
                border = BorderStroke(1.dp, if (settings.quizModeEnabled) SkyOk.copy(alpha = 0.6f) else SkyRim),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.TRIGGER_CIRCLE_TO_SEND))
                        },
                        modifier = Modifier.testTag("composer_circle_button"),
                    ) {
                        Icon(Icons.Rounded.AttachFile, "Attach screen region", tint = SkyText2, modifier = Modifier.size(20.dp))
                    }
                    TextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        placeholder = {
                            Text(
                                text = when {
                                    isRunning -> "Queue a follow-up…"
                                    settings.quizModeEnabled -> "Ask SpaceWalk a quiz…"
                                    else -> "Ask SpaceWalk…"
                                },
                                color = SkyText3,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        maxLines = 4,
                        modifier = Modifier.weight(1f).testTag("chat_prompt_input"),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = SkyText,
                            unfocusedTextColor = SkyText,
                            cursorColor = SkyBlue,
                        ),
                    )
                    IconButton(
                        onClick = onRequestMicVoice,
                        modifier = Modifier.testTag("composer_mic_button"),
                    ) {
                        Icon(Icons.Rounded.Mic, "Voice", tint = if (isListening) SkyBlue else SkyText2, modifier = Modifier.size(20.dp))
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isRunning) SkyPrimary else if (promptInput.isNotBlank() || capturedBitmap != null) SkyPrimary else SkyFill,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (isRunning) {
                                    viewModel.stopAgent()
                                } else if (promptInput.isNotBlank() || capturedBitmap != null) {
                                    HapticEngine.tapLight(context)
                                    viewModel.sendPrompt(promptInput)
                                    promptInput = ""
                                }
                            }
                            .testTag("composer_send_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.Send,
                                contentDescription = if (isRunning) "Stop" else "Send",
                                tint = if (isRunning || promptInput.isNotBlank() || capturedBitmap != null) SkyOnLight else SkyText2,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}



@Composable
private fun SpaceWalkMessageBubble(
    message: ChatMessageEntity,
    content: String,
    thinking: String,
    onExpandReport: () -> Unit,
) {
    val isUser = message.role == "user"
    var showThinking by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        if (isUser) {
            Surface(
                shape = RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp),
                color = SkyAccent,
                modifier = Modifier.widthIn(max = 320.dp),
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        } else {
            SpaceWalkSheet(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (thinking.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SkyFill.copy(alpha = 0.5f))
                                .clickable { showThinking = !showThinking }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (showThinking) "Hide reasoning" else "Show reasoning",
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyIce,
                            )
                            Icon(
                                if (showThinking) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle reasoning",
                                tint = SkyIce,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        AnimatedVisibility(visible = showThinking) {
                            Text(
                                text = thinking,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                                color = SkyText2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SkyWell)
                                    .padding(10.dp),
                            )
                        }
                    }

                    AuroraMarkdownView(markdown = content.ifBlank { "Thinking…" })

                    if (content.length > 260) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Surface(
                                shape = CircleShape,
                                color = SkyFill,
                                modifier = Modifier.clickable(onClick = onExpandReport),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Rounded.OpenInFull, null, tint = SkyIce, modifier = Modifier.size(13.dp))
                                    Text("Open full reply", style = MaterialTheme.typography.labelSmall, color = SkyIce)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceWalkStepsCard(
    steps: List<AgentStepEntity>,
    isRunning: Boolean,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onSaveRoutine: () -> Unit,
) {
    SpaceWalkSheet(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().testTag("agent_steps_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isPaused) "Activity · Paused" else "Activity",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isPaused) SkyWarn else SkyOk,
                )
                if (isRunning) {
                    Surface(
                        shape = CircleShape,
                        color = SkyFill,
                        modifier = Modifier.clickable(onClick = onTogglePause),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, tint = SkyText, modifier = Modifier.size(14.dp))
                            Text(if (isPaused) "Resume" else "Pause", style = MaterialTheme.typography.labelSmall, color = SkyText)
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = SkyFill,
                        modifier = Modifier.clickable(onClick = onSaveRoutine),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, null, tint = SkyIce, modifier = Modifier.size(14.dp))
                            Text("Save", style = MaterialTheme.typography.labelSmall, color = SkyIce)
                        }
                    }
                }
            }
            steps.takeLast(6).forEach { s ->
                val friendly = s.displayLabel.ifBlank { ToolDisplayMapper.friendlyTitle(s.toolName, s.toolArgsJson) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when (s.status) {
                                    "done" -> SkyOk
                                    "error", "denied" -> SkyStop
                                    else -> SkyBlue
                                },
                            ),
                    )
                    Text(
                        text = friendly,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = SkyText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = ToolDisplayMapper.statusBadge(s.status),
                        style = MaterialTheme.typography.labelSmall,
                        color = SkyText3,
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.GeminiLiveClient
import com.example.audio.GeminiLiveStatus
import com.example.audio.VadState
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
import com.example.ui.theme.SkyStop
import com.example.ui.theme.SkyText
import com.example.ui.theme.SkyText2
import com.example.ui.theme.SkyText3
import com.example.ui.theme.SkyViolet
import com.example.ui.theme.SkyWell
import com.example.ui.theme.SpaceWalkPrimaryButton
import com.example.ui.theme.SpaceWalkSecondaryButton
import kotlin.math.abs
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceStageOverlay(
    amplitude: Float,
    isListening: Boolean,
    isSpeaking: Boolean,
    vadState: VadState,
    voiceSource: String,
    partialTranscript: String,
    needsManualFallback: Boolean,
    onStartListening: () -> Unit,
    onStopAllVoice: () -> Unit,
    onSubmitFallbackText: (String) -> Unit,
    onDismiss: () -> Unit,
    // Gemini Live (BYOK WebSocket) props
    initialGeminiLiveTab: Boolean = false,
    geminiLiveStatus: GeminiLiveStatus = GeminiLiveStatus.DISCONNECTED,
    geminiLiveAmplitude: Float = 0f,
    geminiLiveTranscript: String = "",
    geminiLiveUserTranscript: String = "",
    geminiLiveError: String? = null,
    geminiLiveMicMuted: Boolean = false,
    geminiLiveVoice: String = "Puck",
    hasGeminiKey: Boolean = false,
    onSelectGeminiVoice: (String) -> Unit = {},
    onStartGeminiLive: () -> Unit = {},
    onStopGeminiLive: () -> Unit = {},
    onToggleGeminiMute: () -> Unit = {},
    onSendGeminiLiveText: (String) -> Unit = {},
    onOpenByokEditor: () -> Unit = {},
) {
    var useGeminiLive by remember(initialGeminiLiveTab) { mutableStateOf(initialGeminiLiveTab) }
    var textInput by remember { mutableStateOf("") }

    val activeAmp = if (useGeminiLive) geminiLiveAmplitude else amplitude
    val orbScale by animateFloatAsState(
        targetValue = 1f + activeAmp.coerceIn(0f, 1f) * 0.14f,
        animationSpec = tween(140),
        label = "orb_pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(SkyBackdropDeep, SkyBackdrop, SkyBackdropDeep),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        // Subtle iridescent ambient halo matching the SpaceWalk orb
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SkyBlue.copy(alpha = 0.18f + activeAmp * 0.14f), Color.Transparent),
                    center = Offset(w * 0.34f, h * 0.38f),
                    radius = w * 0.72f,
                ),
                radius = w * 0.72f,
                center = Offset(w * 0.34f, h * 0.38f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(SkyViolet.copy(alpha = 0.18f + activeAmp * 0.12f), Color.Transparent),
                    center = Offset(w * 0.68f, h * 0.50f),
                    radius = w * 0.72f,
                ),
                radius = w * 0.72f,
                center = Offset(w * 0.68f, h * 0.50f),
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: Mode switch + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = SkyFill.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, SkyRimSubtle),
                ) {
                    Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(false to "Voice", true to "Gemini Live").forEach { (isLiveTab, label) ->
                            val selected = useGeminiLive == isLiveTab
                            Surface(
                                shape = CircleShape,
                                color = if (selected) SkyPrimary else Color.Transparent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (useGeminiLive && !isLiveTab) onStopGeminiLive()
                                        if (!useGeminiLive && isLiveTab) onStopAllVoice()
                                        useGeminiLive = isLiveTab
                                    }
                                    .testTag(if (isLiveTab) "voice_mode_gemini_live" else "voice_mode_standard"),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (selected) SkyOnLight else SkyText2,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = {
                    onStopGeminiLive()
                    onDismiss()
                }, modifier = Modifier.testTag("voice_stage_close")) {
                    Icon(Icons.Rounded.Close, "Close", tint = SkyText)
                }
            }

            // Center Orb & Status
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(196.dp)
                        .scale(orbScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    SkyBlue.copy(alpha = 0.28f),
                                    SkyViolet.copy(alpha = 0.16f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .clip(CircleShape)
                            .background(SkyBackdropDeep)
                            .border(
                                width = if (geminiLiveStatus == GeminiLiveStatus.LIVE || geminiLiveStatus == GeminiLiveStatus.SPEAKING || isListening) 2.dp else 1.dp,
                                brush = Brush.linearGradient(listOf(SkyBlue, SkyViolet)),
                                shape = CircleShape,
                            ),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_spacewalk_orb_logo),
                            contentDescription = "SpaceWalk voice orb",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (useGeminiLive) {
                        when (geminiLiveStatus) {
                            GeminiLiveStatus.CONNECTING -> "Connecting to Gemini Live…"
                            GeminiLiveStatus.LIVE -> if (geminiLiveMicMuted) "Muted · Gemini Live" else "Listening live…"
                            GeminiLiveStatus.SPEAKING -> "Gemini is speaking…"
                            GeminiLiveStatus.ERROR -> "Gemini Live unavailable"
                            GeminiLiveStatus.DISCONNECTED -> if (hasGeminiKey) "Gemini Live ready" else "Add a Gemini API key"
                        }
                    } else {
                        when {
                            isSpeaking -> "Speaking — tap Stop to interrupt"
                            isListening -> "Listening (${vadState.name.lowercase().replace('_', ' ')})…"
                            needsManualFallback -> "Speech captured — edit or send below"
                            else -> voiceSource
                        }
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = SkyText,
                    textAlign = TextAlign.Center,
                )

                if (useGeminiLive) {
                    geminiLiveError?.let { err ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = SkyStop,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    if (!hasGeminiKey) {
                        Spacer(modifier = Modifier.height(12.dp))
                        SpaceWalkSecondaryButton(
                            text = "Add Gemini API key (AIza...)",
                            onClick = onOpenByokEditor,
                            modifier = Modifier.testTag("gemini_live_add_key_button"),
                        )
                    }
                    if (geminiLiveUserTranscript.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "You: $geminiLiveUserTranscript",
                            style = MaterialTheme.typography.bodySmall,
                            color = SkyText3,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    if (geminiLiveTranscript.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = geminiLiveTranscript,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SkyIce,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GeminiLiveClient.AVAILABLE_VOICES.forEach { v ->
                            val active = geminiLiveVoice.equals(v, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (active) SkyAccent.copy(alpha = 0.42f) else SkyFill.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, if (active) SkyIce.copy(alpha = 0.7f) else SkyRimSubtle),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onSelectGeminiVoice(v) },
                            ) {
                                Text(
                                    text = v,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) SkyText else SkyText2,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                } else if (partialTranscript.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = partialTranscript,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SkyText2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Iridescent cyan-violet live waveform bars
                Canvas(modifier = Modifier.fillMaxWidth(0.88f).height(44.dp)) {
                    val bars = 18
                    val step = size.width / bars
                    val midY = size.height * 0.5f
                    val energy = (0.16f + activeAmp * 0.84f).coerceIn(0.16f, 1f)
                    for (i in 0 until bars) {
                        val env = 1f - (abs(i - bars / 2f) / (bars / 2f)) * 0.55f
                        val h = (size.height * 0.88f * env * energy * (0.45f + 0.55f * abs(sin(i * 0.7f + activeAmp * 8f)))).coerceAtLeast(5f)
                        val x = i * step + step * 0.5f
                        drawLine(
                            brush = Brush.verticalGradient(listOf(SkyBlue, SkyViolet)),
                            start = Offset(x, midY - h * 0.5f),
                            end = Offset(x, midY + h * 0.5f),
                            strokeWidth = 6f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            // Bottom controls + optional live text send
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val showTextInput = (useGeminiLive && (geminiLiveStatus == GeminiLiveStatus.LIVE || geminiLiveStatus == GeminiLiveStatus.SPEAKING)) ||
                    (!useGeminiLive && needsManualFallback)
                if (showTextInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = {
                                Text(
                                    if (useGeminiLive) "Send a message to Gemini Live…" else "Type message manually…",
                                    color = SkyText3,
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("voice_manual_fallback_input"),
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SkyBlue,
                                unfocusedBorderColor = SkyRimSubtle,
                                focusedContainerColor = SkyWell,
                                unfocusedContainerColor = SkyWell,
                                focusedTextColor = SkyText,
                                unfocusedTextColor = SkyText,
                                cursorColor = SkyBlue,
                            ),
                        )
                        IconButton(
                            onClick = {
                                if (textInput.isNotBlank()) {
                                    if (useGeminiLive) onSendGeminiLiveText(textInput.trim())
                                    else onSubmitFallbackText(textInput.trim())
                                    textInput = ""
                                }
                            },
                            modifier = Modifier.testTag("voice_manual_fallback_send"),
                        ) {
                            Icon(Icons.Rounded.Send, "Send", tint = SkyIce)
                        }
                    }
                }

                if (useGeminiLive) {
                    val liveActive = geminiLiveStatus == GeminiLiveStatus.LIVE ||
                        geminiLiveStatus == GeminiLiveStatus.SPEAKING ||
                        geminiLiveStatus == GeminiLiveStatus.CONNECTING
                    if (liveActive) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = SkyFill,
                                border = BorderStroke(1.dp, SkyRim),
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onToggleGeminiMute)
                                    .testTag("gemini_live_mute"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (geminiLiveMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        contentDescription = if (geminiLiveMicMuted) "Unmute" else "Mute",
                                        tint = if (geminiLiveMicMuted) SkyStop else SkyText,
                                    )
                                }
                            }
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = SkyStop, contentColor = Color.White),
                                shape = CircleShape,
                                onClick = onStopGeminiLive,
                                modifier = Modifier.height(52.dp).testTag("gemini_live_end"),
                            ) {
                                Icon(Icons.Rounded.CallEnd, null, modifier = Modifier.size(18.dp))
                                Text("  End Live")
                            }
                        }
                    } else {
                        SpaceWalkPrimaryButton(
                            text = if (hasGeminiKey) "Start Gemini Live" else "Add Gemini Key",
                            onClick = { if (hasGeminiKey) onStartGeminiLive() else onOpenByokEditor() },
                            modifier = Modifier.testTag("gemini_live_start"),
                        )
                    }
                } else {
                    if (isListening || isSpeaking) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = SkyStop, contentColor = Color.White),
                            shape = CircleShape,
                            onClick = onStopAllVoice,
                            modifier = Modifier.height(52.dp).testTag("voice_stage_stop"),
                        ) {
                            Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(20.dp))
                            Text("  Stop")
                        }
                    } else {
                        SpaceWalkPrimaryButton(
                            text = "Speak",
                            onClick = onStartListening,
                            modifier = Modifier.testTag("voice_stage_listen"),
                        )
                    }
                }
            }
        }
    }
}

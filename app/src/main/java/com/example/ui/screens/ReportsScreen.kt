package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Link
import com.example.agent.AuroraIntelligence
import com.example.agent.ReportPayload
import com.example.audio.HapticEngine
import com.example.audio.SoundEffectEngine
import com.example.ui.theme.AuroraBrandBadge
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraMarkdownView
import com.example.ui.theme.AuroraSprings
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AuroraViewModel
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun ReportsScreen(
    viewModel: AuroraViewModel,
    onOpenSessionInChat: (Long) -> Unit,
) {
    val sessions by viewModel.sessions.collectAsState()
    val routines by viewModel.routines.collectAsState()
    var showRoutinesTab by remember { mutableStateOf(false) }
    var newRoutineTitle by remember { mutableStateOf("") }
    var newRoutinePrompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(if (showRoutinesTab) "Saved Routines" else "Reports & History", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                text = if (showRoutinesTab) "Replay complex tasks & quizzes in one tap" else "Persistent history & synthesized research reports",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "History (${sessions.size})", true to "Routines (${routines.size})").forEach { (isRoutine, label) ->
                    Surface(
                        shape = CircleShape,
                        color = if (showRoutinesTab == isRoutine) AuroraCyan.copy(alpha = 0.22f) else Color(0x77131726),
                        border = androidx.compose.foundation.BorderStroke(
                            0.75.dp,
                            if (showRoutinesTab == isRoutine) AuroraCyan else Color.White.copy(alpha = 0.14f),
                        ),
                        modifier = Modifier.clickable { showRoutinesTab = isRoutine },
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))

            if (showRoutinesTab) {
                LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newRoutineTitle,
                            onValueChange = { newRoutineTitle = it },
                            label = { Text("Routine title", style = MaterialTheme.typography.labelSmall, color = TextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AuroraCyan,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                            ),
                        )
                        OutlinedTextField(
                            value = newRoutinePrompt,
                            onValueChange = { newRoutinePrompt = it },
                            label = { Text("Task prompt to replay", style = MaterialTheme.typography.labelSmall, color = TextSecondary) },
                            maxLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AuroraCyan,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                            ),
                        )
                        Surface(
                            shape = CircleShape,
                            color = AuroraCyan.copy(alpha = 0.22f),
                            modifier = Modifier.clickable {
                                if (newRoutineTitle.isNotBlank() && newRoutinePrompt.isNotBlank()) {
                                    viewModel.saveRoutine(newRoutineTitle, newRoutinePrompt)
                                    newRoutineTitle = ""
                                    newRoutinePrompt = ""
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = AuroraCyan, modifier = Modifier.size(16.dp))
                                Text("Save Routine", style = MaterialTheme.typography.labelMedium, color = AuroraCyan)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(routines, key = { it.id }) { r ->
                        LiquidGlassCard(shape = RoundedCornerShape(18.dp), accentGlow = AuroraCyan, accentAlpha = 0.22f, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    if (r.quizMode) Icons.Rounded.Quiz else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = AuroraCyan,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(r.prompt, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("Runs: ${r.runCount}${if (r.stepHint.isNotBlank()) " • ${r.stepHint}" else ""}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = AuroraCyan.copy(alpha = 0.20f),
                                    modifier = Modifier.clickable { viewModel.runRoutine(r) { onOpenSessionInChat(0L) } },
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, "Run routine", tint = AuroraCyan, modifier = Modifier.padding(12.dp).size(18.dp))
                                }
                                IconButton(onClick = { viewModel.deleteRoutine(r.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete routine", tint = TextMuted, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            } else if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = AuroraViolet.copy(alpha = 0.7f),
                            modifier = Modifier.size(44.dp),
                        )
                        Text("No reports or chats yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = "Start a SpaceWalk research task or Circle-to-Send scan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(sessions, key = { it.id }) { session ->
                        LiquidGlassCard(
                            shape = RoundedCornerShape(20.dp),
                            accentGlow = if (session.isReport) AuroraCyan else AuroraViolet,
                            accentAlpha = 0.25f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (session.isReport) {
                                        viewModel.openSessionAsReport(session)
                                    } else {
                                        onOpenSessionInChat(session.id)
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = if (session.isReport) AuroraCyan else AuroraViolet,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (session.summary.isNotBlank()) {
                                        Text(
                                            text = session.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!session.sourceUrl.isNullOrBlank()) {
                                        Text(
                                            text = "${session.sourceUrl} • ${AuroraIntelligence.domainTier(session.sourceUrl)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AuroraCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteSession(session.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete", tint = TextMuted, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen glassmorphic Markdown report viewer with 1:1 swipe-up rubber-band collapse.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportModalOverlay(
    report: ReportPayload,
    onReadAloud: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val citations = remember(report.markdown) { AuroraIntelligence.extractCitations(report.markdown) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var dragY by remember { mutableFloatStateOf(0f) }

    BackHandler { onDismiss() }

    val collapseProgress = (abs(dragY) / 560f).coerceIn(0f, 0.38f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragY.coerceAtMost(0f)
                scaleX = 1f - collapseProgress * 0.4f
                scaleY = 1f - collapseProgress * 0.5f
                alpha = (1f - collapseProgress * 0.7f).coerceIn(0.45f, 1f)
            }
            .clip(RoundedCornerShape((collapseProgress * 64f).dp))
            .background(Color(0xF2080A14))
            .border(
                width = 0.75.dp,
                brush = Brush.linearGradient(listOf(AuroraCyan.copy(alpha = 0.5f), AuroraViolet.copy(alpha = 0.4f))),
                shape = RoundedCornerShape((collapseProgress * 64f).dp),
            )
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, drag ->
                        if (drag.y < 0f || dragY < 0f) {
                            change.consume()
                            dragY = (dragY + drag.y).coerceAtMost(0f)
                        }
                    },
                    onDragEnd = {
                        if (dragY < -190f) {
                            SoundEffectEngine.playMorphCollapse()
                            HapticEngine.edgeSnapDetent(context)
                            onDismiss()
                        } else {
                            scope.launch {
                                val a = Animatable(dragY)
                                a.animateTo(0f, AuroraSprings.expand()) { dragY = value }
                            }
                        }
                    },
                    onDragCancel = { dragY = 0f },
                )
            },
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(top = 36.dp)) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.width(42.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(report.title, style = MaterialTheme.typography.headlineSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Swipe up to collapse • Aurora — SpaceWalk", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Row {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(AuroraIntelligence.exportReportMarkdown(report.title, report.markdown, citations))) }) {
                        Icon(Icons.Rounded.ContentCopy, "Copy Markdown", tint = TextSecondary)
                    }
                    IconButton(onClick = {
                        val html = AuroraIntelligence.exportReportHtml(report.title, report.markdown, citations)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/html"
                            putExtra(Intent.EXTRA_SUBJECT, report.title)
                            putExtra(Intent.EXTRA_TEXT, html)
                        }
                        context.startActivity(Intent.createChooser(send, "Export HTML report"))
                    }) {
                        Icon(Icons.Rounded.Code, "Export HTML", tint = AuroraEmerald)
                    }
                    IconButton(onClick = { onReadAloud(report.markdown) }) {
                        Icon(Icons.Rounded.VolumeUp, "Read Aloud", tint = AuroraCyan)
                    }
                    IconButton(onClick = {
                        val md = AuroraIntelligence.exportReportMarkdown(report.title, report.markdown, citations)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, md)
                        }
                        context.startActivity(Intent.createChooser(send, "Share Markdown report"))
                    }) {
                        Icon(Icons.Rounded.Share, "Share Markdown", tint = TextSecondary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = TextPrimary)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (citations.isNotEmpty()) {
                    Text("Sources (${citations.size})", style = MaterialTheme.typography.labelMedium, color = AuroraCyan)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        citations.forEach { cite ->
                            Surface(
                                shape = CircleShape,
                                color = Color(0x88141E33),
                                border = androidx.compose.foundation.BorderStroke(0.75.dp, AuroraCyan.copy(alpha = 0.35f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Rounded.Link, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(13.dp))
                                    Text("[${cite.refIndex}] ${cite.domain} • ${cite.tier}", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
                AuroraMarkdownView(markdown = report.markdown)
                Spacer(modifier = Modifier.height(14.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AuroraBrandBadge(compact = true)
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

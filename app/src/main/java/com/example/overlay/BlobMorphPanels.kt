package com.example.overlay

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Undo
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.agent.BlobAskUserPayload
import com.example.agent.BlobCanvasPayload
import com.example.agent.BlobCodeExecPayload
import com.example.agent.BlobDrawCommand
import com.example.agent.BlobMorphHelpers
import com.example.agent.DrawCommandKind
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val panelBg = Color(0xF0070B14)
private val cardFill = Color(0xFF0E1422)
private val borderBrush = Brush.linearGradient(
    listOf(Color(0x882DD4FF), Color(0x33FFFFFF), Color(0x778B7BFF)),
)

private fun parseColorHex(hex: String, fallback: Color = Color(0xFF2DD4FF)): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)

/**
 * **Half-Screen Morphing Drawing Canvas** — Omni morphs into this live obsidian canvas over apps
 * or inside the main app so the model can illustrate diagrams/sketches AND the user can draw right on top.
 */
@Composable
fun BlobDrawCanvasPanel(
    payload: BlobCanvasPayload,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userStrokes = remember(payload.updatedAtMs) { mutableStateListOf<BlobDrawCommand>() }
    var activePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var cleared by remember(payload.updatedAtMs) { mutableStateOf(false) }
    var selectedColor by remember { mutableStateOf("#2DD4FF") }
    val palette = listOf("#2DD4FF", "#8B7BFF", "#10E59D", "#FFB547", "#FF75A0", "#F8FAFC")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 320.dp, max = 440.dp)
            .clip(RoundedCornerShape(26.dp))
            .border(1.dp, borderBrush, RoundedCornerShape(26.dp)),
        color = panelBg,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0x282DD4FF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Brush, contentDescription = "Drawing canvas", tint = Color(0xFF2DD4FF), modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(payload.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFFF8FAFC), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(payload.subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (userStrokes.isNotEmpty()) userStrokes.removeAt(userStrokes.lastIndex) }) {
                        Icon(Icons.Rounded.Undo, "Undo stroke", tint = Color(0xFFCBD5E1))
                    }
                    IconButton(onClick = {
                        userStrokes.clear()
                        activePoints = emptyList()
                        cleared = true
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, "Clear canvas", tint = Color(0xFFCBD5E1))
                    }
                    IconButton(onClick = onCollapse) {
                        Icon(Icons.Rounded.Close, "Collapse to Blob", tint = Color(0xFFF8FAFC))
                    }
                }
            }

            // Live interactive vector + freehand drawing surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(parseColorHex(payload.backgroundHex, Color(0xFF090D16)))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .pointerInput(selectedColor) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                activePoints = listOf(nx to ny)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                activePoints = activePoints + (nx to ny)
                            },
                            onDragEnd = {
                                if (activePoints.size >= 2) {
                                    userStrokes += BlobDrawCommand(
                                        kind = DrawCommandKind.STROKE,
                                        colorHex = selectedColor,
                                        strokeWidth = 6f,
                                        points = activePoints,
                                    )
                                }
                                activePoints = emptyList()
                            },
                            onDragCancel = { activePoints = emptyList() },
                        )
                    },
            ) {
                val allCommands = remember(payload.commands, cleared, userStrokes.size, activePoints.size) {
                    buildList {
                        if (!cleared) addAll(payload.commands)
                        addAll(userStrokes)
                        if (activePoints.size >= 2) {
                            add(BlobDrawCommand(DrawCommandKind.STROKE, colorHex = selectedColor, strokeWidth = 6f, points = activePoints))
                        }
                    }
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Subtle drafting dots
                    var gx = 28f
                    while (gx < size.width) {
                        var gy = 28f
                        while (gy < size.height) {
                            drawCircle(Color.White.copy(alpha = 0.045f), radius = 1.2f, center = Offset(gx, gy))
                            gy += 28f
                        }
                        gx += 28f
                    }
                    allCommands.forEach { cmd ->
                        val c = parseColorHex(cmd.colorHex)
                        val sw = cmd.strokeWidth.coerceIn(1f, 24f)
                        when (cmd.kind) {
                            DrawCommandKind.CLEAR -> Unit
                            DrawCommandKind.LINE -> drawLine(
                                c,
                                Offset(cmd.x1 * size.width, cmd.y1 * size.height),
                                Offset(cmd.x2 * size.width, cmd.y2 * size.height),
                                strokeWidth = sw,
                                cap = StrokeCap.Round,
                            )
                            DrawCommandKind.ARROW -> {
                                val start = Offset(cmd.x1 * size.width, cmd.y1 * size.height)
                                val end = Offset(cmd.x2 * size.width, cmd.y2 * size.height)
                                drawLine(c, start, end, strokeWidth = sw, cap = StrokeCap.Round)
                                val ang = atan2(end.y - start.y, end.x - start.x)
                                val len = 18f
                                drawLine(c, end, Offset(end.x - len * cos(ang - 0.5f), end.y - len * sin(ang - 0.5f)), strokeWidth = sw, cap = StrokeCap.Round)
                                drawLine(c, end, Offset(end.x - len * cos(ang + 0.5f), end.y - len * sin(ang + 0.5f)), strokeWidth = sw, cap = StrokeCap.Round)
                            }
                            DrawCommandKind.RECT -> {
                                val left = minOf(cmd.x1, cmd.x2) * size.width
                                val top = minOf(cmd.y1, cmd.y2) * size.height
                                val w = kotlin.math.abs(cmd.x2 - cmd.x1) * size.width
                                val h = kotlin.math.abs(cmd.y2 - cmd.y1) * size.height
                                if (cmd.filled) drawRect(c, Offset(left, top), Size(w, h))
                                else drawRect(c, Offset(left, top), Size(w, h), style = Stroke(sw))
                            }
                            DrawCommandKind.CIRCLE -> {
                                val center = Offset(cmd.x1 * size.width, cmd.y1 * size.height)
                                val rad = cmd.radius * size.minDimension
                                if (cmd.filled) drawCircle(c, rad, center)
                                else drawCircle(c, rad, center, style = Stroke(sw))
                            }
                            DrawCommandKind.POLYGON -> {
                                if (cmd.points.size >= 3) {
                                    val path = Path().apply {
                                        moveTo(cmd.points[0].first * size.width, cmd.points[0].second * size.height)
                                        for (i in 1 until cmd.points.size) {
                                            lineTo(cmd.points[i].first * size.width, cmd.points[i].second * size.height)
                                        }
                                        close()
                                    }
                                    if (cmd.filled) drawPath(path, c)
                                    else drawPath(path, c, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                            DrawCommandKind.STROKE -> {
                                if (cmd.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(cmd.points[0].first * size.width, cmd.points[0].second * size.height)
                                        for (i in 1 until cmd.points.size) {
                                            lineTo(cmd.points[i].first * size.width, cmd.points[i].second * size.height)
                                        }
                                    }
                                    drawPath(path, c, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                            DrawCommandKind.TEXT -> {
                                if (cmd.text.isNotBlank()) {
                                    val resolvedHex = BlobMorphHelpers.normalizeColorHex(cmd.colorHex, "#F8FAFC")
                                    drawContext.canvas.nativeCanvas.drawText(
                                        cmd.text,
                                        cmd.x1 * size.width,
                                        cmd.y1 * size.height,
                                        android.graphics.Paint().apply {
                                            color = runCatching { android.graphics.Color.parseColor(resolvedHex) }.getOrDefault(android.graphics.Color.WHITE)
                                            textSize = 30f
                                            isAntiAlias = true
                                            textAlign = android.graphics.Paint.Align.CENTER
                                            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Ink swatch selector bar
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    palette.forEach { hex ->
                        val active = hex == selectedColor
                        Box(
                            modifier = Modifier
                                .size(if (active) 28.dp else 22.dp)
                                .clip(CircleShape)
                                .background(parseColorHex(hex))
                                .border(if (active) 2.dp else 0.75.dp, Color.White.copy(alpha = if (active) 0.95f else 0.25f), CircleShape)
                                .clickable { selectedColor = hex },
                        )
                    }
                }
                Text("Omni Canvas • Half-Screen", style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            }
        }
    }
}

/**
 * **Half-Screen Morphing Code Execution Console** — safely runs JavaScript/HTML inside an isolated
 * WebView (zero Java bridge, zero DCL) and pure-Kotlin math expressions with live output.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BlobCodeExecPanel(
    payload: BlobCodeExecPayload,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var codeText by remember(payload.updatedAtMs) { mutableStateOf(payload.code) }
    var runOutput by remember(payload.updatedAtMs) { mutableStateOf(payload.output) }
    var runKey by remember(payload.updatedAtMs) { mutableStateOf(0) }
    val isJsOrWeb = payload.language.lowercase() in setOf("js", "javascript", "html", "web")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 320.dp, max = 440.dp)
            .clip(RoundedCornerShape(26.dp))
            .border(1.dp, borderBrush, RoundedCornerShape(26.dp)),
        color = panelBg,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0x288B7BFF)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Code, "Code execution console", tint = Color(0xFFA78BFA), modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(payload.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFFF8FAFC), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${payload.language.uppercase()} • Isolated Sandbox • ${payload.elapsedMs}ms", style = MaterialTheme.typography.labelSmall, color = if (payload.success) Color(0xFF10E59D) else Color(0xFFFF75A0))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val pyOrMath = BlobMorphHelpers.evaluateSafePythonOrMath(payload.language, codeText)
                        if (pyOrMath != null) {
                            runOutput = pyOrMath
                        } else if (isJsOrWeb) {
                            runKey++
                        } else {
                            runOutput = "Ready (${codeText.lines().size} lines)"
                        }
                    }) {
                        Icon(Icons.Rounded.PlayArrow, "Run code", tint = Color(0xFF10E59D))
                    }
                    IconButton(onClick = onCollapse) {
                        Icon(Icons.Rounded.Close, "Collapse to Blob", tint = Color(0xFFF8FAFC))
                    }
                }
            }

            OutlinedTextField(
                value = codeText,
                onValueChange = { codeText = it },
                modifier = Modifier.fillMaxWidth().weight(0.54f),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = Color(0xFFE2E8F0)),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = cardFill,
                    unfocusedContainerColor = cardFill,
                    focusedBorderColor = Color(0xFF8B7BFF),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                ),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.46f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF04060B))
                    .border(0.75.dp, Color(0x4410E59D), RoundedCornerShape(14.dp)),
            ) {
                if (isJsOrWeb && codeText.isNotBlank()) {
                    val html = remember(codeText, runKey) {
                        if (codeText.contains("<html", true) || codeText.contains("<!doctype", true) || codeText.contains("<canvas", true)) codeText
                        else BlobMorphHelpers.buildSafeJsRunnerHtml(codeText)
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                setBackgroundColor(android.graphics.Color.parseColor("#04060B"))
                                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        },
                    )
                } else {
                    Text(
                        text = runOutput.ifBlank { "✓ Ready — tap Play to execute" },
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = if (payload.success) Color(0xFF6EE7B7) else Color(0xFFFDA4AF),
                    )
                }
            }
        }
    }
}

/**
 * **Half-Screen Morphing Question Card** — when Omni needs clarification from the user,
 * the blob expands smoothly into this crisp interactive card with 48dp option pills & reply box.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlobAskUserPanel(
    payload: BlobAskUserPayload,
    onSubmitAnswer: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember(payload.id) { mutableStateOf("") }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 410.dp)
            .clip(RoundedCornerShape(26.dp))
            .border(1.dp, borderBrush, RoundedCornerShape(26.dp)),
        color = panelBg,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0x2810E59D)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.HelpOutline, "Omni question", tint = Color(0xFF10E59D), modifier = Modifier.size(18.dp))
                    }
                    Text("OMNI ASKS", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp), color = Color(0xFF10E59D))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Dismiss question", tint = Color(0xFF94A3B8))
                }
            }

            Text(
                text = payload.question,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 23.sp),
                color = Color(0xFFF8FAFC),
            )
            if (payload.detail.isNotBlank()) {
                Text(payload.detail, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            }

            if (payload.options.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    payload.options.forEach { opt ->
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(0.85.dp, Color(0x552DD4FF), RoundedCornerShape(14.dp))
                                .clickable { onSubmitAnswer(opt) },
                            color = cardFill,
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Text(opt, style = MaterialTheme.typography.labelLarge, color = Color(0xFFE2E8F0))
                            }
                        }
                    }
                }
            }

            if (payload.allowFreeText) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text(payload.placeholder, color = Color(0xFF64748B)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = cardFill,
                            unfocusedContainerColor = cardFill,
                            focusedBorderColor = Color(0xFF2DD4FF),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                            focusedTextColor = Color(0xFFF8FAFC),
                            unfocusedTextColor = Color(0xFFF8FAFC),
                        ),
                    )
                    Button(
                        onClick = { if (draft.isNotBlank()) onSubmitAnswer(draft.trim()) },
                        modifier = Modifier.height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4FF), contentColor = Color(0xFF04070D)),
                    ) {
                        Icon(Icons.Rounded.Send, "Send answer", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

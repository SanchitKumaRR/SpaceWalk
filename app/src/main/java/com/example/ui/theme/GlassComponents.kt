package com.example.ui.theme

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Ambient obsidian backdrop with iridescent cyan & orchid-violet orb depth matching the logo.
 */
@Composable
fun AuroraObsidianBackdrop(
    modifier: Modifier = Modifier,
    phase: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SkyBackdropDeep,
                        0.45f to SkyBackdrop,
                        1.0f to SkyBackdropDeep,
                    ),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val driftX = kotlin.math.sin(phase.toDouble()).toFloat() * w * 0.05f
            val driftY = kotlin.math.cos(phase.toDouble() * 0.7).toFloat() * h * 0.03f

            // Iridescent cyan top-left halo (mirrors orb highlight)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SkyBlue.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.18f + driftX, h * 0.08f + driftY),
                    radius = w * 0.85f,
                ),
                radius = w * 0.85f,
                center = Offset(w * 0.18f + driftX, h * 0.08f + driftY),
            )
            // Soft orchid-violet bottom-right reflection (mirrors orb bottom sheen)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SkyViolet.copy(alpha = 0.13f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.84f - driftX * 0.4f, h * 0.88f),
                    radius = w * 0.9f,
                ),
                radius = w * 0.9f,
                center = Offset(w * 0.84f - driftX * 0.4f, h * 0.88f),
            )
            // Gentle cobalt center zenith lift
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SkyAccent.copy(alpha = 0.09f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f, h * 0.34f),
                    radius = w * 0.75f,
                ),
                radius = w * 0.75f,
                center = Offset(w * 0.5f, h * 0.34f),
            )
        }
        content()
    }
}

/**
 * SpaceWalk iridescent orb logo lockup.
 */
@Composable
fun AuroraLogoLockup(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
    ) {
        val logoSize = if (compact) 38.dp else 56.dp
        Box(
            modifier = Modifier
                .size(logoSize)
                .clip(CircleShape)
                .background(SkyBackdropDeep)
                .border(
                    width = 0.85.dp,
                    brush = Brush.linearGradient(listOf(SkyBlue.copy(alpha = 0.45f), SkyViolet.copy(alpha = 0.45f))),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.img_spacewalk_orb_logo),
                contentDescription = "SpaceWalk logo",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "SpaceWalk",
                    style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineLarge)
                        .copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
                    color = TextPrimary,
                )
            }
            if (!compact) {
                Text(
                    text = "GEMINI LIVE · 100+ PROVIDERS",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp),
                    color = TextMuted,
                )
            }
        }
    }
}

/**
 * Refined elevated dark glass card with crisp 0.75.dp hairline border.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    fillAlpha: Float = 0.84f,
    rimAngleRadians: Float = 0.6f,
    accentGlow: Color = AuroraCyan,
    accentAlpha: Float = 0.18f,
    borderWidth: Dp = 0.75.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val sx = kotlin.math.cos(rimAngleRadians.toDouble()).toFloat()
    val sy = kotlin.math.sin(rimAngleRadians.toDouble()).toFloat()
    val rimBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to accentGlow.copy(alpha = (accentAlpha * 0.85f).coerceAtMost(0.32f)),
            0.36f to Color.White.copy(alpha = 0.11f),
            1.0f to Color.White.copy(alpha = 0.05f),
        ),
        start = Offset(0f, 0f),
        end = Offset(500f * (0.5f + 0.5f * sx), 300f * (0.5f + 0.5f * sy)),
    )
    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            ObsidianSurfaceElevated.copy(alpha = fillAlpha),
            ObsidianSurface.copy(alpha = (fillAlpha + 0.08f).coerceAtMost(0.96f)),
        ),
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush)
            .border(width = borderWidth, brush = rimBrush, shape = shape),
        content = content,
    )
}

/**
 * Subtle branding badge requested across splash, empty state, report footer, and Settings.
 */
@Composable
fun AuroraBrandBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color(0xFF0E1424).copy(alpha = 0.68f),
        border = androidx.compose.foundation.BorderStroke(
            width = 0.75.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    AuroraCyan.copy(alpha = 0.35f),
                    AuroraViolet.copy(alpha = 0.3f),
                    AuroraEmerald.copy(alpha = 0.25f),
                ),
            ),
        ),
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 5.dp else 7.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 6.dp else 7.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(AuroraCyan, AuroraViolet, AuroraEmerald)),
                    ),
            )
            Text(
                text = "Made by Sanchit Kumar · SpaceWalk",
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
        }
    }
}

/**
 * Spring-driven staggered reveal for cards, lines, and micro-elements (15-30ms stagger).
 */
@Composable
fun StaggeredSpringReveal(
    visible: Boolean,
    delayMs: Long = 0L,
    slideOffsetPx: Float = 26f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            if (delayMs > 0L) delay(delayMs)
            active = true
        } else {
            active = false
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (active) AuroraSprings.expand() else AuroraSprings.collapse(),
        label = "stagger_reveal",
    )
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.coerceIn(0f, 1f)
            translationY = (1f - progress) * slideOffsetPx
            val s = 0.94f + 0.06f * progress
            scaleX = s
            scaleY = s
        },
    ) {
        content()
    }
}

/**
 * Lightweight, zero-dependency Markdown renderer for reports and streaming replies.
 * Handles headings, bullets, numbered items, blockquotes, fenced code blocks, bold, inline code, and URLs.
 */
@Composable
fun AuroraMarkdownView(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = TextPrimary,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotated(block.text, AuroraCyan),
                        style = style.copy(fontWeight = FontWeight.SemiBold),
                        color = if (block.level == 1) AuroraCyan else TextPrimary,
                        modifier = Modifier.padding(top = if (block.level == 1) 6.dp else 4.dp),
                    )
                }

                is MdBlock.Code -> {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(14.dp),
                        fillAlpha = 0.85f,
                        accentGlow = AuroraViolet,
                        accentAlpha = 0.25f,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = block.language.ifBlank { "code" }.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AuroraViolet,
                                )
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(block.code)) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy code",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    lineHeight = 18.sp,
                                    fontFamily = JetBrainsMonoFamily,
                                ),
                                color = Color(0xFFD5E6FF),
                            )
                        }
                    }
                }

                is MdBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(AuroraCyan),
                        )
                        val annotated = buildInlineAnnotated(block.text, AuroraCyan)
                        LinkedBodyText(
                            annotated = annotated,
                            color = textColor,
                            onOpenUrl = { url ->
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MdBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AuroraCyan.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(20.dp)
                                .background(AuroraCyan, CircleShape),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildInlineAnnotated(block.text, AuroraCyan),
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = TextSecondary,
                        )
                    }
                }

                is MdBlock.Paragraph -> {
                    val annotated = buildInlineAnnotated(block.text, AuroraCyan)
                    LinkedBodyText(
                        annotated = annotated,
                        color = textColor,
                        onOpenUrl = { url ->
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkedBodyText(
    annotated: AnnotatedString,
    color: Color,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    @Suppress("DEPRECATION")
    ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium.copy(color = color, lineHeight = 21.sp),
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { ann -> onOpenUrl(ann.item) }
        },
    )
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    if (raw.isBlank()) return emptyList()
    val lines = raw.replace("\r\n", "\n").split("\n")
    val out = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        when {
            trimmed.startsWith("```") -> {
                val lang = trimmed.removePrefix("```").trim()
                val buf = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    if (buf.isNotEmpty()) buf.append('\n')
                    buf.append(lines[i])
                    i++
                }
                out += MdBlock.Code(lang, buf.toString())
            }
            trimmed.startsWith("### ") -> out += MdBlock.Heading(3, trimmed.removePrefix("### "))
            trimmed.startsWith("## ") -> out += MdBlock.Heading(2, trimmed.removePrefix("## "))
            trimmed.startsWith("# ") -> out += MdBlock.Heading(1, trimmed.removePrefix("# "))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") ->
                out += MdBlock.Bullet(trimmed.drop(2))
            trimmed.startsWith("> ") -> out += MdBlock.Quote(trimmed.removePrefix("> "))
            trimmed.isEmpty() -> Unit
            else -> {
                val para = StringBuilder(trimmed)
                while (i + 1 < lines.size) {
                    val next = lines[i + 1].trim()
                    if (next.isEmpty() || next.startsWith("#") || next.startsWith("- ") ||
                        next.startsWith("* ") || next.startsWith("```") || next.startsWith("> ")
                    ) break
                    para.append(' ').append(next)
                    i++
                }
                out += MdBlock.Paragraph(para.toString())
            }
        }
        i++
    }
    return out
}

private val urlRegex = Regex("""https?://[^\s)\]>"]+""")
private val tokenRegex = Regex("""(\*\*[^*]+\*\*|`[^`]+`|https?://[^\s)\]>"]+)""")

private fun buildInlineAnnotated(text: String, linkColor: Color): AnnotatedString =
    buildAnnotatedString {
        var cursor = 0
        for (match in tokenRegex.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = TextPrimary)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            color = AuroraCyan,
                            background = Color(0xFF132238),
                        ),
                    ) {
                        append(" ${token.substring(1, token.length - 1)} ")
                    }
                }
                urlRegex.matches(token) -> {
                    pushStringAnnotation(tag = "URL", annotation = token)
                    withStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ) {
                        append(token)
                    }
                    pop()
                }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }

/**
 * Check whether real window/compose blur is available on this Android version.
 */
fun isRealBlurSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Helper icon pill for quick actions.
 */
@Composable
fun AuroraPillTag(
    text: String,
    color: Color = AuroraCyan,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = CircleShape,
        color = color.copy(alpha = 0.14f),
        border = androidx.compose.foundation.BorderStroke(0.75.dp, color.copy(alpha = 0.42f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
            )
        }
    }
}

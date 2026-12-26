package com.example.ui.theme

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.EncryptedSettingsStore
import kotlin.math.abs
import kotlin.math.sin

/**
 * Custom iridescent SpaceWalk orb logo mark (from user-provided artwork).
 */
@Composable
fun SpaceWalkLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    cornerRadius: Dp = 16.dp,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(SkyBackdropDeep)
            .border(
                width = 0.8.dp,
                brush = Brush.linearGradient(
                    listOf(SkyBlue.copy(alpha = 0.45f), SkyViolet.copy(alpha = 0.45f)),
                ),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_spacewalk_orb_logo),
            contentDescription = "SpaceWalk logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Smoked obsidian glass floating sheet with subtle cyan-to-violet specular rim.
 */
@Composable
fun SpaceWalkSheet(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(SkySurfaceTop, SkySurfaceBottom),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        SkyIce.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.12f),
                        SkyViolet.copy(alpha = 0.26f),
                    ),
                ),
                shape = shape,
            ),
        content = content,
    )
}

/**
 * Primary white pill action button (crisp contrast against obsidian orb backdrop).
 */
@Composable
fun SpaceWalkPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = SkyPrimary,
            contentColor = SkyOnLight,
            disabledContainerColor = SkyPrimary.copy(alpha = 0.42f),
            disabledContentColor = SkyOnLight.copy(alpha = 0.7f),
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = SkyOnLight,
                strokeWidth = 2.2.dp,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            maxLines = 1,
        )
    }
}

/**
 * Secondary smoked glass slate pill button.
 */
@Composable
fun SpaceWalkSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        shape = CircleShape,
        color = SkyFill,
        border = BorderStroke(1.dp, SkyRimSubtle),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
                color = if (enabled) SkyText else SkyText3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Circular translucent back button matching the obsidian setup screens.
 */
@Composable
fun SpaceWalkBackCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = SkyFill.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, SkyRimSubtle),
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = SkyText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Left-edge vertical altimeter ruler that climbs smoothly across Setup steps.
 */
@Composable
fun SpaceWalkAltimeterRuler(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 800),
        label = "altimeter_progress",
    )
    Canvas(modifier = modifier.width(24.dp).fillMaxHeight()) {
        val ticks = 20
        val topPad = size.height * 0.14f
        val bottomPad = size.height * 0.18f
        val usable = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val activeY = size.height - bottomPad - usable * animated

        for (i in 0 until ticks) {
            val f = i.toFloat() / (ticks - 1).coerceAtLeast(1)
            val y = size.height - bottomPad - usable * f
            val dist = abs(y - activeY)
            val isPointer = dist < usable / (ticks * 1.4f)
            val isMajor = i % 5 == 0
            val len = when {
                isPointer -> 20.dp.toPx()
                isMajor -> 11.dp.toPx()
                else -> 6.dp.toPx()
            }
            val color = when {
                isPointer -> SkyIce
                y >= activeY -> SkyBlue.copy(alpha = 0.58f)
                else -> Color.White.copy(alpha = 0.22f)
            }
            drawLine(
                color = color,
                start = Offset(0f, y),
                end = Offset(len, y),
                strokeWidth = if (isPointer) 2.6.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Animated iridescent orb waveform for listening state.
 */
@Composable
fun SpaceWalkMountainWaveform(
    amplitude: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val inf = rememberInfiniteTransition(label = "orb_wave")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(1900, easing = LinearEasing), RepeatMode.Restart),
        label = "orb_phase",
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val baseY = h * 0.88f
        val energy = if (active) (0.38f + amplitude.coerceIn(0f, 1f) * 0.62f) else 0.14f
        val path = Path().apply {
            moveTo(0f, baseY)
            val steps = 36
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val env = sin(t * Math.PI).toFloat()
                val peak = abs(sin((t * 4.5f + phase / (Math.PI * 2f)) * Math.PI)).toFloat()
                val sub = abs(sin((t * 9.0f - phase * 0.6f) * Math.PI)).toFloat()
                val elev = (peak * 0.72f + sub * 0.28f) * env * energy * (h * 0.78f)
                lineTo(w * t, baseY - elev)
            }
            lineTo(w, baseY)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(SkyBlue.copy(alpha = 0.82f), SkyIce, SkyViolet.copy(alpha = 0.85f)),
            ),
        )
    }
}

/**
 * Status dot: green checkmark for Ready/On, amber dash for Off/Needs you.
 */
@Composable
fun SpaceWalkStatusDot(
    ok: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg = if (ok) SkyOk else SkyWarn
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.Check else Icons.Rounded.Remove,
            contentDescription = if (ok) "Ready" else "Off",
            tint = SkyOnLight,
            modifier = Modifier.size(15.dp),
        )
    }
}

/**
 * Minimal top Ask SpaceWalk pill with iridescent cyan-violet accent.
 */
@Composable
fun SpaceWalkAskPill(
    label: String,
    isListening: Boolean,
    isBusy: Boolean,
    amplitude: Float,
    onBarClick: () -> Unit,
    onMicClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = SkySurfaceSolid.copy(alpha = 0.92f),
        border = BorderStroke(
            width = 1.dp,
            brush = if (isListening) {
                Brush.horizontalGradient(listOf(SkyBlue, SkyViolet))
            } else {
                Brush.horizontalGradient(listOf(SkyIce.copy(alpha = 0.28f), SkyViolet.copy(alpha = 0.24f)))
            },
        ),
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(CircleShape)
            .clickable(onClick = onBarClick)
            .testTag("spacewalk_ask_pill"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpaceWalkLogoBadge(size = 34.dp, cornerRadius = 17.dp)

            if (isListening) {
                SpaceWalkMountainWaveform(
                    amplitude = amplitude,
                    active = true,
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp),
                )
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                    color = if (isBusy) SkyText else SkyText2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (isListening || isBusy) {
                Surface(
                    shape = CircleShape,
                    color = SkyPrimary,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onStopClick)
                        .testTag("spacewalk_pill_stop"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop SpaceWalk",
                            tint = SkyOnLight,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(SkyBlue, SkyAccent, SkyViolet)),
                        )
                        .clickable(onClick = onMicClick)
                        .testTag("spacewalk_pill_mic"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Talk to SpaceWalk",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

/**
 * Clickable author & GitHub Star credit block requested by the user.
 */
@Composable
fun SpaceWalkCreditCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    if (compact) {
        Row(
            modifier = modifier
                .clip(CircleShape)
                .clickable { openUrl(EncryptedSettingsStore.GITHUB_REPO_URL) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Star, contentDescription = null, tint = SkyWarn, modifier = Modifier.size(14.dp))
            Text(
                text = "Made by Sanchit Kumar · Star on GitHub",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = SkyText3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SkySurfaceSolid.copy(alpha = 0.68f))
                .border(1.dp, SkyRimSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clickable { openUrl(EncryptedSettingsStore.GITHUB_AUTHOR_URL) },
            ) {
                Text(
                    text = "Made by Sanchit Kumar",
                    style = MaterialTheme.typography.titleSmall,
                    color = SkyText,
                )
                Text(
                    text = "github.com/SanchitKumaRR",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        textDecoration = TextDecoration.Underline,
                    ),
                    color = SkyIce,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { openUrl(EncryptedSettingsStore.GITHUB_REPO_URL) }
                    .padding(vertical = 3.dp),
            ) {
                Icon(Icons.Rounded.Star, contentDescription = "Star on GitHub", tint = SkyWarn, modifier = Modifier.size(15.dp))
                Text(
                    text = "Star at github.com/SanchitKumaRR/SpaceWalk",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        textDecoration = TextDecoration.Underline,
                    ),
                    color = SkyText2,
                )
            }
        }
    }
}

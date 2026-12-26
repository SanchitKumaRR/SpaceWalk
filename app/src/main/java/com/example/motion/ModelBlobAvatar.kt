package com.example.motion

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders ANY of the 125,829,120+ procedural [BlobVariant] designs live on Canvas
 * with sleek minimal glowing pill eyes (no messy comic outlines).
 */
@Composable
fun ModelBlobAvatar(
    variant: BlobVariant,
    modifier: Modifier = Modifier,
    showEyes: Boolean = true,
    animated: Boolean = true,
) {
    val phase = if (animated) {
        val tr = rememberInfiniteTransition(label = "model_blob")
        val p by tr.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(3800, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
        p
    } else 0.15f

    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseR = min(size.width, size.height) * 0.34f
        val tiltDeg = ((variant.morphSlot % 9) - 4) * 3.5f + sin(phase * 2f * PI).toFloat() * 3f
        val breath = 1f + sin(phase * 2f * PI + variant.morphSlot).toFloat() * 0.045f
        val r = baseR * breath

        // Soft radial ambient glow behind every blob
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(variant.color.glow.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.65f,
            ),
            radius = r * 1.65f,
            center = Offset(cx, cy),
        )

        // 1. Halo / Orbit Layer
        when (variant.halo) {
            BlobHaloEffect.SINGLE_ORBIT -> {
                rotate(degrees = phase * 360f, pivot = Offset(cx, cy)) {
                    drawOval(
                        color = variant.color.glow.copy(alpha = 0.55f),
                        topLeft = Offset(cx - r * 1.32f, cy - r * 0.48f),
                        size = Size(r * 2.64f, r * 0.96f),
                        style = Stroke(width = (r * 0.09f).coerceAtLeast(1.2f)),
                    )
                }
            }
            BlobHaloEffect.DUAL_RING -> {
                drawCircle(
                    color = variant.color.primary.copy(alpha = 0.45f),
                    radius = r * 1.24f,
                    center = Offset(cx, cy),
                    style = Stroke(width = (r * 0.07f).coerceAtLeast(1f)),
                )
                drawCircle(
                    color = variant.color.glow.copy(alpha = 0.32f),
                    radius = r * 1.42f,
                    center = Offset(cx, cy),
                    style = Stroke(width = (r * 0.05f).coerceAtLeast(1f)),
                )
            }
            BlobHaloEffect.SPARK_DOTS -> {
                repeat(6) { i ->
                    val ang = phase * 2f * PI + i * (PI / 3.0)
                    val sx = cx + cos(ang).toFloat() * r * 1.28f
                    val sy = cy + sin(ang).toFloat() * r * 1.28f
                    drawCircle(variant.color.glow.copy(alpha = 0.85f), radius = (r * 0.11f).coerceAtLeast(1.6f), center = Offset(sx, sy))
                }
            }
            BlobHaloEffect.CORONA_RAYS -> {
                repeat(8) { i ->
                    val ang = phase * 2f * PI * 0.5f + i * (PI / 4.0)
                    val p1 = Offset(cx + cos(ang).toFloat() * r * 1.06f, cy + sin(ang).toFloat() * r * 1.06f)
                    val p2 = Offset(cx + cos(ang).toFloat() * r * 1.36f, cy + sin(ang).toFloat() * r * 1.36f)
                    drawLine(variant.color.glow.copy(alpha = 0.6f), p1, p2, strokeWidth = (r * 0.08f).coerceAtLeast(1.2f))
                }
            }
            BlobHaloEffect.PULSE_WAVE -> {
                val waveR = r * (1.05f + (phase % 1f) * 0.45f)
                drawCircle(
                    color = variant.color.glow.copy(alpha = (1f - (phase % 1f)) * 0.65f),
                    radius = waveR,
                    center = Offset(cx, cy),
                    style = Stroke(width = (r * 0.07f).coerceAtLeast(1f)),
                )
            }
            BlobHaloEffect.COMET_TAIL -> {
                val ang = phase * 2f * PI
                repeat(4) { k ->
                    val a = ang - k * 0.25
                    val sx = cx + cos(a).toFloat() * r * 1.26f
                    val sy = cy + sin(a).toFloat() * r * 1.26f
                    drawCircle(
                        color = variant.color.glow.copy(alpha = (0.9f - k * 0.2f).coerceAtLeast(0.15f)),
                        radius = (r * (0.13f - k * 0.025f)).coerceAtLeast(1f),
                        center = Offset(sx, sy),
                    )
                }
            }
            BlobHaloEffect.CONSTELLATION -> {
                val pts = List(4) { i ->
                    val a = phase * 2f * PI * 0.3 + i * (PI / 2.0) + 0.4
                    Offset(cx + cos(a).toFloat() * r * 1.28f, cy + sin(a).toFloat() * r * 1.28f)
                }
                for (i in pts.indices) {
                    drawLine(variant.color.glow.copy(alpha = 0.28f), pts[i], pts[(i + 1) % pts.size], strokeWidth = 1f)
                    drawCircle(variant.color.glow.copy(alpha = 0.85f), radius = (r * 0.09f).coerceAtLeast(1.4f), center = pts[i])
                }
            }
            BlobHaloEffect.NONE -> Unit
        }

        // 2. Build Body Shape Path
        val bodyPath = Path().apply {
            val poly = BlobDesignCatalog.buildPolygonPoints(variant.shape, cx, cy, r)
            if (poly.isNotEmpty()) {
                moveTo(poly.first().first, poly.first().second)
                for (i in 1 until poly.size) lineTo(poly[i].first, poly[i].second)
                close()
            } else when (variant.shape) {
                BlobShapeStyle.WAVE_CAPSULE -> addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx - r * 1.08f, top = cy - r * 0.78f,
                        right = cx + r * 1.08f, bottom = cy + r * 0.78f,
                        cornerRadius = CornerRadius(r * 0.78f, r * 0.78f),
                    ),
                )
                BlobShapeStyle.SQUIRCLE_POD -> addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx - r * 0.96f, top = cy - r * 0.96f,
                        right = cx + r * 0.96f, bottom = cy + r * 0.96f,
                        cornerRadius = CornerRadius(r * 0.44f, r * 0.44f),
                    ),
                )
                else -> addOval(
                    androidx.compose.ui.geometry.Rect(
                        left = cx - r, top = cy - r, right = cx + r, bottom = cy + r,
                    ),
                )
            }
        }

        val bodyBrush = Brush.linearGradient(
            colors = listOf(variant.color.glow, variant.color.primary, variant.color.secondary),
            start = Offset(cx - r, cy - r),
            end = Offset(cx + r, cy + r),
        )

        rotate(degrees = if (variant.shape == BlobShapeStyle.AURORA_ORB) 0f else tiltDeg * 0.45f, pivot = Offset(cx, cy)) {
            drawPath(bodyPath, brush = bodyBrush)

            // 3. Surface Finish Texture Overlay clipped inside body
            clipPath(bodyPath) {
                when (variant.finish) {
                    BlobSurfaceFinish.HOLOGRAPHIC -> {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.White.copy(0.28f), Color.Transparent, variant.color.glow.copy(0.32f)),
                                start = Offset(cx - r, cy - r * 0.4f),
                                end = Offset(cx + r, cy + r * 0.8f),
                            ),
                            topLeft = Offset(cx - r * 1.2f, cy - r * 1.2f),
                            size = Size(r * 2.4f, r * 2.4f),
                        )
                    }
                    BlobSurfaceFinish.SCANLINE -> {
                        var y = cy - r
                        while (y < cy + r) {
                            drawLine(Color.Black.copy(alpha = 0.16f), Offset(cx - r * 1.2f, y), Offset(cx + r * 1.2f, y), strokeWidth = (r * 0.06f).coerceAtLeast(1f))
                            y += (r * 0.24f).coerceAtLeast(3f)
                        }
                    }
                    BlobSurfaceFinish.STARFIELD -> {
                        repeat(5) { i ->
                            val sx = cx + sin(i * 2.1 + variant.morphSlot).toFloat() * r * 0.65f
                            val sy = cy + cos(i * 3.1 + variant.morphSlot).toFloat() * r * 0.65f
                            drawCircle(Color.White.copy(0.55f), radius = (r * 0.07f).coerceAtLeast(1f), center = Offset(sx, sy))
                        }
                    }
                    BlobSurfaceFinish.GRID_CORE, BlobSurfaceFinish.WIREFRAME -> {
                        drawLine(Color.White.copy(0.22f), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1f)
                        drawLine(Color.White.copy(0.22f), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1f)
                    }
                    BlobSurfaceFinish.DUOTONE_SPLIT -> {
                        drawRect(
                            color = Color.Black.copy(alpha = 0.20f),
                            topLeft = Offset(cx, cy - r * 1.2f),
                            size = Size(r * 1.3f, r * 2.4f),
                        )
                    }
                    BlobSurfaceFinish.PRISM_FACET -> {
                        val facet = Path().apply {
                            moveTo(cx - r, cy + r)
                            lineTo(cx, cy - r)
                            lineTo(cx + r, cy + r * 0.2f)
                            close()
                        }
                        drawPath(facet, color = Color.White.copy(alpha = 0.18f))
                    }
                    BlobSurfaceFinish.NEON_RING -> {
                        drawCircle(Color.White.copy(0.32f), radius = r * 0.68f, center = Offset(cx, cy), style = Stroke(width = (r * 0.07f).coerceAtLeast(1f)))
                    }
                    BlobSurfaceFinish.PLASMA_SWIRL -> {
                        drawArc(
                            color = Color.White.copy(0.28f),
                            startAngle = phase * 360f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(cx - r * 0.66f, cy - r * 0.66f),
                            size = Size(r * 1.32f, r * 1.32f),
                            style = Stroke(width = (r * 0.09f).coerceAtLeast(1.2f)),
                        )
                    }
                    else -> {
                        // Clean glossy upper highlight
                        drawOval(
                            color = Color.White.copy(alpha = if (variant.finish == BlobSurfaceFinish.LIQUID_METAL) 0.42f else 0.24f),
                            topLeft = Offset(cx - r * 0.56f, cy - r * 0.72f),
                            size = Size(r * 0.92f, r * 0.42f),
                        )
                    }
                }
            }

            if (variant.shape == BlobShapeStyle.PULSE_RING) {
                drawCircle(
                    color = variant.color.glow.copy(alpha = 0.7f),
                    radius = r * 1.06f,
                    center = Offset(cx, cy),
                    style = Stroke(width = (r * 0.08f).coerceAtLeast(1.2f)),
                )
            }
        }

        // 4. Sleek normal glowing pill eyes
        if (showEyes) {
            val eyeColor = Color(variant.eyeAccent.argb)
            val eyeW = (r * 0.20f).coerceAtLeast(2.4f)
            val eyeH = (r * 0.34f).coerceAtLeast(3.8f)
            val eyeSpacing = r * 0.34f
            val eyeY = cy - r * 0.06f
            drawRoundRect(
                color = eyeColor,
                topLeft = Offset(cx - eyeSpacing - eyeW * 0.5f, eyeY - eyeH * 0.5f),
                size = Size(eyeW, eyeH),
                cornerRadius = CornerRadius(eyeW * 0.5f, eyeW * 0.5f),
            )
            drawRoundRect(
                color = eyeColor,
                topLeft = Offset(cx + eyeSpacing - eyeW * 0.5f, eyeY - eyeH * 0.5f),
                size = Size(eyeW, eyeH),
                cornerRadius = CornerRadius(eyeW * 0.5f, eyeW * 0.5f),
            )
        }
    }
}

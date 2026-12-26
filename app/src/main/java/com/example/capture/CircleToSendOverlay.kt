package com.example.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.util.Base64
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.audio.HapticEngine
import com.example.audio.SoundEffectEngine
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraSpaceWalkTheme
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen Circle-to-Send visual lasso capture overlay.
 * Freezes the clean screenshot beneath a translucent obsidian shimmer,
 * tracks a glowing sparkling aurora lasso, snaps a rounded glass crop box,
 * encodes JPEG Base64, and returns the cropped thumbnail right into Omni.
 */
class CircleToSendOverlay(
    private val context: Context,
    private val backgroundBitmap: Bitmap?,
    private val onCaptured: (Bitmap, String) -> Unit,
    private val onDismiss: () -> Unit,
) : SavedStateRegistryOwner, ViewModelStoreOwner {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private var view: ComposeView? = null

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun show() {
        if (view != null) return
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = 24
            }
        }

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@CircleToSendOverlay)
            setViewTreeViewModelStoreOwner(this@CircleToSendOverlay)
            setViewTreeSavedStateRegistryOwner(this@CircleToSendOverlay)
            setContent {
                AuroraSpaceWalkTheme {
                    CircleToSendContent(
                        screenshot = backgroundBitmap,
                        onCropComplete = { bmp, b64 ->
                            dismiss()
                            onCaptured(bmp, b64)
                        },
                        onCancel = {
                            dismiss()
                            onDismiss()
                        },
                    )
                }
            }
        }
        view = composeView
        val added = runCatching {
            wm.addView(composeView, params)
            true
        }.getOrDefault(false)
        if (!added) {
            view = null
            runCatching {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
                store.clear()
            }
            onDismiss()
        }
    }

    fun dismiss() {
        val v = view ?: return
        view = null
        if (v.isAttachedToWindow) {
            runCatching { wm.removeViewImmediate(v) }
        } else {
            runCatching { wm.removeView(v) }
        }
        runCatching {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
    }
}

@Composable
private fun CircleToSendContent(
    screenshot: Bitmap?,
    onCropComplete: (Bitmap, String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val points = remember { mutableStateListOf<Offset>() }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var snappedRect by remember { mutableStateOf<Pair<Offset, Size>?>(null) }
    var tickCounter by remember { mutableStateOf(0) }

    val snapScale by animateFloatAsState(
        targetValue = if (snappedRect != null) 1f else 0.96f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "lasso_snap",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewSize = it }
            .background(Color(0xFF060912).copy(alpha = 0.54f))
            .pointerInput(screenshot) {
                detectDragGestures(
                    onDragStart = { start ->
                        snappedRect = null
                        points.clear()
                        points.add(start)
                        HapticEngine.lassoTick(context)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        points.add(change.position)
                        tickCounter++
                        if (tickCounter % 7 == 0) HapticEngine.lassoTick(context)
                    },
                    onDragEnd = {
                        if (points.size < 4 || viewSize.width <= 0 || viewSize.height <= 0) {
                            points.clear()
                            return@detectDragGestures
                        }
                        val minX = points.minOf { it.x }.coerceIn(0f, viewSize.width.toFloat())
                        val maxX = points.maxOf { it.x }.coerceIn(0f, viewSize.width.toFloat())
                        val minY = points.minOf { it.y }.coerceIn(0f, viewSize.height.toFloat())
                        val maxY = points.maxOf { it.y }.coerceIn(0f, viewSize.height.toFloat())
                        val w = (maxX - minX).coerceAtLeast(48f)
                        val h = (maxY - minY).coerceAtLeast(48f)
                        snappedRect = Offset(minX, minY) to Size(w, h)
                        SoundEffectEngine.playLassoSnap()
                        HapticEngine.lassoSnap(context)

                        val cropped = cropBitmap(screenshot, minX, minY, w, h, viewSize)
                        val b64 = encodeJpegBase64(cropped)
                        onCropComplete(cropped, b64)
                    },
                    onDragCancel = { points.clear() },
                )
            },
    ) {
        if (screenshot != null) {
            Image(
                bitmap = screenshot.asImageBitmap(),
                contentDescription = "Frozen screen capture for Circle to Send",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.72f },
            )
        }

        // Translucent aurora shimmer veil
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0B1024).copy(alpha = 0.42f),
                            Color(0xFF080D1B).copy(alpha = 0.25f),
                            Color(0xFF091D1A).copy(alpha = 0.45f),
                        ),
                    ),
                ),
        )

        // Glowing sparkling aurora lasso trail
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = snapScale
                    scaleY = snapScale
                },
        ) {
            if (points.size >= 2) {
                val path = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        val prev = points[i - 1]
                        val curr = points[i]
                        quadraticTo(prev.x, prev.y, (prev.x + curr.x) * 0.5f, (prev.y + curr.y) * 0.5f)
                    }
                }
                // Soft outer aura glow
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(listOf(AuroraCyan, AuroraViolet, AuroraEmerald)),
                    style = Stroke(width = 22f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    alpha = 0.45f,
                )
                // Crisp luminous inner thread
                drawPath(
                    path = path,
                    color = Color.White,
                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                // Sparkle trail dots
                points.forEachIndexed { idx, p ->
                    if (idx % 4 == 0) {
                        drawCircle(
                            color = if (idx % 8 == 0) AuroraCyan else Color.White,
                            radius = if (idx % 8 == 0) 6f else 3.5f,
                            center = p,
                        )
                    }
                }
            }

            snappedRect?.let { (tl, sz) ->
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(AuroraCyan, AuroraViolet, AuroraEmerald)),
                    topLeft = tl,
                    size = sz,
                    cornerRadius = CornerRadius(32f, 32f),
                    style = Stroke(width = 6f),
                )
            }
        }

        // Floating glass header pill
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 20.dp, end = 20.dp),
            shape = CircleShape,
            color = Color(0xCC0A0E18),
            border = androidx.compose.foundation.BorderStroke(
                0.75.dp,
                Brush.horizontalGradient(listOf(AuroraCyan.copy(alpha = 0.6f), AuroraViolet.copy(alpha = 0.6f))),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CropFree,
                    contentDescription = null,
                    tint = AuroraCyan,
                    modifier = Modifier.size(18.dp),
                )
                Column {
                    Text(
                        text = "Circle anything to send to Omni",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    if (screenshot == null) {
                        Text(
                            text = "Enable Accessibility for live screen grab",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }

        // Cancel button (48dp touch target)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp),
            shape = CircleShape,
            color = Color(0xCC0D1220),
            border = androidx.compose.foundation.BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f)),
        ) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel Circle to Send",
                    tint = TextPrimary,
                )
            }
        }
    }
}

private fun cropBitmap(
    source: Bitmap?,
    minX: Float,
    minY: Float,
    width: Float,
    height: Float,
    viewSize: IntSize,
): Bitmap {
    if (source == null || source.isRecycled || viewSize.width <= 0 || viewSize.height <= 0) {
        return Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
    }
    return runCatching {
        val safeSource = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: source
        } else {
            source
        }
        val sx = safeSource.width.toFloat() / viewSize.width.toFloat()
        val sy = safeSource.height.toFloat() / viewSize.height.toFloat()
        val x = (minX * sx).toInt().coerceIn(0, max(0, safeSource.width - 1))
        val y = (minY * sy).toInt().coerceIn(0, max(0, safeSource.height - 1))
        val w = (width * sx).toInt().coerceIn(1, max(1, safeSource.width - x))
        val h = (height * sy).toInt().coerceIn(1, max(1, safeSource.height - y))
        val cropped = Bitmap.createBitmap(safeSource, x, y, w, h)
        // Scale down if huge to keep Base64 fast and token-efficient
        val maxDim = 960
        val longest = max(cropped.width, cropped.height)
        if (longest > maxDim) {
            val ratio = maxDim.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(cropped, max(1, (cropped.width * ratio).toInt()), max(1, (cropped.height * ratio).toInt()), true)
        } else cropped
    }.getOrElse {
        Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
    }
}

private fun encodeJpegBase64(bitmap: Bitmap): String = runCatching {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrDefault("")

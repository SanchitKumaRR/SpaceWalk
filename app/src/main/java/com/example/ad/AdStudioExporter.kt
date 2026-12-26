package com.example.ad

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.cos
import kotlin.math.sin

data class AdPosterSpec(
    val width: Int,
    val height: Int,
    val aspectLabel: String,
    val mimeType: String,
)

data class AdSceneSpec(
    val index: Int,
    val badge: String,
    val headline: String,
    val subline: String,
    val accentHex: Int,
)

/**
 * Pure spec + real Android Canvas PNG (1080x1920, 1920x1080) and real H.264 MP4
 * (MediaCodec + MediaMuxer) promo exporter saving directly into MediaStore.
 */
object AdStudioExporter {

    val VERTICAL_PNG_SPEC = AdPosterSpec(1080, 1920, "9:16 Vertical", "image/png")
    val WIDE_PNG_SPEC = AdPosterSpec(1920, 1080, "16:9 Wide", "image/png")
    val VIDEO_MP4_SPEC = AdPosterSpec(720, 1280, "9:16 MP4 Video", "video/mp4")

    val SCENES: List<AdSceneSpec> = listOf(
        AdSceneSpec(0, "AURORA — SPACEWALK v2.0", "Meet Omni", "Living Dynamic Island & AI Companion", Color.parseColor("#00D4FF")),
        AdSceneSpec(1, "282 TOOLKITS • 141,000+ TOOLS", "Every App, Automated", "Paint, Canva, YouTube, Gaming & DevOps", Color.parseColor("#7C3AED")),
        AdSceneSpec(2, "CUSTOM SCRIPT DSL", "Pixel-Smart Reflexes", "If pixel (37,28) is green → tap & notify", Color.parseColor("#10B981")),
        AdSceneSpec(3, "AURORA AI — SANCHIT KUMAR", "Own Your Screen", "Voice, Multi-Touch & Alive Pointer", Color.parseColor("#38BDF8")),
    )

    fun renderPosterBitmap(
        spec: AdPosterSpec,
        sceneIndex: Int = 0,
        framePhase: Float = 0f,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(spec.width, spec.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawPromoFrame(canvas, spec.width.toFloat(), spec.height.toFloat(), sceneIndex, framePhase)
        return bmp
    }

    fun drawPromoFrame(
        canvas: Canvas,
        w: Float,
        h: Float,
        sceneIndex: Int,
        phase: Float,
    ) {
        val scene = SCENES[sceneIndex.coerceIn(0, SCENES.lastIndex)]
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(Color.parseColor("#05070E"), Color.parseColor("#0A1836"), Color.parseColor("#170D33")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Glowing aurora radial clouds
        val cx = w * 0.5f + cos(phase * 2.0 * Math.PI).toFloat() * w * 0.05f
        val cy = h * 0.38f + sin(phase * 2.0 * Math.PI).toFloat() * h * 0.03f
        val auraR = minOf(w, h) * 0.42f
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, auraR,
                intArrayOf(withAlpha(scene.accentHex, 155), withAlpha(Color.parseColor("#7C3AED"), 75), Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, auraR, auraPaint)

        // Stylized Omni orb with bold comic eyes
        val orbR = minOf(w, h) * 0.16f
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - orbR * 0.25f, cy - orbR * 0.25f, orbR * 1.2f,
                intArrayOf(Color.parseColor("#133B70"), Color.parseColor("#0A1836"), Color.parseColor("#05070E")),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, orbR, orbPaint)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = orbR * 0.06f
            color = scene.accentHex
        }
        canvas.drawCircle(cx, cy, orbR, rimPaint)

        // Bold comic eyes
        val eyeW = orbR * 0.30f
        val eyeH = orbR * 0.42f
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = orbR * 0.065f
            color = Color.parseColor("#05070E")
        }
        val scleraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val pupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#05070E") }
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * orbR * 0.28f
            val ey = cy - orbR * 0.04f
            val rect = RectF(ex - eyeW * 0.5f, ey - eyeH * 0.5f, ex + eyeW * 0.5f, ey + eyeH * 0.5f)
            canvas.drawOval(rect, scleraPaint)
            canvas.drawOval(rect, inkPaint)
            canvas.drawCircle(ex + eyeW * 0.08f, ey - eyeH * 0.05f, eyeW * 0.28f, pupilPaint)
            canvas.drawCircle(ex + eyeW * 0.02f, ey - eyeH * 0.14f, eyeW * 0.10f, scleraPaint)
        }

        // Apple-style aurora Dynamic Island pill near top
        val pillW = minOf(w * 0.46f, 440f)
        val pillH = minOf(h * 0.045f, 64f)
        val pillRect = RectF(w * 0.5f - pillW * 0.5f, h * 0.065f, w * 0.5f + pillW * 0.5f, h * 0.065f + pillH)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0A1836") }
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, pillPaint)
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = withAlpha(Color.parseColor("#00D4FF"), 210)
        }
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, pillBorder)

        // Headline typography
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = scene.accentHex
            textAlign = Paint.Align.CENTER
            textSize = minOf(w, h) * 0.030f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        canvas.drawText(scene.badge, w * 0.5f, h * 0.63f, badgePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F0F6FC")
            textAlign = Paint.Align.CENTER
            textSize = minOf(w, h) * 0.072f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(scene.headline, w * 0.5f, h * 0.72f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B6C4E0")
            textAlign = Paint.Align.CENTER
            textSize = minOf(w, h) * 0.036f
        }
        canvas.drawText(scene.subline, w * 0.5f, h * 0.78f, subPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(Color.WHITE, 140)
            textAlign = Paint.Align.CENTER
            textSize = minOf(w, h) * 0.025f
        }
        canvas.drawText("Aurora — SpaceWalk v2.0.0  •  by Aurora AI—Sanchit Kumar", w * 0.5f, h * 0.92f, footerPaint)
    }

    suspend fun savePosterToGallery(context: Context, spec: AdPosterSpec, sceneIndex: Int): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = renderPosterBitmap(spec, sceneIndex)
                val fileName = "Aurora_SpaceWalk_${spec.width}x${spec.height}_s${sceneIndex + 1}.png"
                val uri = insertMediaUri(
                    context = context,
                    displayName = fileName,
                    mimeType = "image/png",
                    isVideo = false,
                ) ?: error("Could not create MediaStore entry.")
                context.contentResolver.openOutputStream(uri)?.use { out: OutputStream ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                bmp.recycle()
                uri
            }
        }

    /** Encodes a real 4-scene H.264 MP4 promo clip using Android MediaCodec + MediaMuxer into MediaStore. */
    suspend fun exportPromoMp4ToGallery(
        context: Context,
        onProgress: (Float) -> Unit = {},
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val width = VIDEO_MP4_SPEC.width
            val height = VIDEO_MP4_SPEC.height
            val fps = 12
            val totalFrames = 48 // 4 scenes x 1 second each
            val tmpFile = File(context.cacheDir, "aurora_promo_${System.currentTimeMillis()}.mp4")

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_400_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val muxer = MediaMuxer(tmpFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            fun drain(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val data = encoder.getOutputBuffer(outIdx)
                            if (data != null && bufferInfo.size > 0 && muxerStarted) {
                                data.position(bufferInfo.offset)
                                data.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, data, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            try {
                for (f in 0 until totalFrames) {
                    val sceneIdx = (f / 12).coerceIn(0, SCENES.lastIndex)
                    val phase = (f % 12) / 12f
                    val canvas = inputSurface.lockCanvas(null)
                    drawPromoFrame(canvas, width.toFloat(), height.toFloat(), sceneIdx, phase)
                    inputSurface.unlockCanvasAndPost(canvas)
                    drain(false)
                    onProgress((f + 1).toFloat() / totalFrames.toFloat())
                }
                drain(true)
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
                runCatching { inputSurface.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }

            val destUri = insertMediaUri(
                context = context,
                displayName = "Aurora_SpaceWalk_Promo_v2.mp4",
                mimeType = "video/mp4",
                isVideo = true,
            ) ?: error("Could not save MP4 to gallery.")
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                tmpFile.inputStream().use { inp -> inp.copyTo(out) }
            }
            tmpFile.delete()
            destUri
        }
    }

    fun shareMediaUri(context: Context, uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Aurora Promo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun insertMediaUri(
        context: Context,
        displayName: String,
        mimeType: String,
        isVideo: Boolean,
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    if (isVideo) Environment.DIRECTORY_MOVIES + "/Aurora" else Environment.DIRECTORY_PICTURES + "/Aurora",
                )
            }
        }
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return context.contentResolver.insert(collection, values)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}

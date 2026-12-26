package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ProjectBotEntity
import com.example.motion.BlobDesignCatalog
import com.example.motion.ModelBlobAvatar
import com.example.projects.DramaArgumentEvent
import com.example.projects.JailedBlobRecord
import com.example.projects.PersonaDramaCatalog
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class CityDistrictPod(
    val id: String,
    val name: String,
    val subtitle: String,
    val xFrac: Float,
    val yFrac: Float,
    val wFrac: Float,
    val hFrac: Float,
    val tintHex: String,
    val isJail: Boolean = false,
)

/** Massive 12-district interactive Aurora Megacity map with live skytrains, Jail, Lab, Courtroom, Cafe & more! */
object AuroraMegacityDistricts {
    val all: List<CityDistrictPod> = listOf(
        CityDistrictPod("lab", "AURORA LAB", "Command & Projects", 0.50f, 0.46f, 0.24f, 0.22f, "#2DD4FF"),
        CityDistrictPod("jail", "CITY JAIL", "60m Penalty Cells", 0.80f, 0.24f, 0.24f, 0.22f, "#FF5A79", isJail = true),
        CityDistrictPod("court", "DRAMA COURT", "Dispute Tribunal", 0.78f, 0.56f, 0.20f, 0.16f, "#F472B6"),
        CityDistrictPod("foundry", "CODE FOUNDRY", "Builds & Sandbox", 0.20f, 0.24f, 0.22f, 0.18f, "#8B7BFF"),
        CityDistrictPod("cafe", "CALM CAFE", "Zen Cooldown Lounge", 0.20f, 0.52f, 0.20f, 0.16f, "#10E59D"),
        CityDistrictPod("hub", "SKYTRAIN HUB", "Fast Transit Ring", 0.50f, 0.18f, 0.24f, 0.13f, "#38BDF8"),
        CityDistrictPod("arcade", "ARCADE PLAZA", "HTML5 Games & Chess", 0.18f, 0.80f, 0.20f, 0.15f, "#FFB547"),
        CityDistrictPod("tower", "NEWS TOWER", "Live Drama Feed", 0.50f, 0.78f, 0.22f, 0.15f, "#A78BFA"),
        CityDistrictPod("hospital", "REBOOT BAY", "Model Recovery", 0.81f, 0.80f, 0.20f, 0.15f, "#34D399"),
        CityDistrictPod("garden", "GLASS GARDEN", "Bio-Dome Park", 0.34f, 0.36f, 0.10f, 0.10f, "#6EE7B7"),
        CityDistrictPod("docks", "DATA HARBOR", "10.5K Nav Dock", 0.66f, 0.36f, 0.10f, 0.10f, "#60A5FA"),
        CityDistrictPod("dome", "OBSERVATORY", "1.2M Sky Dome", 0.34f, 0.64f, 0.10f, 0.10f, "#C4B5FD"),
    )
}

private fun parseDistrictColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Color(0xFF2DD4FF))

/**
 * **Zoomable & Pannable 12-District Aurora Megacity** backed by **1,200,000+ Procedural City Skylines**.
 * Shows live working blobs, **City Jail** with exact crime labels & live **60:00 sentence countdown**,
 * drama arguments feed, and quick jump zoom controls!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoomableAuroraCityView(
    citySeed: Long,
    bots: List<ProjectBotEntity>,
    jailedRecords: List<JailedBlobRecord>,
    dramaEvents: List<DramaArgumentEvent>,
    onShuffleCity: () -> Unit,
    onTriggerDramaRound: () -> Unit,
    onPardonBlob: (Long) -> Unit,
    onWearBlobSeed: (Long, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val citySpec = remember(citySeed) { ProceduralCityCatalog.resolve(citySeed) }
    var scale by remember { mutableFloatStateOf(1.0f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var focusedDistrict by remember { mutableStateOf<CityDistrictPod?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val activeJailed = remember(jailedRecords, nowMs) {
        jailedRecords.filter { !it.isReleased(nowMs) }
    }
    val jailedIds = remember(activeJailed) { activeJailed.map { it.botId }.toSet() }

    val transition = rememberInfiniteTransition(label = "megacity_anim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
        label = "city_phase",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // City Header + Variant ID + Shuffle 1.2M+
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AURORA MEGACITY • ${ProceduralCityCatalog.totalCityVariants / 100_000 / 10.0}M+ SKYLINES",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                    color = citySpec.atmosphere.accentA,
                )
                Text(
                    text = "${citySpec.atmosphere.name} • ${citySpec.styleName}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${citySpec.variantIdText} • ${citySpec.weatherName} • ${citySpec.transitName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onShuffleCity,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF121A2B))
                        .border(0.75.dp, citySpec.atmosphere.accentA.copy(alpha = 0.45f), CircleShape),
                ) {
                    Icon(Icons.Rounded.Shuffle, "Next random city", tint = citySpec.atmosphere.accentA)
                }
            }
        }

        // Quick Action Controls: Zoom In/Out, Focus Jail, Reset, Trigger Drama Round
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CityChip("Zoom +", Icons.Rounded.Add) { scale = (scale + 0.55f).coerceAtMost(3.4f) }
            CityChip("Zoom -", Icons.Rounded.Remove) {
                scale = (scale - 0.55f).coerceAtLeast(1.0f)
                if (scale <= 1.05f) { offsetX = 0f; offsetY = 0f }
            }
            CityChip("Jail (${activeJailed.size})", Icons.Rounded.Gavel, tint = Color(0xFFFF5A79)) {
                scale = 2.4f
                offsetX = -260f
                offsetY = 220f
                focusedDistrict = AuroraMegacityDistricts.all.first { it.isJail }
            }
            CityChip("Reset", Icons.Rounded.CenterFocusStrong) {
                scale = 1.0f; offsetX = 0f; offsetY = 0f; focusedDistrict = null
            }
            Button(
                onClick = onTriggerDramaRound,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5A79), contentColor = Color(0xFF05070D)),
                modifier = Modifier.height(40.dp),
            ) {
                Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Trigger Drama", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
        }

        // Interactive Zoomable & Pannable Megacity Viewport
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(0.9.dp, citySpec.atmosphere.accentA.copy(alpha = 0.42f), RoundedCornerShape(24.dp))
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1.0f, 3.6f)
                        val maxPan = (scale - 1f) * 340f
                        offsetX = (offsetX + pan.x).coerceIn(-maxPan, maxPan)
                        offsetY = (offsetY + pan.y).coerceIn(-maxPan, maxPan)
                    }
                },
        ) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()

            // Animated 1.2M+ Procedural City Skyline Backdrop
            ProceduralCityBackground(seed = citySeed, intensity = 0.78f)

            // Zoomable City World Layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    },
            ) {
                // Connecting Skytrain Loop, Glowing Roads & District Glass Pods
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), phase * 22f)
                    // Outer ring highway linking major city districts
                    drawRoundRect(
                        color = citySpec.atmosphere.accentA.copy(alpha = 0.28f),
                        topLeft = Offset(size.width * 0.14f, size.height * 0.14f),
                        size = Size(size.width * 0.72f, size.height * 0.72f),
                        cornerRadius = CornerRadius(42f, 42f),
                        style = Stroke(width = 3f, pathEffect = dash),
                    )
                    // Central transit crossbars
                    drawLine(citySpec.atmosphere.accentB.copy(alpha = 0.22f), Offset(size.width * 0.5f, size.height * 0.14f), Offset(size.width * 0.5f, size.height * 0.86f), 2.2f, pathEffect = dash)
                    drawLine(citySpec.atmosphere.accentB.copy(alpha = 0.22f), Offset(size.width * 0.14f, size.height * 0.48f), Offset(size.width * 0.86f, size.height * 0.48f), 2.2f, pathEffect = dash)

                    // Draw all 12 liquid-glass districts
                    AuroraMegacityDistricts.all.forEach { d ->
                        val tint = parseDistrictColor(d.tintHex)
                        val rw = d.wFrac * size.width
                        val rh = d.hFrac * size.height
                        val left = d.xFrac * size.width - rw / 2f
                        val top = d.yFrac * size.height - rh / 2f
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color(0xAA0A101E),
                                    tint.copy(alpha = if (d.isJail && activeJailed.isNotEmpty()) 0.26f else 0.14f),
                                ),
                                Offset(left, top),
                                Offset(left + rw, top + rh),
                            ),
                            topLeft = Offset(left, top),
                            size = Size(rw, rh),
                            cornerRadius = CornerRadius(18f, 18f),
                        )
                        drawRoundRect(
                            color = tint.copy(alpha = if (d.isJail) 0.82f else 0.52f),
                            topLeft = Offset(left, top),
                            size = Size(rw, rh),
                            cornerRadius = CornerRadius(18f, 18f),
                            style = Stroke(width = if (d.isJail) 2.4f else 1.5f),
                        )
                        // Neon Jail Cell Bars inside City Jail district!
                        if (d.isJail) {
                            val barCount = 5
                            for (b in 1 until barCount) {
                                val bx = left + (rw * b / barCount)
                                drawLine(
                                    color = Color(0x66FF5A79),
                                    start = Offset(bx, top + 6f),
                                    end = Offset(bx, top + rh - 6f),
                                    strokeWidth = 2f,
                                )
                            }
                        }
                    }

                    // Moving glowing Skytrain pulse along top corridor
                    val tFrac = (phase / 6.28318f) % 1f
                    drawCircle(
                        color = citySpec.atmosphere.accentA,
                        radius = 5f,
                        center = Offset(size.width * (0.14f + tFrac * 0.72f), size.height * 0.14f),
                    )
                    drawCircle(
                        color = citySpec.atmosphere.accentB,
                        radius = 4f,
                        center = Offset(size.width * (0.86f - tFrac * 0.72f), size.height * 0.86f),
                    )
                }

                // District Labels
                AuroraMegacityDistricts.all.forEach { d ->
                    val tint = parseDistrictColor(d.tintHex)
                    val cx = (d.xFrac * wPx).roundToInt()
                    val cy = ((d.yFrac - d.hFrac * 0.36f) * hPx).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(cx - 52, cy - 8) }
                            .width(104.dp)
                            .clickable { focusedDistrict = d },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (d.isJail && activeJailed.isNotEmpty()) "CITY JAIL (${activeJailed.size})" else d.name,
                            fontSize = if (d.wFrac < 0.15f) 6.5.sp else 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }

                // 120 Interactable City Building Pins (tap any building to inspect & act!)
                CityBuildingCatalog.allBuildings.forEach { bld ->
                    val bx = (bld.xFrac * wPx).roundToInt() - 6
                    val by = (bld.yFrac * hPx).roundToInt() - 6
                    val bColor = parseDistrictColor(bld.tintHex)
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(bx, by) }
                            .size(if (bld.category == "Landmark") 11.dp else 7.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(bColor.copy(alpha = if (bld.category == "Landmark") 0.85f else 0.45f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(3.dp))
                            .clickable {
                                focusedDistrict = AuroraMegacityDistricts.all.firstOrNull {
                                    it.name.equals(bld.district, ignoreCase = true)
                                } ?: CityDistrictPod(bld.id, bld.name, "${bld.floors}F • ${bld.status} • ${bld.actionLabel}", bld.xFrac, bld.yFrac, 0.1f, 0.1f, bld.tintHex, bld.actionType == "jail")
                            },
                    )
                }

                // Free roaming/working blobs across districts (non-jailed)
                val freeBots = bots.filter { it.id !in jailedIds }
                val workDistricts = AuroraMegacityDistricts.all.filter { !it.isJail }
                freeBots.forEachIndexed { idx, bot ->
                    val home = workDistricts[idx % workDistricts.size]
                    val sizeDp = LabBlueprintEngine.authoritySizeDp(bot.tier) * 0.62f
                    val ang = phase * (0.8f + (idx % 3) * 0.3f) + idx * 1.3f
                    val bx = (home.xFrac * wPx + cos(ang) * 16f).roundToInt() - 16
                    val by = (home.yFrac * hPx + sin(ang) * 12f).roundToInt() - 12
                    val variant = remember(bot.blobVariantSeed) { BlobDesignCatalog.resolveVariant(bot.blobVariantSeed) }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(bx, by) }
                            .clickable { onWearBlobSeed(bot.blobVariantSeed, bot.name, bot.role) },
                    ) {
                        ModelBlobAvatar(variant = variant, modifier = Modifier.size(sizeDp), showEyes = true)
                    }
                }

                // JAILED BLOBS physically locked inside the **City Jail** with crime tag & 60:00 timer!
                val jailPod = AuroraMegacityDistricts.all.first { it.isJail }
                activeJailed.take(4).forEachIndexed { idx, inmate ->
                    val jx = ((jailPod.xFrac - 0.06f + (idx % 2) * 0.11f) * wPx).roundToInt() - 18
                    val jy = ((jailPod.yFrac - 0.02f + (idx / 2) * 0.08f) * hPx).roundToInt() - 14
                    val variant = remember(inmate.blobSeed) { BlobDesignCatalog.resolveVariant(inmate.blobSeed) }
                    Column(
                        modifier = Modifier
                            .offset { IntOffset(jx, jy) }
                            .clickable { onWearBlobSeed(inmate.blobSeed, inmate.botName, "Jailed • ${inmate.remainingLabel(nowMs)}") },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color(0xFFFF5A79), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            ModelBlobAvatar(variant = variant, modifier = Modifier.size(28.dp), showEyes = true)
                        }
                        Text(
                            text = inmate.remainingLabel(nowMs),
                            fontSize = 6.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF8BA0),
                        )
                    }
                }
            }

            // Zoom Level HUD Pill
            Surface(
                color = Color(0xCC060912),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape),
            ) {
                Text(
                    text = "%.1fx • Pinch to zoom".format(scale),
                    fontSize = 10.sp,
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        // Focused District Callout
        focusedDistrict?.let { d ->
            Surface(
                color = Color(0xFF0E1422),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(0.75.dp, parseDistrictColor(d.tintHex).copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = parseDistrictColor(d.tintHex))
                        Text(d.subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                    }
                    if (d.id == "cafe") Icon(Icons.Rounded.LocalCafe, null, tint = Color(0xFF10E59D))
                }
            }
        }

        // Live City Jail Roster — shows EXACT CRIME + 60:00 countdown + Pardon button!
        if (activeJailed.isNotEmpty()) {
            Surface(
                color = Color(0xFF160B14),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(0.9.dp, Color(0x88FF5A79), RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "CITY JAIL INMATES • 60-MINUTE SENTENCE (${activeJailed.size})",
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.7.sp),
                        color = Color(0xFFFF7590),
                    )
                    activeJailed.forEach { inmate ->
                        val v = remember(inmate.blobSeed) { BlobDesignCatalog.resolveVariant(inmate.blobSeed) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x22FF5A79))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ModelBlobAvatar(v, modifier = Modifier.size(34.dp), showEyes = true)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${inmate.botName} • ${inmate.personalityTitle}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFFF8FAFC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "Crime: ${inmate.crime}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFDA4AF),
                                    maxLines = 2,
                                )
                                Text(
                                    "Time left: ${inmate.remainingLabel(nowMs)} (victim: ${inmate.victimName})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFCBD5E1),
                                )
                            }
                            Text(
                                text = "Pardon",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF10E59D),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPardonBlob(inmate.botId) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        // Live Drama Argument Feed
        if (dramaEvents.isNotEmpty()) {
            Surface(
                color = Color(0xFF0E131F),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(0.75.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LIVE LAB DRAMA & ARGUMENTS", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), color = Color(0xFFA78BFA))
                    dramaEvents.take(5).forEach { ev ->
                        Text(
                            text = if (ev.disturbedWork) "🚨 ${ev.line}" else "💬 ${ev.line}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (ev.disturbedWork) Color(0xFFFDA4AF) else Color(0xFFCBD5E1),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CityChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = Color(0xFF2DD4FF),
    onClick: () -> Unit,
) {
    Surface(
        color = Color(0xFF0E1422),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(0.75.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color(0xFFE2E8F0))
        }
    }
}

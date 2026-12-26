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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ProjectBotEntity
import com.example.data.ProjectEntity
import com.example.motion.BlobDesignCatalog
import com.example.motion.ModelBlobAvatar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class LabThemePalette(
    val name: String,
    val baseTop: Color,
    val baseBottom: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val glassFill: Color,
    val gridTint: Color,
)

data class LabWorkstation(
    val id: String,
    val label: String,
    val xFrac: Float,
    val yFrac: Float,
    val wFrac: Float,
    val hFrac: Float,
)

data class LabBlueprint(
    val seed: Long,
    val theme: LabThemePalette,
    val layoutVariant: Int,
    val stations: List<LabWorkstation>,
    val corridorLabel: String,
)

/** Deterministic procedural generator creating a unique liquid-glass lab blueprint per project. */
object LabBlueprintEngine {

    private val palettes = listOf(
        LabThemePalette("Cryo Glass Core", Color(0xFF071320), Color(0xFF0A1021), Color(0xFF2DD4FF), Color(0xFF8B7BFF), Color(0x2838BDF8), Color(0x182DD4FF)),
        LabThemePalette("Ion Violet Synth", Color(0xFF100B22), Color(0xFF090D1A), Color(0xFFA78BFA), Color(0xFF38BDF8), Color(0x288B7BFF), Color(0x18A78BFA)),
        LabThemePalette("Emerald Bio-Dome", Color(0xFF061A18), Color(0xFF071019), Color(0xFF10E59D), Color(0xFF2DD4FF), Color(0x2610E59D), Color(0x1810E59D)),
        LabThemePalette("Solar Amber Forge", Color(0xFF1A120A), Color(0xFF0A0D16), Color(0xFFFFB547), Color(0xFF8B7BFF), Color(0x26FFB547), Color(0x18FFB547)),
        LabThemePalette("Rose Quartz Optics", Color(0xFF1B0C18), Color(0xFF090C18), Color(0xFFFF75A0), Color(0xFF67E8F9), Color(0x26FF75A0), Color(0x18FF75A0)),
        LabThemePalette("Cobalt Quantum Bay", Color(0xFF081426), Color(0xFF050811), Color(0xFF60A5FA), Color(0xFF10E59D), Color(0x2660A5FA), Color(0x1860A5FA)),
    )

    private val layouts = listOf("Radial Atrium", "Twin Corridor", "Hex Foundry", "Command Deck")

    fun generate(projectId: Long, title: String): LabBlueprint {
        var h = projectId * 2654435761L
        title.forEach { c -> h = h * 31L + c.code }
        val seed = abs(h)
        val theme = palettes[(seed % palettes.size).toInt()]
        val layoutIdx = ((seed / 7L) % layouts.size).toInt()
        val stations = when (layoutIdx) {
            0 -> listOf(
                LabWorkstation("core", "COMMAND BAY", 0.50f, 0.46f, 0.30f, 0.28f),
                LabWorkstation("dev", "BUILD LAB", 0.19f, 0.24f, 0.24f, 0.22f),
                LabWorkstation("rev", "QA SCANNER", 0.81f, 0.24f, 0.24f, 0.22f),
                LabWorkstation("gfx", "OPTICS BAY", 0.19f, 0.76f, 0.24f, 0.22f),
                LabWorkstation("sfx", "AUDIO POD", 0.81f, 0.76f, 0.24f, 0.22f),
            )
            1 -> listOf(
                LabWorkstation("core", "CENTRAL SPINE", 0.50f, 0.24f, 0.44f, 0.22f),
                LabWorkstation("dev", "SYNTH BENCH", 0.20f, 0.62f, 0.24f, 0.30f),
                LabWorkstation("rev", "VERIFY WING", 0.50f, 0.62f, 0.24f, 0.30f),
                LabWorkstation("gfx", "STUDIO WING", 0.80f, 0.62f, 0.24f, 0.30f),
            )
            2 -> listOf(
                LabWorkstation("core", "REACTOR CORE", 0.50f, 0.50f, 0.30f, 0.26f),
                LabWorkstation("dev", "CODE FORGE", 0.24f, 0.22f, 0.26f, 0.19f),
                LabWorkstation("rev", "CHECK GATE", 0.76f, 0.22f, 0.26f, 0.19f),
                LabWorkstation("gfx", "PIXEL TABLE", 0.24f, 0.80f, 0.26f, 0.19f),
                LabWorkstation("sfx", "WAVE LAB", 0.76f, 0.80f, 0.26f, 0.19f),
            )
            else -> listOf(
                LabWorkstation("core", "BRIDGE", 0.50f, 0.22f, 0.52f, 0.20f),
                LabWorkstation("dev", "FAB BAY", 0.22f, 0.54f, 0.28f, 0.22f),
                LabWorkstation("rev", "REVIEW DOCK", 0.78f, 0.54f, 0.28f, 0.22f),
                LabWorkstation("gfx", "ASSET VAULT", 0.34f, 0.82f, 0.26f, 0.18f),
                LabWorkstation("sfx", "SOUND ROOM", 0.66f, 0.82f, 0.26f, 0.18f),
            )
        }
        return LabBlueprint(
            seed = seed,
            theme = theme,
            layoutVariant = layoutIdx,
            stations = stations,
            corridorLabel = "${layouts[layoutIdx]} • ${theme.name}",
        )
    }

    /** Authority-based Blob size in dp: higher orchestration authority = unmistakably larger Blob! */
    fun authoritySizeDp(tier: Int): Dp = when (tier) {
        0 -> 58.dp // Main Lead Orchestrator
        1 -> 42.dp // SubModel Specialist
        2 -> 28.dp // NanoModel Helper
        else -> 38.dp
    }

    /** Numeric rank so main blobs always sit prominently at the top center bay. */
    fun authorityRank(tier: Int): Int = when (tier) {
        0 -> 3
        1 -> 2
        2 -> 1
        else -> 2
    }
}

/**
 * **Top-Down Liquid Glass Laboratory View** for any open Aurora Project.
 * Changes blueprint, glass tint, and floor layout procedurally for every project.
 * Displays every orchestrated blob moving & pulsing inside its bay — **sized strictly by authority**.
 * Tap any blob to inspect its live job or immediately display it over apps!
 */
@Composable
fun ProjectLiquidGlassLab(
    project: ProjectEntity,
    bots: List<ProjectBotEntity>,
    activeOverlayBlobSeed: Long,
    activeOverlayBlobCustom: Boolean,
    onWearBlob: (ProjectBotEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blueprint = remember(project.id, project.name) {
        LabBlueprintEngine.generate(project.id, project.name)
    }
    var selectedBot by remember(project.id) { mutableStateOf<ProjectBotEntity?>(null) }

    val transition = rememberInfiniteTransition(label = "lab_anim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "lab_phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "lab_pulse",
    )

    val sortedBots = remember(bots) {
        bots.sortedByDescending { LabBlueprintEngine.authorityRank(it.tier) }
    }

    // Assign each bot to a station anchor matching its authority & role
    val botAnchors = remember(sortedBots, blueprint) {
        val core = blueprint.stations.first()
        val others = blueprint.stations.drop(1).ifEmpty { listOf(core) }
        sortedBots.mapIndexed { idx, bot ->
            val rank = LabBlueprintEngine.authorityRank(bot.tier)
            val station = when {
                rank == 3 -> core
                rank == 2 -> others[idx % others.size]
                else -> {
                    // Nano helper orbits near its parent specialist station
                    val parentIdx = sortedBots.indexOfFirst { it.name.equals(bot.spawnedBy, ignoreCase = true) }
                    if (parentIdx >= 0) others[parentIdx % others.size] else others[idx % others.size]
                }
            }
            Triple(bot, station, idx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(blueprint.theme.baseTop, blueprint.theme.baseBottom)))
            .border(
                width = 0.9.dp,
                brush = Brush.linearGradient(
                    listOf(
                        blueprint.theme.accentPrimary.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.14f),
                        blueprint.theme.accentSecondary.copy(alpha = 0.45f),
                    ),
                ),
                shape = RoundedCornerShape(24.dp),
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LIVE LAB • ${blueprint.corridorLabel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                    color = blueprint.theme.accentPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${project.name} (${sortedBots.size} blobs active)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFF8FAFC),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.75.dp, blueprint.theme.accentPrimary.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(blueprint.theme.accentPrimary.copy(alpha = pulse)),
                )
                Text("TOP-DOWN", style = MaterialTheme.typography.labelSmall, color = Color(0xFFE2E8F0))
            }
        }

        // Top-Down Liquid Glass Laboratory Floor
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0x45040812))
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
        ) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()

            // Procedural glass grid, energy corridors, glowing skylights & live link beams
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 36f
                var gx = step
                while (gx < size.width) {
                    drawLine(blueprint.theme.gridTint, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += step
                }
                var gy = step
                while (gy < size.height) {
                    drawLine(blueprint.theme.gridTint, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += step
                }

                // Ambient liquid glass skylight wash
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(blueprint.theme.accentPrimary.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.48f),
                        radius = size.minDimension * 0.62f,
                    ),
                    radius = size.minDimension * 0.62f,
                    center = Offset(size.width * 0.5f, size.height * 0.48f),
                )

                // Energy conduits linking outer bays to the central Command Bay
                val core = blueprint.stations.first()
                val corePt = Offset(core.xFrac * size.width, core.yFrac * size.height)
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), phase * 18f)
                blueprint.stations.drop(1).forEach { st ->
                    val stPt = Offset(st.xFrac * size.width, st.yFrac * size.height)
                    drawLine(
                        color = blueprint.theme.accentPrimary.copy(alpha = 0.40f),
                        start = corePt,
                        end = stPt,
                        strokeWidth = 2.4f,
                        pathEffect = dash,
                    )
                }

                // Liquid-glass workstation pods
                blueprint.stations.forEachIndexed { idx, st ->
                    val rw = st.wFrac * size.width
                    val rh = st.hFrac * size.height
                    val left = st.xFrac * size.width - rw / 2f
                    val top = st.yFrac * size.height - rh / 2f
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (idx == 0) 0.14f else 0.08f),
                                blueprint.theme.glassFill,
                            ),
                            start = Offset(left, top),
                            end = Offset(left + rw, top + rh),
                        ),
                        topLeft = Offset(left, top),
                        size = Size(rw, rh),
                        cornerRadius = CornerRadius(24f, 24f),
                    )
                    drawRoundRect(
                        color = (if (idx == 0) blueprint.theme.accentPrimary else blueprint.theme.accentSecondary).copy(alpha = if (idx == 0) 0.65f else 0.38f),
                        topLeft = Offset(left, top),
                        size = Size(rw, rh),
                        cornerRadius = CornerRadius(24f, 24f),
                        style = Stroke(width = if (idx == 0) 2.2f else 1.4f),
                    )
                }
            }

            // Station glass labels
            blueprint.stations.forEach { st ->
                val cx = (st.xFrac * wPx).roundToInt()
                val cy = ((st.yFrac + st.hFrac * 0.38f) * hPx).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(cx - 56, cy - 10) }
                        .width(112.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = st.label,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB6C4DC).copy(alpha = 0.85f),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        letterSpacing = 0.7.sp,
                    )
                }
            }

            // Animated working blobs — strictly sized by orchestration authority!
            val density = androidx.compose.ui.platform.LocalDensity.current
            botAnchors.forEach { (bot, station, idx) ->
                val sizeDp = LabBlueprintEngine.authoritySizeDp(bot.tier)
                val sizePx = with(density) { sizeDp.toPx() }
                val rank = LabBlueprintEngine.authorityRank(bot.tier)
                val orbitRadius = when (rank) {
                    3 -> 10f
                    2 -> 18f
                    else -> 28f
                }
                val speed = when (rank) {
                    3 -> 0.55f
                    2 -> 1.0f
                    else -> 1.6f
                }
                val ang = phase * speed + idx * 1.45f
                val bx = station.xFrac * wPx + cos(ang) * orbitRadius - sizePx / 2f
                val by = station.yFrac * hPx - 8f + sin(ang * 1.15f) * (orbitRadius * 0.65f) - sizePx / 2f
                val isWorn = activeOverlayBlobCustom && activeOverlayBlobSeed == bot.blobVariantSeed
                val isSelected = selectedBot?.id == bot.id
                val variant = remember(bot.blobVariantSeed) { BlobDesignCatalog.resolveVariant(bot.blobVariantSeed) }

                Column(
                    modifier = Modifier
                        .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                        .clickable {
                            selectedBot = bot
                            onWearBlob(bot)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(sizeDp)
                            .clip(CircleShape)
                            .border(
                                width = when {
                                    isWorn -> 2.dp
                                    isSelected -> 1.6.dp
                                    rank == 3 -> 1.2.dp
                                    else -> 0.dp
                                },
                                color = when {
                                    isWorn -> Color(0xFF10E59D)
                                    isSelected -> blueprint.theme.accentPrimary
                                    rank == 3 -> blueprint.theme.accentPrimary.copy(alpha = 0.65f)
                                    else -> Color.Transparent
                                },
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        ModelBlobAvatar(
                            variant = variant,
                            modifier = Modifier.size(sizeDp - 2.dp),
                            showEyes = true,
                        )
                    }
                    Text(
                        text = bot.name.substringBefore(' ').take(10),
                        fontSize = if (rank == 3) 9.sp else 8.sp,
                        fontWeight = if (rank == 3) FontWeight.Bold else FontWeight.Medium,
                        color = if (isWorn) Color(0xFF10E59D) else Color(0xFFE2E8F0),
                        maxLines = 1,
                    )
                }
            }
        }

        // Authority Legend + Selected Bot Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                AuthorityDot("Main", 11.dp, blueprint.theme.accentPrimary)
                AuthorityDot("Sub", 8.dp, blueprint.theme.accentSecondary)
                AuthorityDot("Nano", 5.dp, Color(0xFF10E59D))
            }
            val tip = selectedBot?.let {
                val tierLabel = when (it.tier) { 0 -> "MAIN"; 1 -> "SUB"; else -> "NANO" }
                "${it.name} • $tierLabel (Worn over apps)"
            } ?: "Tap any blob to wear over apps"
            Text(
                text = tip,
                style = MaterialTheme.typography.labelSmall,
                color = if (selectedBot != null) Color(0xFF10E59D) else Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AuthorityDot(label: String, size: Dp, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(size).clip(CircleShape).background(color))
        Text(label, fontSize = 10.sp, color = Color(0xFF94A3B8))
    }
}

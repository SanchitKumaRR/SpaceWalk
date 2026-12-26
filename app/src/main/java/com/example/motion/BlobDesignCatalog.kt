package com.example.motion

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 8 distinct geometric blob silhouettes so every model & project bot has its own unique look.
 */
enum class BlobShapeStyle(val id: String, val label: String) {
    AURORA_ORB("aurora_orb", "Orb"),
    HEX_PRISM("hex_prism", "Hex Prism"),
    DIAMOND_CORE("diamond_core", "Diamond"),
    STAR_NOVA("star_nova", "Star Nova"),
    WAVE_CAPSULE("wave_capsule", "Wave"),
    SHIELD_BADGE("shield_badge", "Shield"),
    SQUIRCLE_POD("squircle_pod", "Squircle"),
    PULSE_RING("pulse_ring", "Orbital"),
    ;

    companion object {
        fun fromId(id: String): BlobShapeStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AURORA_ORB
    }
}

/** 12 surface finishes / textures rendered procedurally on top of the blob body. */
enum class BlobSurfaceFinish(val id: String, val label: String) {
    GLOSS("gloss", "Gloss"),
    HOLOGRAPHIC("holo", "Holo"),
    WIREFRAME("wire", "Wire"),
    SCANLINE("scan", "Scanline"),
    STARFIELD("stars", "Starfield"),
    PRISM_FACET("facet", "Facet"),
    NEON_RING("ring", "Neon Ring"),
    PLASMA_SWIRL("swirl", "Swirl"),
    GRID_CORE("grid", "Grid"),
    FROSTED("frost", "Frosted"),
    DUOTONE_SPLIT("duotone", "Duotone"),
    LIQUID_METAL("metal", "Metal"),
}

/** 8 halo / orbital effects wrapping the blob silhouette. */
enum class BlobHaloEffect(val id: String, val label: String) {
    NONE("none", "Clean"),
    SINGLE_ORBIT("single_orbit", "Orbit"),
    DUAL_RING("dual_ring", "Dual Ring"),
    SPARK_DOTS("spark_dots", "Sparks"),
    CORONA_RAYS("corona", "Corona"),
    PULSE_WAVE("pulse_wave", "Pulse"),
    COMET_TAIL("comet", "Comet"),
    CONSTELLATION("constellation", "Nodes"),
}

/** 8 sleek glowing pill-eye accent colors (always keeping Omni's clean minimal eyes). */
enum class BlobEyeAccent(val id: String, val label: String, val argb: Long) {
    ICE_WHITE("ice", "Ice", 0xFFF2FAFF),
    CYAN("cyan", "Cyan", 0xFFA5F3FC),
    GOLD("gold", "Gold", 0xFFFDE68A),
    MINT("mint", "Mint", 0xFFA7F3D0),
    ROSE("rose", "Rose", 0xFFFECDD3),
    VIOLET("violet", "Violet", 0xFFDDD6FE),
    AMBER("amber", "Amber", 0xFFFCD34D),
    ELECTRIC_BLUE("blue", "Electric", 0xFFBFDBFE),
}

data class BlobColorTheme(
    val index: Int,
    val name: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val glowArgb: Long,
) {
    val primary: Color get() = Color(primaryArgb)
    val secondary: Color get() = Color(secondaryArgb)
    val glow: Color get() = Color(glowArgb)
}

/** Complete resolved procedural blob design from a single compact seed (125M+ combinations). */
data class BlobVariant(
    val seed: Long,
    val shape: BlobShapeStyle,
    val color: BlobColorTheme,
    val finish: BlobSurfaceFinish,
    val halo: BlobHaloEffect,
    val eyeAccent: BlobEyeAccent,
    val morphSlot: Int, // 0..39 subtle harmonic lobe/tilt variation
) {
    val displayCode: String
        get() = "#${((seed % 99_999_999L) + 99_999_999L) % 99_999_999L}"
}

/**
 * Procedural Blob Design Catalog:
 * - **512 distinct color themes** (12 signature presets + **500 additional golden-angle colors**)
 * - **8 shapes × 512 colors × 12 finishes × 8 halos × 8 eye accents × 40 micro-morphs**
 *   = **125,829,120+ unique procedural Blob variants** (zero extra memory / APK bytes!).
 */
object BlobDesignCatalog {

    const val SIGNATURE_COUNT = 12
    const val EXTRA_COLOR_COUNT = 500
    const val TOTAL_COLOR_COUNT = SIGNATURE_COUNT + EXTRA_COLOR_COUNT // 512 colors
    const val MORPH_SLOTS = 40

    /** Exact mathematical variant space (> 10,000,000+ requested by user). */
    val TOTAL_VARIANT_COUNT: Long =
        BlobShapeStyle.entries.size.toLong() *
            TOTAL_COLOR_COUNT.toLong() *
            BlobSurfaceFinish.entries.size.toLong() *
            BlobHaloEffect.entries.size.toLong() *
            BlobEyeAccent.entries.size.toLong() *
            MORPH_SLOTS.toLong() // 125,829,120

    private val hueFamilyNames = listOf(
        "Crimson", "Scarlet", "Ember", "Amber", "Solar", "Gold",
        "Chartreuse", "Lime", "Emerald", "Jade", "Mint", "Teal",
        "Cyan", "Lagoon", "Azure", "Cobalt", "Indigo", "Iris",
        "Violet", "Amethyst", "Orchid", "Magenta", "Rose", "Coral",
    )

    private val tierPrefixes = listOf(
        "Aurora", "Nebula", "Prism", "Lumen", "Nova", "Pulse",
        "Velvet", "Frost", "Opal", "Quantum", "Flux", "Echo",
        "Cyber", "Mirage", "Zenith", "Orbit", "Drift", "Halo",
        "Vivid", "Radiant", "Spark", "Glow",
    )

    private val signatureThemes = listOf(
        BlobColorTheme(0, "Aurora Cyan", 0xFF00D4FF, 0xFF0284C7, 0xFF67E8F9),
        BlobColorTheme(1, "Nebula Violet", 0xFF8B5CF6, 0xFF5B21B6, 0xFFC4B5FD),
        BlobColorTheme(2, "Emerald Matrix", 0xFF10B981, 0xFF047857, 0xFF6EE7B7),
        BlobColorTheme(3, "Solar Amber", 0xFFF59E0B, 0xFFB45309, 0xFFFCD34D),
        BlobColorTheme(4, "Crimson Pulse", 0xFFF43F5E, 0xFFBE123C, 0xFFFDA4AF),
        BlobColorTheme(5, "Electric Indigo", 0xFF6366F1, 0xFF3730A3, 0xFFA5B4FC),
        BlobColorTheme(6, "Sakura Orchid", 0xFFEC4899, 0xFF9D174D, 0xFFF9A8D4),
        BlobColorTheme(7, "Glacier Mint", 0xFF14B8A6, 0xFF0F766E, 0xFF5EEAD4),
        BlobColorTheme(8, "Supernova Coral", 0xFFFB7185, 0xFFE11D48, 0xFFFECDD3),
        BlobColorTheme(9, "Cobalt Sky", 0xFF38BDF8, 0xFF1D4ED8, 0xFFBAE6FD),
        BlobColorTheme(10, "Ion Lime", 0xFF84CC16, 0xFF4D7C0F, 0xFFD9F99D),
        BlobColorTheme(11, "Deep Plasma", 0xFFA855F7, 0xFF6B21A8, 0xFFE9D5FF),
    )

    val allThemes: List<BlobColorTheme> by lazy {
        val list = ArrayList<BlobColorTheme>(TOTAL_COLOR_COUNT)
        list.addAll(signatureThemes)
        for (i in 0 until EXTRA_COLOR_COUNT) {
            val idx = SIGNATURE_COUNT + i
            val hue1 = ((i * 137.507764f) + 19f) % 360f
            val hueShift = 28f + ((i % 5) * 14f)
            val hue2 = (hue1 + hueShift) % 360f
            val satBand = when (i % 4) {
                0 -> 0.88f
                1 -> 0.72f
                2 -> 0.96f
                else -> 0.64f
            }
            val valBand = when ((i / 4) % 3) {
                0 -> 0.96f
                1 -> 0.84f
                else -> 0.74f
            }
            val p = hsvToArgb(hue1, satBand, valBand)
            val s = hsvToArgb(hue2, (satBand + 0.08f).coerceAtMost(1f), (valBand * 0.66f).coerceIn(0.32f, 0.9f))
            val g = hsvToArgb(hue1, (satBand * 0.55f).coerceIn(0.25f, 0.75f), (valBand + 0.14f).coerceAtMost(1f))

            val family = hueFamilyNames[((hue1 / 360f) * hueFamilyNames.size).toInt().coerceIn(0, hueFamilyNames.lastIndex)]
            val prefix = tierPrefixes[(i / 3) % tierPrefixes.size]
            list.add(
                BlobColorTheme(
                    index = idx,
                    name = "$prefix $family #${i + 1}",
                    primaryArgb = p,
                    secondaryArgb = s,
                    glowArgb = g,
                ),
            )
        }
        list
    }

    fun getTheme(index: Int): BlobColorTheme {
        val wrapped = ((index % TOTAL_COLOR_COUNT) + TOTAL_COLOR_COUNT) % TOTAL_COLOR_COUNT
        return allThemes[wrapped]
    }

    fun searchThemes(query: String, limit: Int = 60): List<BlobColorTheme> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allThemes.take(limit)
        return allThemes.filter {
            it.name.lowercase().contains(q) || it.index.toString() == q
        }.take(limit)
    }

    /** Packs explicit parts into a deterministic reversible seed inside `[0, TOTAL_VARIANT_COUNT)`. */
    fun encodeSeed(
        shape: BlobShapeStyle,
        colorIndex: Int,
        finish: BlobSurfaceFinish = BlobSurfaceFinish.GLOSS,
        halo: BlobHaloEffect = BlobHaloEffect.NONE,
        eyeAccent: BlobEyeAccent = BlobEyeAccent.ICE_WHITE,
        morphSlot: Int = 0,
    ): Long {
        val c = ((colorIndex % TOTAL_COLOR_COUNT) + TOTAL_COLOR_COUNT) % TOTAL_COLOR_COUNT
        val m = ((morphSlot % MORPH_SLOTS) + MORPH_SLOTS) % MORPH_SLOTS
        var v = shape.ordinal.toLong()
        v = v * TOTAL_COLOR_COUNT + c
        v = v * BlobSurfaceFinish.entries.size + finish.ordinal
        v = v * BlobHaloEffect.entries.size + halo.ordinal
        v = v * BlobEyeAccent.entries.size + eyeAccent.ordinal
        v = v * MORPH_SLOTS + m
        return v
    }

    /** Deterministically decodes ANY Long seed into a rich [BlobVariant]. */
    fun resolveVariant(seed: Long): BlobVariant {
        var rem = ((seed % TOTAL_VARIANT_COUNT) + TOTAL_VARIANT_COUNT) % TOTAL_VARIANT_COUNT
        val morph = (rem % MORPH_SLOTS).toInt()
        rem /= MORPH_SLOTS
        val eye = BlobEyeAccent.entries[(rem % BlobEyeAccent.entries.size).toInt()]
        rem /= BlobEyeAccent.entries.size
        val halo = BlobHaloEffect.entries[(rem % BlobHaloEffect.entries.size).toInt()]
        rem /= BlobHaloEffect.entries.size
        val finish = BlobSurfaceFinish.entries[(rem % BlobSurfaceFinish.entries.size).toInt()]
        rem /= BlobSurfaceFinish.entries.size
        val color = getTheme((rem % TOTAL_COLOR_COUNT).toInt())
        rem /= TOTAL_COLOR_COUNT
        val shape = BlobShapeStyle.entries[(rem % BlobShapeStyle.entries.size).toInt()]
        return BlobVariant(seed = seed, shape = shape, color = color, finish = finish, halo = halo, eyeAccent = eye, morphSlot = morph)
    }

    /** Deterministic distinctive design for any model/bot role + name. */
    fun defaultDesignForRole(role: String, name: String = ""): Pair<BlobShapeStyle, Int> {
        val key = "$role $name".lowercase()
        return when {
            key.contains("dev") || key.contains("coder") || key.contains("eng") ->
                BlobShapeStyle.HEX_PRISM to 0
            key.contains("review") || key.contains("verif") || key.contains("audit") ->
                BlobShapeStyle.DIAMOND_CORE to 2
            key.contains("graphic") || key.contains("art") || key.contains("ui") || (key.contains("design") && !key.contains("music")) ->
                BlobShapeStyle.STAR_NOVA to 6
            key.contains("music") || key.contains("audio") || key.contains("sound") || key.contains("sfx") ->
                BlobShapeStyle.WAVE_CAPSULE to 1
            key.contains("qa") || key.contains("test") || key.contains("sec") ->
                BlobShapeStyle.SHIELD_BADGE to 3
            key.contains("grok") ->
                BlobShapeStyle.DIAMOND_CORE to 4
            key.contains("skydive") || key.contains("vision") ->
                BlobShapeStyle.PULSE_RING to 9
            key.contains("plan") || key.contains("primary") || key.contains("omni") ->
                BlobShapeStyle.SQUIRCLE_POD to 0
            else -> {
                val hash = abs((role + name).hashCode())
                val shape = BlobShapeStyle.entries[hash % BlobShapeStyle.entries.size]
                val colorIdx = SIGNATURE_COUNT + (hash % EXTRA_COLOR_COUNT)
                shape to colorIdx
            }
        }
    }

    fun defaultVariantForRole(role: String, name: String = ""): BlobVariant {
        val (shape, colorIdx) = defaultDesignForRole(role, name)
        val h = abs("$role:$name:aurora_v21".hashCode())
        val finish = BlobSurfaceFinish.entries[h % BlobSurfaceFinish.entries.size]
        val halo = BlobHaloEffect.entries[(h / 7) % BlobHaloEffect.entries.size]
        val eye = BlobEyeAccent.entries[(h / 13) % BlobEyeAccent.entries.size]
        val morph = (h / 17) % MORPH_SLOTS
        return resolveVariant(encodeSeed(shape, colorIdx, finish, halo, eye, morph))
    }

    fun randomVariant(salt: Long = System.nanoTime()): BlobVariant {
        val mixed = abs(salt * 6364136223846793005L + 1442695040888963407L)
        return resolveVariant(mixed % TOTAL_VARIANT_COUNT)
    }

    /** Pure JVM HSV->ARGB conversion. */
    fun hsvToArgb(hDeg: Float, s: Float, v: Float): Long {
        val h = ((hDeg % 360f) + 360f) % 360f
        val c = v * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    fun buildPolygonPoints(shape: BlobShapeStyle, cx: Float, cy: Float, r: Float): List<Pair<Float, Float>> =
        when (shape) {
            BlobShapeStyle.HEX_PRISM -> List(6) { i ->
                val a = Math.toRadians((i * 60 - 30).toDouble())
                (cx + cos(a).toFloat() * r) to (cy + sin(a).toFloat() * r)
            }
            BlobShapeStyle.DIAMOND_CORE -> listOf(
                cx to (cy - r * 1.05f),
                (cx + r * 0.92f) to cy,
                cx to (cy + r * 1.05f),
                (cx - r * 0.92f) to cy,
            )
            BlobShapeStyle.STAR_NOVA -> List(16) { i ->
                val rad = if (i % 2 == 0) r * 1.02f else r * 0.72f
                val a = Math.toRadians((i * 22.5 - 90.0))
                (cx + cos(a).toFloat() * rad) to (cy + sin(a).toFloat() * rad)
            }
            BlobShapeStyle.SHIELD_BADGE -> listOf(
                cx to (cy - r * 0.96f),
                (cx + r * 0.86f) to (cy - r * 0.56f),
                (cx + r * 0.76f) to (cy + r * 0.34f),
                cx to (cy + r * 1.02f),
                (cx - r * 0.76f) to (cy + r * 0.34f),
                (cx - r * 0.86f) to (cy - r * 0.56f),
            )
            else -> emptyList()
        }
}

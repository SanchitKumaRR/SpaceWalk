package com.example.toolkits

import org.json.JSONObject

/**
 * Core execution backend categories routed by ToolkitExecutors.
 */
enum class ExecutorKind {
    DRAW_VECTOR,
    CANVA_GESTURE,
    YOUTUBE_MEDIA,
    AUDIO_CONTROL,
    MULTI_TOUCH,
    MATH_CALC,
    UNIT_CONVERT,
    CLOCK_CALENDAR,
    MAPS_TRAVEL,
    TEXT_DEV,
    COMMS_INTENT,
    WEB_RESEARCH,
    VISION_PIXEL,
    SYSTEM_SETTINGS,
    PRODUCTIVITY,
    AUTOMATION_CORE,
    GAMING_CONTROL,
    PRO_STUDIO,
}

enum class ToolkitFamily(
    val id: String,
    val displayName: String,
    val defaultExecutor: ExecutorKind,
) {
    DRAWING_PAINT("drawing", "Drawing, Paint & Vector Art", ExecutorKind.DRAW_VECTOR),
    CANVA_DESIGN("design", "Canva, Figma & Graphic Design", ExecutorKind.CANVA_GESTURE),
    YOUTUBE_VIDEO("video", "YouTube, Streaming & Video", ExecutorKind.YOUTUBE_MEDIA),
    MUSIC_AUDIO("audio", "Music, Podcasts & Audio", ExecutorKind.AUDIO_CONTROL),
    MULTI_TOUCH("gestures", "Multi-Touch & Precision Control", ExecutorKind.MULTI_TOUCH),
    MATH_FINANCE("math", "Math, Science & Finance", ExecutorKind.MATH_CALC),
    UNIT_CONVERTERS("units", "Unit & Data Converters", ExecutorKind.UNIT_CONVERT),
    CLOCK_CALENDAR("clock", "Clock, Timers & Calendar", ExecutorKind.CLOCK_CALENDAR),
    MAPS_TRAVEL("maps", "Maps, Travel & Navigation", ExecutorKind.MAPS_TRAVEL),
    TEXT_CODE("text", "Text, Writing & Code", ExecutorKind.TEXT_DEV),
    COMMS_EMAIL("comms", "Messaging, Email & Calls", ExecutorKind.COMMS_INTENT),
    BROWSER_RESEARCH("research", "Browser, Search & Research", ExecutorKind.WEB_RESEARCH),
    PHOTOS_VISION("vision", "Photos, Camera & Pixel Vision", ExecutorKind.VISION_PIXEL),
    SYSTEM_SETTINGS("system", "System Settings & Hardware", ExecutorKind.SYSTEM_SETTINGS),
    SOCIAL_STUDY("productivity", "Social, Shopping & Study", ExecutorKind.PRODUCTIVITY),
    AUTOMATION_CORE("automation", "Custom Automation & Omni Core", ExecutorKind.AUTOMATION_CORE),
    GAMING_CONTROL("gaming", "Gaming, Reflex & Dual-Stick", ExecutorKind.GAMING_CONTROL),
    PRO_UTILITIES("pro", "Smart Home, Safety, DevOps & Pro", ExecutorKind.PRO_STUDIO),
}

/**
 * Compact blueprint defining one named toolkit.
 * Each toolkit expands lazily into exactly [ToolkitRegistry.TOOLS_PER_TOOLKIT] (500)
 * executable, alias-indexed tool variants with zero heap bloat!
 */
data class ToolkitDef(
    val id: String,
    val name: String,
    val family: ToolkitFamily,
    val description: String,
    val aliases: List<String>,
    val actions: List<String>,
    val paramHint: String,
    val executor: ExecutorKind = family.defaultExecutor,
    val targetPackage: String? = null,
)

data class ToolVariant(
    val id: String,
    val toolkitId: String,
    val toolkitName: String,
    val familyId: String,
    val indexInToolkit: Int,
    val name: String,
    val description: String,
    val aliases: List<String>,
    val actionKey: String,
    val presetTag: String,
    val paramSchema: String,
    val executor: ExecutorKind,
    val defaultParams: Map<String, String>,
) {
    fun toJsonSummary(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("toolkit", toolkitName)
        .put("family", familyId)
        .put("action", actionKey)
        .put("preset", presetTag)
        .put("aliases", aliases.take(4).joinToString(", "))
        .put("schema", paramSchema)
        .put("description", description)
}

data class ToolSearchHit(
    val variant: ToolVariant,
    val score: Int,
)

data class ToolkitSummary(
    val id: String,
    val name: String,
    val familyId: String,
    val familyName: String,
    val description: String,
    val toolCount: Int,
    val aliases: List<String>,
)

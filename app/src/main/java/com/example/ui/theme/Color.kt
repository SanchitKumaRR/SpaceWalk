package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================
// SpaceWalk Iridescent Obsidian Orb Design Tokens
// Sampled from the user-provided glossy cyan-violet orb logo:
//   Corner void #06070B | Deep #090C15 | Cobalt #335DAB
//   Cyan glow #45D0F5   | Ice #9FE7F7  | Orchid violet #9B7CE8
// ============================================================
val SkyBackdrop = Color(0xFF090C15)
val SkyBackdropDeep = Color(0xFF06070B)
val SkyBackdropTop = Color(0xFF141830)
val SkySurfaceTop = Color(0xFF171C2E)
val SkySurfaceBottom = Color(0xFF0D101C)
val SkySurfaceSolid = Color(0xFF111523)
val SkyWell = Color(0xFF070910)
val SkyFill = Color(0xFF1D243A)
val SkyFillHover = Color(0xFF283250)
val SkyRim = Color(0x33A2E9FF)
val SkyRimSubtle = Color(0x1CFFFFFF)
val SkyPrimary = Color(0xFFF6F9FF)
val SkyOnLight = Color(0xFF070910)
val SkyAccent = Color(0xFF3D75E0)
val SkyBlue = Color(0xFF45D0F5)
val SkyViolet = Color(0xFF9B7CE8)
val SkyIndigo = Color(0xFF4943A0)
val SkyIce = Color(0xFF9FE7F7)
val SkyOk = Color(0xFF2BD576)
val SkyWarn = Color(0xFFF5A623)
val SkyStop = Color(0xFFFF5C72)

// Text hierarchy (>= 4.5:1 contrast on obsidian surfaces)
val SkyText = Color(0xFFF5F8FF)
val SkyText2 = Color(0xFFB5C3DE)
val SkyText3 = Color(0xFF8392B3)

// ============================================================
// Legacy token aliases (remapped to Iridescent Obsidian Orb)
// ============================================================
val ObsidianVoid = SkyBackdropDeep
val ObsidianTopIndigo = SkyBackdropTop
val ObsidianBg = SkyBackdrop
val ObsidianSurface = SkySurfaceSolid
val ObsidianSurfaceElevated = SkySurfaceTop
val ObsidianSurfaceHigh = SkyFill
val ObsidianBottomEmerald = SkySurfaceBottom

val GlassDarkFill = Color(0xE60B0E18)
val GlassMidFill = Color(0xCC111523)
val GlassSoftFill = Color(0xBA171C2E)
val GlassInnerHighlight = Color(0x18A2E9FF)
val GlassRimSpecular = SkyRim
val GlassRimSubtle = SkyRimSubtle

val AuroraCyan = SkyBlue
val AuroraOrbBlue = SkyAccent
val AuroraCyanDeep = Color(0xFF2084B8)
val AuroraViolet = SkyViolet
val AuroraVioletDeep = SkyIndigo
val AuroraPeach = Color(0xFFFFCFA8)
val AuroraEmerald = SkyOk
val AuroraEmeraldDeep = Color(0xFF1E9B56)
val AuroraRose = Color(0xFFD96BD8)
val AuroraRoseGold = Color(0xFFFFC2AE)
val AuroraAmber = SkyWarn
val AuroraSolar = Color(0xFFFF9248)
val AuroraIndigo = SkyIndigo
val AuroraIce = SkyIce
val AuroraError = SkyStop

val TextPrimary = SkyText
val TextSecondary = SkyText2
val TextMuted = SkyText3
val TextOnAurora = SkyOnLight

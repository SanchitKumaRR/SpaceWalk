package com.example

import com.example.agent.AuroraIntelligence
import com.example.audio.MicOwnershipMutex
import com.example.audio.MultilingualVoiceRouter
import com.example.audio.VadState
import com.example.audio.VadStateMachine
import com.example.data.EncryptedSettingsStore
import com.example.overlay.DynamicIslandLogic
import com.example.overlay.PointerChoreography
import com.example.toolkits.ToolkitCoreLogic
import com.example.toolkits.ToolkitRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Pure JVM unit tests for Aurora — SpaceWalk v2.0.0 core engines.
 */
class AuroraV2UnitTest {

    // --- 282 Toolkits × 500 Variants = 141,000+ Tools ---

    @Test
    fun toolkitRegistry_contains282ToolkitsAnd141000Variants() {
        assertEquals(282, ToolkitRegistry.totalToolkitCount)
        assertEquals(500, ToolkitRegistry.TOOLS_PER_TOOLKIT)
        assertEquals(141_000, ToolkitRegistry.totalVariantCount)
        assertEquals(18, ToolkitRegistry.familiesSummary().size)
    }

    @Test
    fun toolkitRegistry_fastAliasAndFuzzySearchWorks() {
        val gaming = ToolkitRegistry.searchTools("dual stick aim fps", limit = 6)
        assertTrue("Expected gaming dual-stick search hit", gaming.isNotEmpty())

        val paint = ToolkitRegistry.searchTools("draw star paint", limit = 6)
        assertTrue("Expected paint star search hit", paint.isNotEmpty())

        val yt = ToolkitRegistry.searchTools("youtube video", limit = 6)
        assertTrue("Expected YouTube search hit", yt.isNotEmpty())

        val devops = ToolkitRegistry.searchTools("jwt cron devops", limit = 6)
        assertTrue("Expected DevOps search hit", devops.isNotEmpty())

        val unit = ToolkitRegistry.searchTools("unit convert km miles", limit = 6)
        assertTrue("Expected unit converter hit", unit.isNotEmpty())

        val firstId = gaming.first().variant.id
        val resolved = ToolkitRegistry.resolveVariant(firstId)
        assertNotNull(resolved)
        assertEquals(firstId, resolved!!.id)
    }

    // --- Pure JVM ToolkitCoreLogic ---

    @Test
    fun toolkitCoreLogic_mathUnitGeometryAndDualStickWork() {
        assertEquals(14.0, ToolkitCoreLogic.evalMath("2 + 3 * 4"), 0.001)
        assertEquals(20.0, ToolkitCoreLogic.evalMath("(2 + 3) * 4"), 0.001)
        assertEquals(8.0, ToolkitCoreLogic.evalMath("2^3"), 0.001)

        val emi = ToolkitCoreLogic.calcEmi(100_000.0, 12.0, 12)
        assertTrue(emi in 8800.0..8950.0)

        assertEquals(1000.0, ToolkitCoreLogic.convertUnit(1.0, "km", "m")!!, 0.01)
        assertEquals(212.0, ToolkitCoreLogic.convertUnit(100.0, "c", "f")!!, 0.01)
        assertEquals(100.0, ToolkitCoreLogic.convertUnit(212.0, "f", "c")!!, 0.01)
        assertEquals(1.0, ToolkitCoreLogic.convertUnit(1000.0, "g", "kg")!!, 0.001)

        assertEquals("hello_world_test", ToolkitCoreLogic.transformText("to_snake", "HelloWorld Test"))
        assertEquals("hello-world-test", ToolkitCoreLogic.transformText("to_kebab", "HelloWorld Test"))
        assertEquals("helloWorldTest", ToolkitCoreLogic.transformText("to_camel", "hello world test"))
        assertTrue(ToolkitCoreLogic.explainCron("0 9 * * 1-5").contains("hour=9"))
        assertTrue(ToolkitCoreLogic.explainHttpStatus(429).contains("Rate limited"))
        assertTrue(ToolkitCoreLogic.analyzeNumbers("10, 20, 30").contains("avg=20.000"))

        assertEquals(5.0, ToolkitCoreLogic.distance3D(0.0, 0.0, 0.0, 3.0, 4.0, 0.0), 0.001)

        val starPts = ToolkitCoreLogic.buildShapePoints("star", 500f, 900f, 200f)
        assertTrue(starPts.size >= 10)

        val (leftStick, rightStick) = ToolkitCoreLogic.buildDualStickStrokes(1080, 2400, 0f, 90f)
        assertEquals(2, leftStick.size)
        assertEquals(2, rightStick.size)
        assertTrue(leftStick[1].first > leftStick[0].first)
        assertTrue(rightStick[1].second > rightStick[0].second)
    }

    // --- VAD Audio Engine + WAV Encoder + Mic Mutex ---

    @Test
    fun vadStateMachine_calibratesDetectsSpeechAndExportsValidWav() {
        val vad = VadStateMachine(
            sampleRateHz = 16_000,
            preRollFrames = 8,
            calibrationFrames = 4,
            minSpeechFrames = 3,
            endSilenceFrames = 4,
        )
        vad.reset()
        val silence = ShortArray(320) { 20 }
        val tone = ShortArray(320) { i -> (sin(2.0 * PI * 440.0 * i / 16_000.0) * 14_000).toInt().toShort() }

        repeat(4) { vad.processFrame(silence) }
        assertEquals(VadState.WAITING_FOR_SPEECH, vad.state)

        repeat(15) { vad.processFrame(tone) }
        assertEquals(VadState.SPEAKING, vad.state)

        repeat(6) { vad.processFrame(silence) }
        assertEquals(VadState.FINALIZED, vad.state)
        assertTrue(vad.hasSpeechCaptured())

        val wav = vad.exportWavBytes()
        assertTrue(wav.size > 44)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
    }

    @Test
    fun micOwnershipMutex_enforcesSingleOwnerAndVoicePreemption() {
        MicOwnershipMutex.release(MicOwnershipMutex.Owner.VOICE_CAPTURE)
        MicOwnershipMutex.release(MicOwnershipMutex.Owner.WAKE_WORD)

        assertTrue(MicOwnershipMutex.acquire(MicOwnershipMutex.Owner.WAKE_WORD))
        // Voice capture preempts wake word
        assertTrue(MicOwnershipMutex.acquire(MicOwnershipMutex.Owner.VOICE_CAPTURE))
        // Wake word cannot steal from active voice capture
        assertFalse(MicOwnershipMutex.acquire(MicOwnershipMutex.Owner.WAKE_WORD))

        MicOwnershipMutex.release(MicOwnershipMutex.Owner.VOICE_CAPTURE)
        assertTrue(MicOwnershipMutex.acquire(MicOwnershipMutex.Owner.WAKE_WORD))
        MicOwnershipMutex.release(MicOwnershipMutex.Owner.WAKE_WORD)
    }

    // --- Multilingual Voice Router ---

    @Test
    fun multilingualVoiceRouter_supports18LanguagesAndHinglish() {
        assertEquals(18, MultilingualVoiceRouter.PROFILES.size)
        assertEquals("hi", MultilingualVoiceRouter.detectLanguage("नमस्ते दुनिया"))
        assertEquals("ja", MultilingualVoiceRouter.detectLanguage("こんにちは世界"))
        assertEquals("ko", MultilingualVoiceRouter.detectLanguage("안녕하세요"))
        assertEquals("ar", MultilingualVoiceRouter.detectLanguage("مرحبا بالعالم"))
        assertEquals("es", MultilingualVoiceRouter.detectLanguage("Hola, gracias por tu ayuda"))
        assertEquals("fr", MultilingualVoiceRouter.detectLanguage("Bonjour merci comment allez vous"))
        assertEquals("hi", MultilingualVoiceRouter.detectLanguage("bhai kya haal hai mera app kholo"))
        assertEquals("en", MultilingualVoiceRouter.detectLanguage("Open YouTube and play lo-fi beats"))
    }

    // --- Dynamic Island Logic (30s idle + notch capture) ---

    @Test
    fun dynamicIslandLogic_idle30sAndNotchCaptureAndUndock() {
        assertEquals(30, DynamicIslandLogic.DEFAULT_IDLE_SECONDS)

        assertFalse(
            DynamicIslandLogic.shouldAutoMorphForIdle(
                enabled = true,
                isRunningTask = false,
                isVoiceActive = false,
                isDragging = false,
                alreadyInIsland = false,
                lastInteractionMs = 1_000L,
                nowMs = 30_000L,
                idleThresholdSeconds = 30,
            ),
        )
        assertTrue(
            DynamicIslandLogic.shouldAutoMorphForIdle(
                enabled = true,
                isRunningTask = false,
                isVoiceActive = false,
                isDragging = false,
                alreadyInIsland = false,
                lastInteractionMs = 1_000L,
                nowMs = 31_000L,
                idleThresholdSeconds = 30,
            ),
        )
        assertFalse(
            DynamicIslandLogic.shouldAutoMorphForIdle(
                enabled = true,
                isRunningTask = true,
                isVoiceActive = false,
                isDragging = false,
                alreadyInIsland = false,
                lastInteractionMs = 1_000L,
                nowMs = 60_000L,
                idleThresholdSeconds = 30,
            ),
        )

        val anchor = DynamicIslandLogic.resolveAnchor(
            screenWidthPx = 1080f,
            cutoutLeft = null,
            cutoutTop = null,
            cutoutRight = null,
            cutoutBottom = null,
            density = 3f,
        )
        assertEquals(540f, anchor.centerX, 0.1f)
        assertTrue(DynamicIslandLogic.isNearNotchCaptureZone(530f, 60f, 1080f, anchor))
        assertFalse(DynamicIslandLogic.isNearNotchCaptureZone(530f, 800f, 1080f, anchor))
        assertTrue(DynamicIslandLogic.shouldUndockOnPull(60f))
        assertFalse(DynamicIslandLogic.shouldUndockOnPull(24f))
    }

    // --- Alive Pointer Choreography ---

    @Test
    fun pointerChoreography_neverIdleAndCurvesArcProperly() {
        val d1 = PointerChoreography.idleDriftOffset(0.2f)
        val d2 = PointerChoreography.idleDriftOffset(1.4f)
        assertNotEquals(d1, d2)

        for (i in 0..20) {
            val s = PointerChoreography.breathingScale(i * 0.25f)
            assertTrue("Scale $s out of range", s in 0.95f..1.05f)
        }

        val start = PointerChoreography.bezierArcPoint(0f, 0f, 400f, 0f, 0f)
        val mid = PointerChoreography.bezierArcPoint(0f, 0f, 400f, 0f, 0.5f)
        val end = PointerChoreography.bezierArcPoint(0f, 0f, 400f, 0f, 1f)
        assertEquals(0f, start.first, 0.01f)
        assertEquals(400f, end.first, 0.01f)
        assertTrue("Expected Bézier midpoint to curve off straight line", abs(mid.second) > 10f)

        val tiltRight = PointerChoreography.bankingTiltDeg(30f, 0f)
        val tiltLeft = PointerChoreography.bankingTiltDeg(-30f, 0f)
        assertTrue(tiltRight > 0f)
        assertTrue(tiltLeft < 0f)

        val (sqX, sqY) = PointerChoreography.tapSquash(0.2f)
        assertTrue(sqX > 1f && sqY < 1f)

        val o1 = PointerChoreography.pixelWatchOrbit(100f, 100f, 0f)
        val o2 = PointerChoreography.pixelWatchOrbit(100f, 100f, 1f)
        assertNotEquals(o1, o2)
    }

    // --- AuroraIntelligence ---

    @Test
    fun auroraIntelligence_citationsExportsAndDiffWork() {
        val md = "See https://developer.android.com/compose and https://arxiv.org/abs/2501.00001 for details."
        val cites = AuroraIntelligence.extractCitations(md)
        assertEquals(2, cites.size)
        assertEquals("Official", cites[0].tier)
        assertEquals("Academic", cites[1].tier)

        val exportedMd = AuroraIntelligence.exportReportMarkdown("Test <Report>", md, cites)
        assertTrue(exportedMd.contains("## Sources"))
        assertTrue(exportedMd.contains("v2.0.0"))

        val exportedHtml = AuroraIntelligence.exportReportHtml("Test <Report>", md, cites)
        assertTrue(exportedHtml.contains("&lt;Report&gt;"))
        assertTrue(exportedHtml.contains("<h1>"))

        assertEquals(0f, AuroraIntelligence.computeTextDiffPercent("hello world", "hello world"), 0.01f)
        assertTrue(AuroraIntelligence.computeTextDiffPercent("hello world", "hello galaxy") > 30f)

        val now = 1_700_000_000_000L
        assertTrue(AuroraIntelligence.nextBriefingMillis(8, 30, "Daily", now) > now)
        assertEquals("0.5.3", EncryptedSettingsStore.APP_VERSION_NAME)
    }
}

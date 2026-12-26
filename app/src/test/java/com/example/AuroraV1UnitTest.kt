package com.example

import com.example.agent.AgentEventBus
import com.example.agent.AntiLoopGuard
import com.example.agent.ColorScanner
import com.example.audio.NeuralVoiceClient
import com.example.audio.WakePhraseMatcher
import com.example.data.EncryptedSettingsStore
import com.example.data.WakeSensitivity
import com.example.overlay.DockEdge
import com.example.overlay.EdgeDockLogic
import com.example.service.ElementCandidate
import com.example.service.ElementPrecision
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pure JVM unit tests for Aurora - SpaceWalk v1.0.0 core algorithms.
 */
class AuroraV1UnitTest {

    @Before
    fun resetBus() {
        AgentEventBus.drainFollowUps()
        AgentEventBus.setPaused(false)
        AgentEventBus.isRunning.value = false
        AgentEventBus.hidePointer()
    }

    // --- ColorScanner ---

    @Test
    fun colorScanner_classifiesBasicFamiliesCorrectly() {
        assertEquals("blue", ColorScanner.classifyRgb(20, 80, 235))
        assertEquals("red", ColorScanner.classifyRgb(230, 30, 35))
        assertEquals("green", ColorScanner.classifyRgb(30, 195, 75))
        assertEquals("cyan", ColorScanner.classifyRgb(20, 215, 225))
        assertEquals("purple", ColorScanner.classifyRgb(145, 50, 225))
        assertEquals("yellow", ColorScanner.classifyRgb(245, 225, 40))
        assertEquals("white", ColorScanner.classifyRgb(250, 250, 250))
        assertEquals("black", ColorScanner.classifyRgb(15, 15, 18))
        assertEquals("gray", ColorScanner.classifyRgb(128, 128, 132))
    }

    @Test
    fun colorScanner_normalizesColorAliases() {
        assertEquals("blue", ColorScanner.normalizeTargetColor("Navy blue"))
        assertEquals("cyan", ColorScanner.normalizeTargetColor("aqua"))
        assertEquals("green", ColorScanner.normalizeTargetColor("emerald"))
        assertEquals("purple", ColorScanner.normalizeTargetColor("violet"))
        assertEquals("yellow", ColorScanner.normalizeTargetColor("gold"))
        assertEquals("pink", ColorScanner.normalizeTargetColor("coral"))
        assertEquals("gray", ColorScanner.normalizeTargetColor("silver"))
    }

    @Test
    fun colorScanner_parsesNamedRegions() {
        val top = ColorScanner.parseRegion("top", 1000, 2000)
        assertEquals(0, top.top)
        assertTrue(top.bottom in 800..900)

        val bottom = ColorScanner.parseRegion("bottom", 1000, 2000)
        assertTrue(bottom.top in 1100..1200)
        assertEquals(2000, bottom.bottom)

        val topRight = ColorScanner.parseRegion("top_right", 1000, 2000)
        assertEquals(500, topRight.left)
        assertEquals(0, topRight.top)
        assertEquals(1000, topRight.right)
        assertEquals(1000, topRight.bottom)
    }

    @Test
    fun colorScanner_findsBlueButtonsAndIgnoresWhiteBackground() {
        val w = 360
        val h = 640
        val white = 0xFFFFFFFF.toInt()
        val blue = 0xFF1E5EFF.toInt()
        val pixels = IntArray(w * h) { white }

        // Draw a blue button near the bottom
        for (y in 480 until 540) {
            for (x in 110 until 250) {
                pixels[y * w + x] = blue
            }
        }
        // Draw a smaller blue badge near the top-right
        for (y in 60 until 100) {
            for (x in 270 until 320) {
                pixels[y * w + x] = blue
            }
        }

        val allMatches = ColorScanner.scanPixelsForColor(pixels, w, h, "blue", region = "all")
        assertEquals(2, allMatches.size)
        assertEquals("@c1", allMatches[0].id)
        assertEquals("@c2", allMatches[1].id)
        assertTrue(allMatches[0].centerY in 50..110)
        assertTrue(allMatches[1].centerX in 120..240)
        assertTrue(allMatches[1].centerY in 470..550)

        val bottomOnly = ColorScanner.scanPixelsForColor(pixels, w, h, "blue", region = "bottom")
        assertEquals(1, bottomOnly.size)
        assertEquals("@c1", bottomOnly[0].id)
        assertTrue(bottomOnly[0].centerY in 470..550)
    }

    @Test
    fun colorScanner_ignoresGiantFullScreenBackgroundWash() {
        val w = 180
        val h = 320
        val blue = 0xFF1E5EFF.toInt()
        val pixels = IntArray(w * h) { blue }
        val matches = ColorScanner.scanPixelsForColor(pixels, w, h, "blue")
        assertTrue("Expected full-screen background wash to be ignored", matches.isEmpty())
    }

    // --- WakePhraseMatcher ---

    @Test
    fun wakePhraseMatcher_detectsStandaloneAndOneBreathCommands() {
        val standalone = WakePhraseMatcher.match("Omni", WakeSensitivity.BALANCED)
        assertNotNull(standalone)
        assertTrue(standalone!!.matched)
        assertNull(standalone.trailingCommand)

        val oneBreath = WakePhraseMatcher.match("Hey Omni, open Gemini and say hello", WakeSensitivity.BALANCED)
        assertNotNull(oneBreath)
        assertEquals("open Gemini and say hello", oneBreath!!.trailingCommand)

        val phonetic = WakePhraseMatcher.match("ok omny scroll down", WakeSensitivity.LOW)
        assertNotNull(phonetic)
        assertEquals("scroll down", phonetic!!.trailingCommand)
    }

    @Test
    fun wakePhraseMatcher_respectsSensitivityLevels() {
        assertNull(WakePhraseMatcher.match("homie open music", WakeSensitivity.LOW))
        assertNull(WakePhraseMatcher.match("homie open music", WakeSensitivity.BALANCED))
        val highHit = WakePhraseMatcher.match("homie open music", WakeSensitivity.HIGH)
        assertNotNull(highHit)
        assertEquals("open music", highHit!!.trailingCommand)

        assertNull(WakePhraseMatcher.match("the weather is sunny", WakeSensitivity.HIGH))
    }

    // --- NeuralVoiceClient ---

    @Test
    fun neuralVoiceClient_formatsRatePitchAndEscapesSsml() {
        assertEquals("+0%", NeuralVoiceClient.formatRatePercent(1.0f))
        assertEquals("+20%", NeuralVoiceClient.formatRatePercent(1.2f))
        assertEquals("-15%", NeuralVoiceClient.formatRatePercent(0.85f))

        assertEquals("+0Hz", NeuralVoiceClient.formatPitchHz(1.0f))
        assertEquals("+12Hz", NeuralVoiceClient.formatPitchHz(1.2f))
        assertEquals("-12Hz", NeuralVoiceClient.formatPitchHz(0.8f))

        val ssml = NeuralVoiceClient.buildSsml(
            text = "A & B <test> \"hi\" 'ok'",
            voiceId = "en-US-AvaNeural",
            rate = 1.1f,
            pitch = 0.95f,
        )
        assertTrue(ssml.contains("xml:lang='en-US'"))
        assertTrue(ssml.contains("name='en-US-AvaNeural'"))
        assertTrue(ssml.contains("rate='+10%'"))
        assertTrue(ssml.contains("pitch='-3Hz'"))
        assertTrue(ssml.contains("A &amp; B &lt;test&gt; &quot;hi&quot; &apos;ok&apos;"))
    }

    // --- AntiLoopGuard ---

    @Test
    fun antiLoopGuard_warnsAfterRepeatedIdenticalActionsAndResets() {
        val guard = AntiLoopGuard(maxRepeats = 2)
        assertNull(guard.recordAndCheck("scroll", """{"direction":"DOWN"}""", 101))
        assertNull(guard.recordAndCheck("scroll", """{"direction":"DOWN"}""", 101))
        val warning = guard.recordAndCheck("scroll", """{"direction":"DOWN"}""", 101)
        assertNotNull(warning)
        assertTrue(warning!!.contains("LOOP WARNING"))

        // Different output resets repetition pressure
        assertNull(guard.recordAndCheck("tap_element", """{"query":"@e4"}""", 202))
        guard.reset()
        assertNull(guard.recordAndCheck("scroll", """{"direction":"DOWN"}""", 101))
    }

    // --- AgentEventBus ---

    @Test
    fun agentEventBus_followUpQueueIsFifoAndRemovable() {
        AgentEventBus.enqueueFollowUp("  also check dark mode  ")
        AgentEventBus.enqueueFollowUp("   ")
        AgentEventBus.enqueueFollowUp("then press send")
        AgentEventBus.enqueueFollowUp("summarize reply")
        assertEquals(3, AgentEventBus.queuedFollowUps.value.size)

        AgentEventBus.removeQueuedFollowUp(1)
        assertEquals(listOf("also check dark mode", "summarize reply"), AgentEventBus.queuedFollowUps.value)

        val drained = AgentEventBus.drainFollowUps()
        assertEquals(listOf("also check dark mode", "summarize reply"), drained)
        assertTrue(AgentEventBus.queuedFollowUps.value.isEmpty())
    }

    @Test
    fun agentEventBus_pointerAndPauseStateWork() = runTest {
        AgentEventBus.movePointer(100f, 200f, "Tapping Send", click = true)
        val p1 = AgentEventBus.pointerState.value
        assertTrue(p1.visible)
        assertEquals(100f, p1.x, 0.01f)
        assertEquals(200f, p1.y, 0.01f)

        AgentEventBus.movePointer(300f, 450f, "Moving", click = false)
        val p2 = AgentEventBus.pointerState.value
        assertEquals(100f, p2.prevX, 0.01f)
        assertEquals(200f, p2.prevY, 0.01f)
        assertEquals(300f, p2.x, 0.01f)
        assertEquals(450f, p2.y, 0.01f)

        AgentEventBus.emitScrollWave(0f, 1f, "Scrolling Down")
        assertTrue(AgentEventBus.pointerState.value.scrollWaveId > 0L)

        AgentEventBus.hidePointer()
        assertFalse(AgentEventBus.pointerState.value.visible)

        AgentEventBus.setPaused(true)
        assertTrue(AgentEventBus.isPaused.value)
        AgentEventBus.togglePause()
        assertFalse(AgentEventBus.isPaused.value)
    }

    // --- Settings URL normalization ---

    @Test
    fun settingsStore_versionAndUrlNormalization() {
        assertEquals("0.5.3", EncryptedSettingsStore.APP_VERSION_NAME)
        assertEquals(
            "https://openrouter.ai/api/v1",
            EncryptedSettingsStore.normalizeBaseUrl("openrouter.ai/api/v1/chat/completions/"),
        )
        assertEquals(
            "https://integrate.api.nvidia.com/v1/chat/completions",
            EncryptedSettingsStore.buildChatCompletionsEndpoint("https://integrate.api.nvidia.com/v1/v1"),
        )
    }

    // --- ElementPrecision ---

    @Test
    fun elementPrecision_prefersExactClickableLeafOverGiantParentContainer() {
        val giantContainer = ElementCandidate(
            text = "Send message",
            contentDescription = "",
            viewIdLeaf = "container",
            hint = "",
            clickable = false,
            editable = false,
            left = 0,
            top = 100,
            right = 1080,
            bottom = 1400,
        )
        val partialText = ElementCandidate(
            text = "Send feedback later",
            contentDescription = "",
            viewIdLeaf = "feedback_row",
            hint = "",
            clickable = true,
            editable = false,
            left = 40,
            top = 500,
            right = 500,
            bottom = 580,
        )
        val exactSendBtn = ElementCandidate(
            text = "",
            contentDescription = "Send",
            viewIdLeaf = "send_button",
            hint = "",
            clickable = true,
            editable = false,
            left = 910,
            top = 1980,
            right = 1030,
            bottom = 2100,
        )
        val bestIdx = ElementPrecision.pickBestIndex(
            "Send",
            listOf(giantContainer, partialText, exactSendBtn),
        )
        assertEquals(2, bestIdx)
    }

    @Test
    fun elementPrecision_clampsOffEdgeAndRejectsInvisibleBounds() {
        val nearEdge = ElementPrecision.clampSafeCenter(-20, 100, 12, 200, 1080, 2400, edgeMarginPx = 6)
        assertNotNull(nearEdge)
        assertEquals(6f, nearEdge!!.x, 0.01f)
        assertEquals(150f, nearEdge.y, 0.01f)

        val offScreen = ElementPrecision.clampSafeCenter(1200, 100, 1400, 200, 1080, 2400)
        assertNull(offScreen)
    }

    // --- EdgeDockLogic ---

    @Test
    fun edgeDockLogic_docksIntoLeftAndRightEdgesAndUndocksOnInwardSwipe() {
        assertEquals(
            DockEdge.LEFT,
            EdgeDockLogic.resolveDockOnRelease(currentX = -10, screenW = 1080, orbSizePx = 192, dockThresholdPx = 54, lastDragDx = -10f),
        )
        assertEquals(
            DockEdge.RIGHT,
            EdgeDockLogic.resolveDockOnRelease(currentX = 875, screenW = 1080, orbSizePx = 192, dockThresholdPx = 54, lastDragDx = 8f),
        )
        assertEquals(
            DockEdge.NONE,
            EdgeDockLogic.resolveDockOnRelease(currentX = 420, screenW = 1080, orbSizePx = 192, dockThresholdPx = 54, lastDragDx = 2f),
        )

        assertTrue(EdgeDockLogic.shouldUndockOnDrag(DockEdge.LEFT, cumulativeDx = 95f, undockThresholdPx = 80f))
        assertFalse(EdgeDockLogic.shouldUndockOnDrag(DockEdge.LEFT, cumulativeDx = -95f, undockThresholdPx = 80f))
        assertTrue(EdgeDockLogic.shouldUndockOnDrag(DockEdge.RIGHT, cumulativeDx = -95f, undockThresholdPx = 80f))
        assertFalse(EdgeDockLogic.shouldUndockOnDrag(DockEdge.RIGHT, cumulativeDx = 40f, undockThresholdPx = 80f))

        assertEquals(0, EdgeDockLogic.snapTargetX(10, 1080, 192, 30, DockEdge.LEFT, 108))
        assertEquals(972, EdgeDockLogic.snapTargetX(900, 1080, 192, 30, DockEdge.RIGHT, 108))
    }

    // --- Takeover focus isolation ---

    @Test
    fun agentEventBus_releaseOverlayFocusClearsDrawerAndInputFocus() {
        AgentEventBus.takeoverDrawerExpanded.value = true
        AgentEventBus.takeoverInputFocused.value = true

        AgentEventBus.releaseOverlayFocus()

        assertFalse(AgentEventBus.takeoverDrawerExpanded.value)
        assertFalse(AgentEventBus.takeoverInputFocused.value)
    }
}

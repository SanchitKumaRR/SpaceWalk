package com.example

import com.example.agent.AgentTools
import com.example.audio.MessageSoundPreset
import com.example.chess.ChessBoardRect
import com.example.chess.ChessEngine
import com.example.chess.ChessPosition
import com.example.context.RollingContextLedger
import com.example.motion.BlobDesignCatalog
import com.example.motion.BlobEyeAccent
import com.example.motion.BlobHaloEffect
import com.example.motion.BlobShapeStyle
import com.example.motion.BlobSurfaceFinish
import com.example.network.OpenAiStreamingClient
import com.example.projects.ProjectCoordinator
import com.example.workspace.WorkspaceSandbox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AuroraV21UnitTest {

    @Test
    fun rollingContextLedger_appendsAndResetsOnNewDayAnd5000Chars() {
        val day1Ms = 1_766_400_000_000L
        val day2Ms = day1Ms + 2 * 86_400_000L

        val s1 = RollingContextLedger.append(emptyList(), "", "user", "Open YouTube", nowMs = day1Ms)
        assertNull(s1.wasResetReason)
        assertEquals(1, s1.entries.size)

        val s2 = RollingContextLedger.append(s1.entries, s1.dayKey, "tool", "Opened com.google.android.youtube", nowMs = day1Ms + 1000L)
        assertNull(s2.wasResetReason)
        assertEquals(2, s2.entries.size)

        val prompt = RollingContextLedger.buildPromptSection(s2.dayKey, s2.entries)
        assertTrue(prompt.contains("Open YouTube"))
        assertTrue(prompt.contains("DAILY CONTEXT LEDGER"))

        // Reset on new calendar day
        val nextDay = RollingContextLedger.append(s2.entries, s2.dayKey, "user", "Good morning", nowMs = day2Ms)
        assertEquals("new_day", nextDay.wasResetReason)
        assertEquals(1, nextDay.entries.size)

        // Reset when exceeding 5,000 characters
        var cur = s1
        var sawLimitReset = false
        for (i in 1..40) {
            cur = RollingContextLedger.append(cur.entries, cur.dayKey, "tool", "step $i " + "x".repeat(380), nowMs = day1Ms + i * 100L)
            if (cur.wasResetReason == "char_limit") {
                sawLimitReset = true
                assertEquals(1, cur.entries.size)
                break
            }
        }
        assertTrue("Expected automatic reset after 5,000 chars", sawLimitReset)
    }

    @Test
    fun chessEngine_startMovesCaptureFreeQueenAndBoardRectRoundTrip() {
        val start = ChessPosition.fromFen(ChessPosition.START_FEN)!!
        assertEquals(20, start.generateLegalMoves().size)
        val bestStart = ChessEngine.findBestMove(start, depth = 2)
        assertNotNull(bestStart.bestMove)

        // Mate-in-1 (white queen captures f7 or back-rank)
        val freeQueenFen = "4k3/8/8/3q4/4P3/8/8/4K3 w - - 0 1"
        val posQ = ChessPosition.fromFen(freeQueenFen)!!
        val bestQ = ChessEngine.findBestMove(posQ, depth = 2)
        assertEquals("e4d5", bestQ.bestMove?.toUci())

        // Board rect round-trip (white at bottom & flipped black at bottom)
        val rectW = ChessBoardRect(0f, 100f, 800f, 900f, whiteAtBottom = true)
        val e4 = rectW.squareCenter("e4")!!
        assertEquals("e4", rectW.pixelToSquare(e4.first, e4.second))

        val rectB = ChessBoardRect(0f, 100f, 800f, 900f, whiteAtBottom = false)
        val d7 = rectB.squareCenter("d7")!!
        assertEquals("d7", rectB.pixelToSquare(d7.first, d7.second))
    }

    @Test
    fun workspaceSandbox_blocksTraversalAndBuildsPlayableHtmlGames() {
        val tmpRoot = File(System.getProperty("java.io.tmpdir"), "aurora_ws_test").apply { mkdirs() }
        assertNull(WorkspaceSandbox.safeResolve(tmpRoot, "../secret.txt"))
        assertNotNull(WorkspaceSandbox.safeResolve(tmpRoot, "games/snake.html"))

        val snake = WorkspaceSandbox.buildStarterGameHtml("snake", "Test Snake")
        assertTrue(snake.contains("<canvas"))
        assertTrue(snake.contains("<script>"))
        val check = WorkspaceSandbox.executeSafeSnippet("html", snake)
        assertTrue(check.contains("canvas=true"))
        val mathCheck = WorkspaceSandbox.executeSafeSnippet("math", "(6 * 7) + 8")
        assertTrue(mathCheck.contains("50"))
    }

    @Test
    fun retryLogic_identifiesTransientCodesIncluding503() {
        assertTrue(OpenAiStreamingClient.isRetryableHttpCode(503))
        assertTrue(OpenAiStreamingClient.isRetryableHttpCode(429))
        assertTrue(OpenAiStreamingClient.isRetryableHttpCode(500))
        assertTrue(OpenAiStreamingClient.isRetryableHttpCode(502))
        assertTrue(OpenAiStreamingClient.isRetryableHttpCode(504))
        assertFalse(OpenAiStreamingClient.isRetryableHttpCode(400))
        assertFalse(OpenAiStreamingClient.isRetryableHttpCode(401))
        assertFalse(OpenAiStreamingClient.isRetryableHttpCode(404))
        assertTrue(OpenAiStreamingClient.retryDelayMs(1) < OpenAiStreamingClient.retryDelayMs(2))
    }

    @Test
    fun blobCatalog_has512ColorsAndOver10MillionUniqueVariants() {
        assertEquals(512, BlobDesignCatalog.TOTAL_COLOR_COUNT)
        assertEquals(512, BlobDesignCatalog.allThemes.size)
        assertTrue("Expected > 10,000,000 blob variants", BlobDesignCatalog.TOTAL_VARIANT_COUNT > 10_000_000L)

        val seed = BlobDesignCatalog.encodeSeed(
            shape = BlobShapeStyle.STAR_NOVA,
            colorIndex = 247,
            finish = BlobSurfaceFinish.HOLOGRAPHIC,
            halo = BlobHaloEffect.DUAL_RING,
            eyeAccent = BlobEyeAccent.CYAN,
            morphSlot = 19,
        )
        val decoded = BlobDesignCatalog.resolveVariant(seed)
        assertEquals(BlobShapeStyle.STAR_NOVA, decoded.shape)
        assertEquals(247, decoded.color.index)
        assertEquals(BlobSurfaceFinish.HOLOGRAPHIC, decoded.finish)
        assertEquals(BlobHaloEffect.DUAL_RING, decoded.halo)
        assertEquals(BlobEyeAccent.CYAN, decoded.eyeAccent)
        assertEquals(19, decoded.morphSlot)
    }

    @Test
    fun projectCoordinator_enforcesMain5Sub1NanoHierarchy() {
        val squad = ProjectCoordinator.defaultProjectGameBots()
        assertEquals(4, squad.size)
        assertTrue(ProjectCoordinator.canSummonChild(parentTier = 0, existingChildrenCount = 0))
        assertTrue(ProjectCoordinator.canSummonChild(parentTier = 0, existingChildrenCount = 4))
        assertFalse(ProjectCoordinator.canSummonChild(parentTier = 0, existingChildrenCount = 5))

        assertTrue(ProjectCoordinator.canSummonChild(parentTier = 1, existingChildrenCount = 0))
        assertFalse(ProjectCoordinator.canSummonChild(parentTier = 1, existingChildrenCount = 1))

        assertFalse(ProjectCoordinator.canSummonChild(parentTier = 2, existingChildrenCount = 0))
    }

    @Test
    fun messageSoundPresetsAndTextBoxToolsRegistered() {
        assertEquals(7, MessageSoundPreset.entries.size)
        val prompt = AgentTools.buildSystemPrompt("com.example", null, true)
        assertTrue(prompt.contains("list_text_boxes"))
        assertTrue(prompt.contains("tap_text_box"))
        assertTrue(prompt.contains("chess_best_move"))
        assertTrue(prompt.contains("create_game"))
        assertTrue(prompt.contains("get_elements_by_kind"))
        assertTrue(prompt.contains("click_by_uid"))
    }

    @Test
    fun navigationToolCatalog_hasOver1000ToolsAndStableUids() {
        assertTrue(
            "Expected 1,000+ navigation & click tools",
            com.example.navigation.NavigationToolCatalog.totalToolCount >= 1000,
        )
        val hits = com.example.navigation.NavigationToolCatalog.search("images top get")
        assertTrue(hits.isNotEmpty())
        val uid1 = com.example.navigation.ElementUidGenerator.computeUid("com.app", "EditText", "search_bar", "Search", 10, 20, 400, 100)
        val uid2 = com.example.navigation.ElementUidGenerator.computeUid("com.app", "EditText", "search_bar", "Search", 10, 20, 400, 100)
        val uid3 = com.example.navigation.ElementUidGenerator.computeUid("com.app", "ImageView", "avatar", "Profile", 10, 20, 100, 100)
        assertTrue(uid1.startsWith("#u"))
        assertEquals(uid1, uid2)
        assertTrue(uid1 != uid3)
    }
}


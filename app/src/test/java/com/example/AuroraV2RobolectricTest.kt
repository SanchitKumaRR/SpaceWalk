package com.example

import android.content.Context
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ad.AdStudioExporter
import com.example.agent.AgentTools
import com.example.audio.SpeechJsonFirewall
import com.example.automation.CustomToolDslEngine
import com.example.automation.ScriptHost
import com.example.data.ActionReplayFrameEntity
import com.example.data.AuroraDatabase
import com.example.data.CustomToolEntity
import com.example.data.CustomToolkitEntity
import com.example.data.EncryptedSettingsStore
import com.example.data.PocketItemEntity
import com.example.data.ReportCitationEntity
import com.example.data.ScheduledBriefingEntity
import com.example.data.TaskGraphNodeEntity
import com.example.toolkits.ToolkitExecutors
import com.example.toolkits.ToolkitRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric local JVM tests for Aurora — SpaceWalk v2.0.0 (pinned to SDK 36).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuroraV2RobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AuroraDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AuroraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun agentTools_parsesNestedArgumentsAndMultiCallArraysAndStripsThink() {
        val nested = """
            <think>Let me filter installed apps for calculator.</think>
            {
              "tool": "list_installed_apps",
              "arguments": {
                "filter": "calculator"
              }
            }
        """.trimIndent()
        val parsed = AgentTools.parseToolCall(nested)
        assertNotNull(parsed)
        assertEquals(AgentTools.TOOL_LIST_APPS, parsed!!.tool)
        assertEquals("calculator", parsed.args.optString("filter"))

        // OpenAI stringified function.arguments wrapper + trailing comma
        val openAi = """{"name":"search_tools","arguments":"{\"query\":\"paint star\",}"}"""
        val pOpenAi = AgentTools.parseToolCall(openAi)
        assertNotNull(pOpenAi)
        assertEquals(AgentTools.TOOL_SEARCH_TOOLS, pOpenAi!!.tool)
        assertEquals("paint star", pOpenAi.args.optString("query"))

        // Multi-call JSON array
        val multi = """
            [
              {"tool":"press_enter"},
              {"tool":"tap_screen","arguments":{"x":120,"y":340,}}
            ]
        """.trimIndent()
        val calls = AgentTools.parseAllToolCalls(multi)
        assertEquals(2, calls.size)
        assertEquals(AgentTools.TOOL_PRESS_ENTER, calls[0].tool)
        assertEquals(120, calls[1].args.optInt("x"))
    }

    @Test
    fun speechJsonFirewall_blocksRawToolJsonAndPreservesNaturalSpeech() {
        val rawTool = """{"tool":"list_installed_apps","arguments":{"filter":"calculator"}}"""
        assertTrue(SpeechJsonFirewall.containsToolJson(rawTool))
        assertEquals("", SpeechJsonFirewall.sanitizeForSpeech(rawTool))

        val mixed = """
            <think>Internal note</think>
            Sure! Opening Calculator right now.
            ```json
            {"tool":"open_app","arguments":{"appName":"Calculator"}}
            ```
        """.trimIndent()
        val cleaned = SpeechJsonFirewall.sanitizeForSpeech(mixed)
        assertFalse(cleaned.contains("open_app"))
        assertFalse(cleaned.contains("Internal note"))
        assertTrue(cleaned.contains("Opening Calculator right now."))
    }

    @Test
    fun customToolDsl_executesPixel37x28GreenTriggerAndYouTubeAutoScroll() = runTest {
        val actions = mutableListOf<Pair<String, String>>()
        val fakeHost = object : ScriptHost {
            override suspend fun readPixelArgb(x: Int, y: Int): Int? =
                if (x == 37 && y == 28) Color.rgb(30, 220, 60) else Color.rgb(10, 10, 10)
            override fun getScreenText(): String = "YouTube Shorts"
            override fun getActiveAppPackage(): String = "com.google.android.youtube"
            override fun getBatteryPercent(): Int = 85
            override fun isCharging(): Boolean = false
            override fun isVideoEndedHint(): Boolean = true
            override suspend fun performAction(action: String, args: JSONObject): String {
                actions += action to args.toString()
                return "ok"
            }
        }

        val pixelScript = CustomToolDslEngine.buildPixelColorTriggerTemplate(37, 28, "green", 540, 1200)
        val r1 = CustomToolDslEngine.executeScript(pixelScript, fakeHost)
        assertTrue(r1.completed)
        assertTrue(r1.matchedCondition)
        assertEquals(2, r1.actionsRun)
        assertEquals("tap_screen", actions[0].first)
        assertEquals("notify", actions[1].first)

        actions.clear()
        val ytScript = CustomToolDslEngine.buildYouTubeAutoScrollTemplate()
        val r2 = CustomToolDslEngine.executeScript(ytScript, fakeHost)
        assertTrue(r2.completed)
        assertTrue(r2.matchedCondition)
        assertEquals("1", r2.variables["scrolled"])
        assertEquals("scroll", actions[0].first)
    }

    @Test
    fun settingsStore_persistsV2DefaultsAndUpdates() {
        val store = EncryptedSettingsStore(context)
        assertEquals("0.5.3", EncryptedSettingsStore.APP_VERSION_NAME)
        assertEquals(30, store.settings.value.dynamicIslandIdleSeconds)

        store.update {
            it.copy(
                personalityMode = "Witty",
                humorLevel = 82,
                preferredLanguageCode = "hi",
                dynamicIslandIdleSeconds = 45,
                gameHudMode = true,
            )
        }
        val reloaded = EncryptedSettingsStore(context).settings.value
        assertEquals("Witty", reloaded.personalityMode)
        assertEquals(82, reloaded.humorLevel)
        assertEquals("hi", reloaded.preferredLanguageCode)
        assertEquals(45, reloaded.dynamicIslandIdleSeconds)
        assertTrue(reloaded.gameHudMode)
    }

    @Test
    fun roomV3Dao_crudAcrossAllV2Entities() = runTest {
        val dao = db.auroraDao()

        val tkId = dao.insertCustomToolkit(CustomToolkitEntity(slug = "game_rx", name = "Game Reflex"))
        val toolId = dao.insertCustomTool(
            CustomToolEntity(
                toolkitId = tkId,
                name = "Green Pixel Tap",
                scriptJson = CustomToolDslEngine.buildPixelColorTriggerTemplate(),
            ),
        )
        dao.setCustomToolLoopEnabled(toolId, true)
        dao.recordCustomToolRun(toolId, "matched")
        val tools = dao.observeCustomTools().first()
        assertEquals(1, tools.size)
        assertTrue(tools[0].loopEnabled)
        assertEquals(1, tools[0].runCount)

        dao.insertPocketItem(PocketItemEntity(title = "Spec", content = "Aurora v2"))
        assertEquals(1, dao.observePocketItems().first().size)

        dao.insertTaskNode(TaskGraphNodeEntity(sessionId = 1L, nodeKey = "plan", roleType = "Planner", title = "Plan goal"))
        assertEquals(1, dao.observeTaskNodes(1L).first().size)

        dao.insertReplayFrame(ActionReplayFrameEntity(sessionId = 1L, stepIndex = 1, label = "Tap", diffPercent = 24.5f))
        assertEquals(1, dao.observeRecentReplayFrames().first().size)

        dao.insertCitation(ReportCitationEntity(sessionId = 1L, refIndex = 1, title = "Docs", url = "https://developer.android.com", domainTier = "Official"))
        assertEquals(1, dao.observeCitations(1L).first().size)

        dao.insertBriefing(ScheduledBriefingEntity(title = "Morning Brief", prompt = "Summarize updates"))
        assertEquals(1, dao.observeBriefings().first().size)
    }

    @Test
    fun toolkitExecutors_andAdStudioSpecsWork() {
        val mathHit = ToolkitRegistry.searchTools("calculator", limit = 3).first().variant
        val out = ToolkitExecutors.execute(context, mathHit, JSONObject().put("value", "20 + 22"))
        assertNotNull(out)
        assertTrue(out.isNotBlank())

        assertEquals(1080, AdStudioExporter.VERTICAL_PNG_SPEC.width)
        assertEquals(1920, AdStudioExporter.VERTICAL_PNG_SPEC.height)
        assertEquals(1920, AdStudioExporter.WIDE_PNG_SPEC.width)
        assertEquals(1080, AdStudioExporter.WIDE_PNG_SPEC.height)
        assertEquals("video/mp4", AdStudioExporter.VIDEO_MP4_SPEC.mimeType)
        assertEquals(4, AdStudioExporter.SCENES.size)
    }
}

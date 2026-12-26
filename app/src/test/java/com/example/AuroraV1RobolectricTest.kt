package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentTools
import com.example.agent.ToolDisplayMapper
import com.example.data.AgentMemoryEntity
import com.example.data.AgentStepEntity
import com.example.data.AuroraDatabase
import com.example.data.AuroraSettings
import com.example.data.ChatMessageEntity
import com.example.data.ChatSessionEntity
import com.example.data.NeuralVoicePreset
import com.example.data.SavedRoutineEntity
import com.example.data.VoiceEngineMode
import com.example.data.WakeSensitivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
 * Robolectric local JVM tests for Aurora - SpaceWalk v1.0.0 (pinned to SDK 36).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuroraV1RobolectricTest {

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
    fun appBranding_matchesSpaceWalk() {
        val appName = context.getString(R.string.app_name)
        assertEquals("SpaceWalk", appName)
    }

    @Test
    fun agentTools_parsesFencedAndInlineToolCalls() {
        val fenced = """
            Let me click the blue send button.
            ```tool
            {"tool":"find_by_color","color":"blue","region":"bottom"}
            ```
        """.trimIndent()
        val parsedFenced = AgentTools.parseToolCall(fenced)
        assertNotNull(parsedFenced)
        assertEquals(AgentTools.TOOL_FIND_BY_COLOR, parsedFenced!!.tool)
        assertEquals("blue", parsedFenced.args.optString("color"))
        assertEquals("bottom", parsedFenced.args.optString("region"))

        val inline = """Next I'll send: {"tool":"type_text","text":"Hi Gemini","targetQuery":"@e8","submit":true}"""
        val parsedInline = AgentTools.parseToolCall(inline)
        assertNotNull(parsedInline)
        assertEquals(AgentTools.TOOL_TYPE, parsedInline!!.tool)
        assertTrue(parsedInline.args.optBoolean("submit"))

        val pressEnter = AgentTools.parseToolCall("""{"tool":"press_enter"}""")
        assertNotNull(pressEnter)
        assertEquals(AgentTools.TOOL_PRESS_ENTER, pressEnter!!.tool)
    }

    @Test
    fun agentTools_systemPromptIncludesMemoriesAndQuizMode() {
        val prompt = AgentTools.buildSystemPrompt(
            activePackage = "com.google.android.apps.bard",
            activeUrl = "https://example.com",
            deviceControlAvailable = true,
            memories = listOf("User prefers concise answers"),
            quizMode = true,
        )
        assertTrue(prompt.contains("SpaceWalk v0.5.3"))
        assertTrue(prompt.contains("User prefers concise answers"))
        assertTrue(prompt.contains("QUIZ MODE:"))
        assertTrue(prompt.contains("find_by_color"))
        assertTrue(prompt.contains("press_enter"))
        assertTrue(prompt.contains("@eN"))
        assertTrue(prompt.contains("@cN"))
    }

    @Test
    fun toolDisplayMapper_neverLeaksRawSnakeCaseLabels() {
        val allTools = listOf(
            AgentTools.TOOL_GET_SCREEN to "{}",
            AgentTools.TOOL_INSPECT_PART to """{"region":"bottom"}""",
            AgentTools.TOOL_FIND_ELEMENT to """{"query":"Send"}""",
            AgentTools.TOOL_FIND_BY_COLOR to """{"color":"blue"}""",
            AgentTools.TOOL_WAIT_FOR_ELEMENT to """{"query":"Next"}""",
            AgentTools.TOOL_WAIT to """{"durationMs":1500}""",
            AgentTools.TOOL_CAPTURE_REGION to "{}",
            AgentTools.TOOL_TAP_ELEMENT to """{"query":"@e4"}""",
            AgentTools.TOOL_TAP to "{}",
            AgentTools.TOOL_DOUBLE_TAP to "{}",
            AgentTools.TOOL_LONG_PRESS to "{}",
            AgentTools.TOOL_SCROLL to """{"direction":"DOWN"}""",
            AgentTools.TOOL_SWIPE to "{}",
            AgentTools.TOOL_DRAG_AND_DROP to "{}",
            AgentTools.TOOL_TYPE to """{"text":"hello","submit":true}""",
            AgentTools.TOOL_CLEAR_TEXT to "{}",
            AgentTools.TOOL_PRESS_ENTER to "{}",
            AgentTools.TOOL_SET_CLIPBOARD to "{}",
            AgentTools.TOOL_GET_CLIPBOARD to "{}",
            AgentTools.TOOL_KEY to """{"key":"BACK"}""",
            AgentTools.TOOL_OPEN_APP to """{"appName":"Gemini"}""",
            AgentTools.TOOL_LIST_APPS to "{}",
            AgentTools.TOOL_OPEN_URL to "{}",
            AgentTools.TOOL_SET_VOLUME to """{"levelPercent":70}""",
            AgentTools.TOOL_SHELL to "{}",
            AgentTools.TOOL_FETCH_URL to "{}",
            AgentTools.TOOL_SCHEDULE to "{}",
            AgentTools.TOOL_SAVE_MEMORY to "{}",
        )
        for ((tool, args) in allTools) {
            val title = ToolDisplayMapper.friendlyTitle(tool, args)
            assertTrue("Blank title for $tool", title.isNotBlank())
            assertFalse("Raw tool name leaked in '$title' for $tool", title.contains('_'))
        }
        assertEquals("Typing & Sending", ToolDisplayMapper.friendlyTitle(AgentTools.TOOL_TYPE, """{"text":"hi","submit":true}"""))
        assertEquals("Scanning Blue Elements", ToolDisplayMapper.friendlyTitle(AgentTools.TOOL_FIND_BY_COLOR, """{"color":"blue"}"""))
        assertEquals("Pressing Enter", ToolDisplayMapper.friendlyTitle(AgentTools.TOOL_PRESS_ENTER))
        assertEquals("Active", ToolDisplayMapper.statusBadge("pending"))
        assertEquals("Done", ToolDisplayMapper.statusBadge("done"))
    }

    @Test
    fun settingsDefaults_matchV1NeuralAndTakeoverSpecs() {
        val defaults = AuroraSettings()
        assertEquals(VoiceEngineMode.NEURAL_STREAM, defaults.voiceMode)
        assertEquals(NeuralVoicePreset.AVA.voiceId, defaults.neuralVoiceId)
        assertEquals(WakeSensitivity.BALANCED, defaults.wakeSensitivity)
        assertTrue(defaults.takeoverLockEnabled)
        assertEquals(20, defaults.maxSteps)
    }

    @Test
    fun roomDao_memoryRoutineHistoryAndStepDisplayLabelCrud() = runTest {
        val dao = db.auroraDao()

        // Session, recent messages ordering & step displayLabel
        val sessionId = dao.insertSession(ChatSessionEntity(title = "Test Session"))
        dao.insertMessage(ChatMessageEntity(sessionId = sessionId, role = "user", content = "First", timestamp = 100L))
        dao.insertMessage(ChatMessageEntity(sessionId = sessionId, role = "assistant", content = "Second", timestamp = 200L))
        dao.insertMessage(ChatMessageEntity(sessionId = sessionId, role = "user", content = "Third", timestamp = 300L))

        val recentDesc = dao.getRecentMessagesDesc(sessionId, limit = 2)
        assertEquals(listOf("Third", "Second"), recentDesc.map { it.content })

        dao.insertStep(
            AgentStepEntity(
                sessionId = sessionId,
                stepIndex = 1,
                toolName = AgentTools.TOOL_TAP_ELEMENT,
                toolArgsJson = """{"query":"Send"}""",
                status = "done",
                displayLabel = ToolDisplayMapper.friendlyTitle(AgentTools.TOOL_TAP_ELEMENT, """{"query":"Send"}"""),
            ),
        )
        val steps = dao.observeSteps(sessionId).first()
        assertEquals(1, steps.size)
        assertEquals("Tapping \"Send\"", steps[0].displayLabel)

        // Memories CRUD
        val m1 = dao.insertMemory(AgentMemoryEntity(content = "Prefers dark mode", category = "Preference"))
        val m2 = dao.insertMemory(AgentMemoryEntity(content = "Calls assistant Omni", category = "Fact"))
        assertEquals(2, dao.getEnabledMemories().size)
        dao.setMemoryEnabled(m1, enabled = false)
        val enabled = dao.getEnabledMemories()
        assertEquals(1, enabled.size)
        assertEquals("Calls assistant Omni", enabled[0].content)
        dao.deleteMemory(m2)
        assertEquals(1, dao.observeMemories().first().size)

        // Saved Routines CRUD
        val rId = dao.insertRoutine(
            SavedRoutineEntity(
                title = "Open Gemini & greet",
                prompt = "Open Gemini and introduce yourself",
                quizMode = false,
            ),
        )
        dao.markRoutineRun(rId, lastRunAt = 5000L)
        val routines = dao.observeRoutines().first()
        assertEquals(1, routines.size)
        assertEquals(1, routines[0].runCount)
        assertEquals(5000L, routines[0].lastRunAt)
        dao.deleteRoutine(rId)
        assertTrue(dao.observeRoutines().first().isEmpty())
    }
}

package com.example

import com.example.agent.AdaptivePacingEngine
import com.example.agent.AgentTools
import com.example.agent.BlobMorphHelpers
import com.example.agent.TaskComplexity
import com.example.navigation.MegaNavToolRegistry
import com.example.navigation.NavigationToolkitsCatalog
import com.example.navigation.SmartNavOp
import com.example.navigation.SmartNavigator
import com.example.navigation.WhatsAppToolkit
import com.example.projects.OrchestratedIdentityCatalog
import com.example.projects.PersonaDramaCatalog
import com.example.projects.PersonalityTemperament
import com.example.ui.components.CityBuildingCatalog
import com.example.ui.components.LabBlueprintEngine
import com.example.ui.components.ProceduralCityCatalog
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuroraV22UnitTest {

    @Test
    fun megaNavRegistryHasOver10000ToolsAnd1000HardcodedPromptNames() {
        assertTrue("Expected >= 10000 total nav tools, got ${MegaNavToolRegistry.totalToolCount}", MegaNavToolRegistry.totalToolCount >= 10_000)
        assertEquals(1_000, MegaNavToolRegistry.HARDCODED_1000_NAV_TOOL_NAMES.size)
        assertEquals(1_000, MegaNavToolRegistry.HARDCODED_1000_NAV_TOOL_NAMES.toSet().size)
        val prompt = AgentTools.buildSystemPrompt("", null, true)
        assertTrue(prompt.contains("whatsapp_open"))
        assertTrue(prompt.contains("HARDCODED NAVIGATION TOOLS (1000"))
        assertNotNull(MegaNavToolRegistry.resolve("whatsapp_search"))
    }

    @Test
    fun navigationToolkitsAndWhatsAppToolkitCompilePlans() {
        assertTrue("Expected >= 100 nav toolkits", NavigationToolkitsCatalog.totalToolkitCount >= 100)
        assertEquals("15551234567", WhatsAppToolkit.sanitizePhoneDigits("+1 (555) 123-4567"))
        val url = WhatsAppToolkit.buildDirectChatUrl("+1 555 123 4567", "Hello World")
        assertTrue(url.startsWith("https://wa.me/15551234567?text=Hello%20World"))
        val plan = WhatsAppToolkit.buildPlan("send_message", contact = "Mom", message = "On my way!")
        assertTrue(plan.steps.isNotEmpty())
        assertEquals(SmartNavOp.OPEN_APP, plan.steps.first().op)
    }

    @Test
    fun smartNavigatorSupportsNaturalGoalsAnd8BFuzzyAliases() {
        val goalPlan = SmartNavigator.compilePlan(JSONObject().put("goal", "open YouTube, search aurora music, and press enter"))
        assertTrue(goalPlan.steps.any { it.op == SmartNavOp.OPEN_APP })
        assertTrue(goalPlan.steps.any { it.op == SmartNavOp.SMART_SEARCH })

        val fuzzyArgs = JSONObject("""{"steps":[{"cmd":"tap","btn":"Send"},{"step":"type","msg":"Hi!"}]}""")
        val fuzzyPlan = SmartNavigator.compilePlan(fuzzyArgs)
        assertEquals(2, fuzzyPlan.steps.size)
        assertEquals("Send", fuzzyPlan.steps[0].target)
        assertEquals("Hi!", fuzzyPlan.steps[1].text)
    }

    @Test
    fun adaptivePacingSpeedsUpSimpleTasksAndSlowsDownComplexTasks() {
        val fast = AdaptivePacingEngine.computeDecision("open chrome", AgentTools.TOOL_OPEN_APP, 1, 0, 1000L)
        assertEquals(TaskComplexity.FAST, fast.complexity)
        assertTrue(fast.effectiveDelayMs <= 150L)

        val slow = AdaptivePacingEngine.computeDecision("send message and checkout payment safely", AgentTools.TOOL_WHATSAPP_ACTION, 3, 2, 1000L)
        assertEquals(TaskComplexity.COMPLEX, slow.complexity)
        assertTrue(slow.effectiveDelayMs >= 980L)
    }

    @Test
    fun blobMorphMathAndDrawCommandsParseCleanly() {
        assertEquals(42.0, BlobMorphHelpers.evaluateSafeMath("(4 + 3) * 6") ?: 0.0, 0.001)
        val drawJson = JSONObject("""{"commands":[{"type":"circle","x":50,"y":50,"r":15,"color":"#2DD4FF"},{"type":"text","x":0.5,"y":0.8,"text":"Hi"}]}""")
        val cmds = BlobMorphHelpers.parseDrawCommands(drawJson)
        assertEquals(2, cmds.size)
        assertEquals(0.5f, cmds[0].x1, 0.01f)
    }

    @Test
    fun orchestratedIdentitiesPersonalitiesDramaAnd60MinuteJailWork() {
        val roster = OrchestratedIdentityCatalog.createDefaultRoster()
        assertTrue(roster.size >= 5)
        val shuffled = OrchestratedIdentityCatalog.randomizeIdentity(roster.first())
        val roundTrip = OrchestratedIdentityCatalog.fromJson(OrchestratedIdentityCatalog.toJson(listOf(shuffled)))
        assertEquals(1, roundTrip.size)
        assertEquals(shuffled.name, roundTrip.first().name)

        assertTrue("Expected >= 100 personalities", PersonaDramaCatalog.personalities.size >= 100)
        val angry = PersonaDramaCatalog.personalities.first { it.temperament == PersonalityTemperament.SUPER_ANGRY }
        assertEquals(0.80f, angry.temperament.disturbProbability, 0.001f)

        val now = 1_000_000L
        val (ev, jail) = PersonaDramaCatalog.simulateDramaEncounter(1L, "Rex", 77L, angry, "Aria", nowMs = now, roll = 0.50f)
        assertTrue(ev.disturbedWork)
        assertNotNull(jail)
        assertEquals(60L * 60L * 1000L, jail!!.releaseAtMs - jail.jailedAtMs)
        assertEquals("60:00", jail.remainingLabel(now))

        val (_, noJail) = PersonaDramaCatalog.simulateDramaEncounter(1L, "Rex", 77L, angry, "Aria", nowMs = now, roll = 0.95f)
        assertNull(noJail)
    }

    @Test
    fun megacityHas1MillionPlusSkylines120BuildingsAndAuthoritySizing() {
        assertTrue(ProceduralCityCatalog.totalCityVariants >= 1_000_000L)
        val c1 = ProceduralCityCatalog.resolve(12345L)
        val c2 = ProceduralCityCatalog.resolve(ProceduralCityCatalog.nextRandomSeed(12345L))
        assertTrue(c1.seed != c2.seed)
        assertTrue(CityBuildingCatalog.totalBuildingCount >= 100)
        assertTrue(LabBlueprintEngine.authoritySizeDp(0) > LabBlueprintEngine.authoritySizeDp(1))
        assertTrue(LabBlueprintEngine.authoritySizeDp(1) > LabBlueprintEngine.authoritySizeDp(2))
    }

    @Test
    fun agentToolsParses8BLineFallbackAndAliases() {
        val parsed = AgentTools.parseToolCall("""ACTION: open WhatsApp""")
        assertNotNull(parsed)
        assertEquals(AgentTools.TOOL_OPEN_APP, parsed!!.tool)
        assertEquals("WhatsApp", parsed.args.optString("appName"))

        val alias = AgentTools.parseToolCall("""```tool
{"tool":"draw","title":"Flow"}
```""")
        assertNotNull(alias)
        assertEquals(AgentTools.TOOL_DRAW_CANVAS, alias!!.tool)
    }

    @Test
    fun parsesMalformedToolDrawCanvasHouseAndPolygonWithNamedColors() {
        val raw = """```tooldraw_canvas {  title: "House",  commands: [    {"type": "rectangle", "x": 350, "y": 300, "x2": 450, "y2": 500, "color": "red"},    {"type": "polygon", "points": "350,200 450,200 400,100", "color": "brown"},    {"type": "rectangle", "x": 380, "y": 450, "x2": 420, "y2": 550, "color": "brown"},    {"type": "rectangle", "x": 360, "y": 350, "x2": 380, "y2": 380, "color": "blue"},    {"type": "rectangle", "x": 420, "y": 350, "x2": 440, "y2": 380, "color": "blue"}  ]}```"""
        val parsed = AgentTools.parseToolCall(raw)
        assertNotNull("Expected tooldraw_canvas to parse cleanly", parsed)
        assertEquals(AgentTools.TOOL_DRAW_CANVAS, parsed!!.tool)
        assertEquals("House", parsed.args.optString("title"))
        val cmds = BlobMorphHelpers.parseDrawCommands(parsed.args)
        assertEquals(5, cmds.size)
        assertEquals(com.example.agent.DrawCommandKind.POLYGON, cmds[1].kind)
        assertEquals(3, cmds[1].points.size)
        assertTrue(cmds[0].colorHex.startsWith("#"))
        assertTrue(cmds[1].colorHex.startsWith("#"))
    }

    @Test
    fun parsesInlineRunCodeAndComputesExactBigIntegerPythonPower() {
        val raw = """run_code {  language: "python",  code: "print(9272928**28)"}"""
        val parsed = AgentTools.parseToolCall(raw)
        assertNotNull("Expected inline run_code to parse cleanly", parsed)
        assertEquals(AgentTools.TOOL_RUN_CODE, parsed!!.tool)
        assertEquals("python", parsed.args.optString("language"))
        val output = BlobMorphHelpers.evaluateSafePythonOrMath("python", parsed.args.optString("code"))
        assertNotNull(output)
        val expected = java.math.BigInteger("9272928").pow(28).toString()
        assertEquals(expected, output)
    }

    @Test
    fun swipeAndEraseContextAliasesAndSmartNavGoalsWork() {
        assertEquals(AgentTools.TOOL_RESET_CONTEXT, AgentTools.resolveToolAlias("erase_context"))
        assertEquals(AgentTools.TOOL_SWIPE, AgentTools.resolveToolAlias("swipe_up"))
        val plan = SmartNavigator.compilePlan(JSONObject().put("goal", "swipe up"))
        assertEquals(1, plan.steps.size)
        assertEquals(SmartNavOp.SCROLL, plan.steps[0].op)
        assertEquals("DOWN", plan.steps[0].direction)

        val strPlan = SmartNavigator.compilePlan(JSONObject().put("steps", "open Settings, swipe up"))
        assertEquals(2, strPlan.steps.size)
        assertEquals(SmartNavOp.OPEN_APP, strPlan.steps[0].op)
        assertEquals(SmartNavOp.SCROLL, strPlan.steps[1].op)
    }
}

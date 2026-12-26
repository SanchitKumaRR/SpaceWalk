package com.example.automation

import android.content.Context
import android.os.BatteryManager
import com.example.agent.AgentEventBus
import com.example.data.AuroraRepository
import com.example.data.CustomToolEntity
import com.example.presence.AuroraPresenceMonitor
import com.example.service.AgentAccessibilityService
import com.example.toolkits.ToolkitExecutors
import com.example.toolkits.ToolkitRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class ActiveScriptStatus(
    val toolId: Long,
    val name: String,
    val ticks: Int,
    val maxTicks: Int,
    val lastStatus: String,
    val watchX: Int? = null,
    val watchY: Int? = null,
)

/**
 * Manages live bounded execution of custom declarative tools & background loop scripts
 * (pixel-color triggers, YouTube auto-scroll, gaming HP watchers).
 * Auto-pauses when screen turns off or when an app-scoped script's target app isn't open.
 */
object CustomScriptRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private val _activeScripts = MutableStateFlow<List<ActiveScriptStatus>>(emptyList())
    val activeScripts: StateFlow<List<ActiveScriptStatus>> = _activeScripts.asStateFlow()

    fun isRunning(toolId: Long): Boolean = activeJobs[toolId]?.isActive == true

    fun stopAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        _activeScripts.value = emptyList()
        AgentEventBus.secondaryTaskActive.value = false
        AgentEventBus.secondaryTaskLabel.value = ""
    }

    fun stop(toolId: Long) {
        activeJobs.remove(toolId)?.cancel()
        _activeScripts.update { list -> list.filterNot { it.toolId == toolId } }
        syncIslandIndicator()
    }

    private fun syncIslandIndicator() {
        val list = _activeScripts.value
        AgentEventBus.secondaryTaskActive.value = list.isNotEmpty()
        AgentEventBus.secondaryTaskLabel.value = list.firstOrNull()?.let { "${it.name} • #${it.ticks}" }.orEmpty()
    }

    private fun buildHost(context: Context): ScriptHost = object : ScriptHost {
        override suspend fun readPixelArgb(x: Int, y: Int): Int? =
            AgentAccessibilityService.instance?.readPixelColorArgb(x, y)

        override fun getScreenText(): String =
            AgentAccessibilityService.instance?.getScreenStateSummary(maxNodes = 40, region = "all").orEmpty()

        override fun getActiveAppPackage(): String = AgentEventBus.activePackage.value

        override fun getBatteryPercent(): Int {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        }

        override fun isCharging(): Boolean {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            return bm?.isCharging ?: false
        }

        override fun isVideoEndedHint(): Boolean {
            val text = getScreenText().lowercase()
            return text.contains("replay") || text.contains("up next") || text.contains("0:00 /") || text.contains("next video")
        }

        override suspend fun performAction(action: String, args: JSONObject): String {
            val acc = AgentAccessibilityService.instance
            return when (action) {
                "tap_screen" -> {
                    val x = args.optDouble("x", 540.0).toFloat()
                    val y = args.optDouble("y", 1100.0).toFloat()
                    val ok = acc?.tapScreen(x, y, args.optLong("holdMs", 60L)) ?: false
                    if (ok) "Tapped ($x,$y)" else "Tap skipped (accessibility off)"
                }
                "double_tap" -> {
                    val x = args.optDouble("x", 540.0).toFloat()
                    val y = args.optDouble("y", 1100.0).toFloat()
                    val ok = acc?.doubleTapScreen(x, y) ?: false
                    if (ok) "Double-tapped ($x,$y)" else "Double-tap failed"
                }
                "scroll" -> {
                    val dir = args.optString("direction", "DOWN")
                    val amt = args.optDouble("amount", 0.72).toFloat()
                    val ok = acc?.scrollDirection(dir, amt) ?: false
                    if (ok) "Scrolled $dir" else "Scroll failed"
                }
                "swipe" -> {
                    val ok = acc?.swipeScreen(
                        args.optDouble("x1", 540.0).toFloat(),
                        args.optDouble("y1", 1500.0).toFloat(),
                        args.optDouble("x2", 540.0).toFloat(),
                        args.optDouble("y2", 600.0).toFloat(),
                        args.optLong("durationMs", 300L),
                    ) ?: false
                    if (ok) "Swiped" else "Swipe failed"
                }
                "notify", "speak" -> {
                    val msg = args.optString("text", args.optString("message", "Custom tool triggered!"))
                    AgentEventBus.statusText.value = msg.take(48)
                    "Notified: $msg"
                }
                "execute_toolkit_tool" -> {
                    val id = args.optString("id", "")
                    val variant = ToolkitRegistry.resolveVariant(id) ?: return "Unknown toolkit tool: $id"
                    ToolkitExecutors.execute(context, variant, args)
                }
                else -> "Action '$action' logged."
            }
        }
    }

    suspend fun runOnce(
        context: Context,
        repository: AuroraRepository,
        tool: CustomToolEntity,
    ): ScriptExecutionReport {
        val report = CustomToolDslEngine.executeScript(tool.scriptJson, buildHost(context))
        val summary = if (report.matchedCondition) {
            "Matched (${report.actionsRun} action(s)): ${report.logs.lastOrNull().orEmpty()}"
        } else {
            report.logs.lastOrNull() ?: "Evaluated (condition false)"
        }
        repository.recordCustomToolRun(tool.id, summary)
        repository.addScriptLog(tool.id, tool.name, if (report.matchedCondition) "matched" else "ok", summary)
        return report
    }

    fun startLoop(
        context: Context,
        repository: AuroraRepository,
        tool: CustomToolEntity,
    ) {
        stop(tool.id)
        val appCtx = context.applicationContext
        val watchCoords = extractWatchCoords(tool.scriptJson)
        val job = scope.launch {
            var tick = 0
            val maxTicks = tool.maxTicks.coerceIn(1, 1000)
            val interval = tool.loopIntervalMs.coerceIn(350L, 60_000L)
            val vars = mutableMapOf<String, String>()
            while (tick < maxTicks) {
                tick++
                val screenOn = AuroraPresenceMonitor.isScreenOn.value
                val activePkg = AgentEventBus.activePackage.value
                val appOk = tool.appPackage.isBlank() || activePkg.contains(tool.appPackage, ignoreCase = true)

                if (!screenOn || !appOk) {
                    updateStatus(tool, tick, maxTicks, if (!screenOn) "Paused (screen off)" else "Waiting for ${tool.appPackage}", watchCoords)
                    delay(interval.coerceAtLeast(1000L))
                    continue
                }

                val report = CustomToolDslEngine.executeScript(
                    scriptJson = tool.scriptJson,
                    host = buildHost(appCtx),
                    initialVars = vars,
                    shouldAbort = { !isRunning(tool.id) },
                )
                vars.clear()
                vars.putAll(report.variables)

                val statusMsg = if (report.matchedCondition) {
                    "Triggered • ${report.actionsRun} action(s)"
                } else {
                    "Watching (#$tick/$maxTicks)"
                }
                updateStatus(tool, tick, maxTicks, statusMsg, watchCoords)
                if (report.matchedCondition) {
                    repository.recordCustomToolRun(tool.id, statusMsg)
                    repository.addScriptLog(tool.id, tool.name, "matched", report.logs.joinToString("; "))
                }
                delay(interval)
            }
            repository.addScriptLog(tool.id, tool.name, "stopped", "Reached max ticks ($maxTicks).")
            stop(tool.id)
        }
        activeJobs[tool.id] = job
        updateStatus(tool, 0, tool.maxTicks.coerceIn(1, 1000), "Starting...", watchCoords)
    }

    private fun extractWatchCoords(scriptJson: String): Pair<Int, Int>? = runCatching {
        val m = Regex(""""x"\s*:\s*(\d+)[\s\S]{0,40}?"y"\s*:\s*(\d+)""").find(scriptJson) ?: return null
        val x = m.groupValues[1].toIntOrNull() ?: return null
        val y = m.groupValues[2].toIntOrNull() ?: return null
        x to y
    }.getOrNull()

    private fun updateStatus(
        tool: CustomToolEntity,
        tick: Int,
        maxTicks: Int,
        lastStatus: String,
        watchCoords: Pair<Int, Int>?,
    ) {
        _activeScripts.update { list ->
            val rest = list.filterNot { it.toolId == tool.id }
            rest + ActiveScriptStatus(tool.id, tool.name, tick, maxTicks, lastStatus, watchCoords?.first, watchCoords?.second)
        }
        syncIslandIndicator()
    }
}

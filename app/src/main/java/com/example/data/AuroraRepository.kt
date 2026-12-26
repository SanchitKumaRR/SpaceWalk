package com.example.data

import com.example.context.ContextLedgerEntry
import com.example.context.ContextLedgerSnapshot
import com.example.context.RollingContextLedger
import kotlinx.coroutines.flow.Flow

class AuroraRepository(private val dao: AuroraDao) {
    val sessions: Flow<List<ChatSessionEntity>> = dao.observeSessions()
    val reports: Flow<List<ChatSessionEntity>> = dao.observeReports()
    val checkIns: Flow<List<ScheduledCheckInEntity>> = dao.observeCheckIns()
    val memories: Flow<List<AgentMemoryEntity>> = dao.observeMemories()
    val routines: Flow<List<SavedRoutineEntity>> = dao.observeRoutines()

    // v2.0.0 reactive streams
    val customToolkits: Flow<List<CustomToolkitEntity>> = dao.observeCustomToolkits()
    val customTools: Flow<List<CustomToolEntity>> = dao.observeCustomTools()
    val scriptLogs: Flow<List<ScriptRunLogEntity>> = dao.observeScriptLogs()
    val recentReplayFrames: Flow<List<ActionReplayFrameEntity>> = dao.observeRecentReplayFrames()
    val pocketItems: Flow<List<PocketItemEntity>> = dao.observePocketItems()
    val watchdogs: Flow<List<ScreenWatchdogEntity>> = dao.observeWatchdogs()
    val triggers: Flow<List<SixthSenseTriggerEntity>> = dao.observeTriggers()
    val briefings: Flow<List<ScheduledBriefingEntity>> = dao.observeBriefings()

    // v2.1.0 reactive streams
    val dailyContext: Flow<List<DailyContextEntryEntity>> = dao.observeDailyContext()
    val modelSlots: Flow<List<ModelSlotEntity>> = dao.observeModelSlots()
    val projects: Flow<List<ProjectEntity>> = dao.observeProjects()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>> = dao.observeMessages(sessionId)
    fun observeSteps(sessionId: Long): Flow<List<AgentStepEntity>> = dao.observeSteps(sessionId)
    fun observeTaskNodes(sessionId: Long): Flow<List<TaskGraphNodeEntity>> = dao.observeTaskNodes(sessionId)
    fun observeReplayFrames(sessionId: Long): Flow<List<ActionReplayFrameEntity>> = dao.observeReplayFrames(sessionId)
    fun observeCitations(sessionId: Long): Flow<List<ReportCitationEntity>> = dao.observeCitations(sessionId)

    suspend fun getRecentMessages(sessionId: Long, limit: Int = 20): List<ChatMessageEntity> =
        dao.getRecentMessagesDesc(sessionId, limit).reversed()

    suspend fun createSession(title: String, sourceUrl: String? = null, isReport: Boolean = false): Long =
        dao.insertSession(ChatSessionEntity(title = title.take(72), sourceUrl = sourceUrl, isReport = isReport))

    suspend fun updateSession(
        sessionId: Long,
        title: String,
        summary: String,
        isReport: Boolean,
        sourceUrl: String?,
    ) = dao.updateSession(sessionId, title.take(72), summary.take(260), isReport, sourceUrl)

    suspend fun deleteSession(sessionId: Long) {
        dao.deleteMessagesForSession(sessionId)
        dao.deleteSession(sessionId)
    }

    suspend fun insertMessage(msg: ChatMessageEntity): Long = dao.insertMessage(msg)

    suspend fun updateMessage(id: Long, content: String, thinking: String, isReport: Boolean) =
        dao.updateMessage(id, content, thinking, isReport)

    suspend fun getLastMessage(sessionId: Long): ChatMessageEntity? = dao.getLastMessage(sessionId)

    suspend fun insertStep(step: AgentStepEntity): Long = dao.insertStep(step)

    suspend fun updateStep(id: Long, status: String, outputPreview: String) =
        dao.updateStep(id, status, outputPreview.take(400))

    suspend fun addCheckIn(checkIn: ScheduledCheckInEntity): Long = dao.insertCheckIn(checkIn)
    suspend fun deleteCheckIn(id: Long) = dao.deleteCheckIn(id)

    suspend fun getEnabledMemories(): List<AgentMemoryEntity> = dao.getEnabledMemories()
    suspend fun addMemory(content: String, category: String = "Preference"): Long =
        dao.insertMemory(AgentMemoryEntity(content = content.trim().take(240), category = category))
    suspend fun setMemoryEnabled(id: Long, enabled: Boolean) = dao.setMemoryEnabled(id, enabled)
    suspend fun deleteMemory(id: Long) = dao.deleteMemory(id)

    suspend fun saveRoutine(title: String, prompt: String, quizMode: Boolean = false, stepHint: String = ""): Long =
        dao.insertRoutine(
            SavedRoutineEntity(
                title = title.trim().take(64),
                prompt = prompt.trim().take(800),
                quizMode = quizMode,
                stepHint = stepHint.take(120),
            ),
        )
    suspend fun markRoutineRun(id: Long) = dao.markRoutineRun(id)
    suspend fun deleteRoutine(id: Long) = dao.deleteRoutine(id)

    // Custom Toolkits & Script DSL
    suspend fun createOrGetCustomToolkit(name: String, description: String = "", iconName: String = "auto_awesome"): Long {
        val slug = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "custom_toolkit" }
        val existing = dao.findCustomToolkitBySlug(slug)
        if (existing != null) return existing.id
        return dao.insertCustomToolkit(
            CustomToolkitEntity(slug = slug, name = name.trim().take(64), description = description.take(240), iconName = iconName),
        )
    }
    suspend fun deleteCustomToolkit(id: Long) = dao.deleteCustomToolkit(id)

    suspend fun createCustomTool(tool: CustomToolEntity): Long = dao.insertCustomTool(tool)
    suspend fun getAllCustomTools(): List<CustomToolEntity> = dao.getAllCustomTools()
    suspend fun getCustomTool(idOrName: String): CustomToolEntity? {
        val id = idOrName.toLongOrNull()
        return if (id != null) dao.getCustomToolById(id) else dao.getCustomToolByName(idOrName.trim())
    }
    suspend fun setCustomToolLoopEnabled(id: Long, enabled: Boolean) = dao.setCustomToolLoopEnabled(id, enabled)
    suspend fun recordCustomToolRun(id: Long, result: String) = dao.recordCustomToolRun(id, result.take(300))
    suspend fun deleteCustomTool(id: Long) {
        dao.clearScriptLogsForTool(id)
        dao.deleteCustomTool(id)
    }
    suspend fun addScriptLog(toolId: Long, toolName: String, status: String, detail: String) =
        dao.insertScriptLog(ScriptRunLogEntity(toolId = toolId, toolName = toolName, status = status, detail = detail.take(260)))

    // DAG, Replay, Pocket, Watchdogs, Triggers, Citations & Briefings
    suspend fun insertTaskNode(node: TaskGraphNodeEntity): Long = dao.insertTaskNode(node)
    suspend fun updateTaskNode(id: Long, status: String, output: String) = dao.updateTaskNode(id, status, output.take(300))
    suspend fun insertReplayFrame(frame: ActionReplayFrameEntity): Long = dao.insertReplayFrame(frame)

    suspend fun addPocketItem(title: String, content: String, itemType: String = "note", tags: String = ""): Long =
        dao.insertPocketItem(PocketItemEntity(title = title.trim().take(80), content = content.take(2000), itemType = itemType, tags = tags))
    suspend fun setPocketPinned(id: Long, pinned: Boolean) = dao.setPocketPinned(id, pinned)
    suspend fun deletePocketItem(id: Long) = dao.deletePocketItem(id)

    suspend fun addWatchdog(watchdog: ScreenWatchdogEntity): Long = dao.insertWatchdog(watchdog)
    suspend fun setWatchdogEnabled(id: Long, enabled: Boolean) = dao.setWatchdogEnabled(id, enabled)
    suspend fun updateWatchdogDelta(id: Long, delta: Float) = dao.updateWatchdogDelta(id, delta)
    suspend fun deleteWatchdog(id: Long) = dao.deleteWatchdog(id)

    suspend fun addTrigger(trigger: SixthSenseTriggerEntity): Long = dao.insertTrigger(trigger)
    suspend fun setTriggerEnabled(id: Long, enabled: Boolean) = dao.setTriggerEnabled(id, enabled)
    suspend fun deleteTrigger(id: Long) = dao.deleteTrigger(id)

    suspend fun insertCitation(citation: ReportCitationEntity): Long = dao.insertCitation(citation)

    suspend fun addBriefing(briefing: ScheduledBriefingEntity): Long = dao.insertBriefing(briefing)
    suspend fun setBriefingEnabled(id: Long, enabled: Boolean) = dao.setBriefingEnabled(id, enabled)
    suspend fun markBriefingRun(id: Long, summary: String, nextRun: Long) = dao.markBriefingRun(id, summary.take(300), nextRun)
    suspend fun deleteBriefing(id: Long) = dao.deleteBriefing(id)

    // v2.1.0 Daily + 5,000-Char Rolling Context Ledger
    suspend fun getDailyContextEntries(): List<ContextLedgerEntry> =
        dao.getAllDailyContext().map { e ->
            ContextLedgerEntry(
                id = e.id,
                dayKey = e.dayKey,
                role = e.role,
                summary = e.summary,
                timestampMs = e.timestampMs,
            )
        }

    suspend fun appendDailyContext(role: String, summary: String, nowMs: Long = System.currentTimeMillis()): ContextLedgerSnapshot {
        val currentEntities = dao.getAllDailyContext()
        val storedDayKey = currentEntities.firstOrNull()?.dayKey.orEmpty()
        val current = currentEntities.map { e ->
            ContextLedgerEntry(e.id, e.dayKey, e.role, e.summary, e.timestampMs)
        }
        val snapshot = RollingContextLedger.append(
            existing = current,
            storedDayKey = storedDayKey,
            role = role,
            summary = summary,
            nowMs = nowMs,
        )
        if (snapshot.wasResetReason != null) {
            dao.clearDailyContext()
        }
        val incoming = snapshot.entries.lastOrNull()
        if (incoming != null) {
            dao.insertDailyContextEntry(
                DailyContextEntryEntity(
                    dayKey = incoming.dayKey,
                    role = incoming.role,
                    summary = incoming.summary,
                    timestampMs = incoming.timestampMs,
                ),
            )
        }
        return snapshot
    }

    suspend fun clearDailyContext() = dao.clearDailyContext()

    // v2.1.0 Model Orchestration Slots
    suspend fun getAllModelSlots(): List<ModelSlotEntity> = dao.getAllModelSlots()
    suspend fun addModelSlot(slot: ModelSlotEntity): Long = dao.insertModelSlot(slot)
    suspend fun setModelSlotEnabled(id: Long, enabled: Boolean) = dao.setModelSlotEnabled(id, enabled)
    suspend fun deleteModelSlot(id: Long) = dao.deleteModelSlot(id)

    // v2.1.0 Multi-Bot Collaborative Projects
    fun observeProjectBots(projectId: Long): Flow<List<ProjectBotEntity>> = dao.observeProjectBots(projectId)
    fun observeProjectLogs(projectId: Long): Flow<List<ProjectLogEntity>> = dao.observeProjectLogs(projectId)

    suspend fun getProjectById(id: Long): ProjectEntity? = dao.getProjectById(id)
    suspend fun getProjectBySlug(slug: String): ProjectEntity? = dao.getProjectBySlug(slug)
    suspend fun insertProject(project: ProjectEntity): Long = dao.insertProject(project)
    suspend fun deleteProject(id: Long) {
        dao.deleteLogsForProject(id)
        dao.deleteBotsForProject(id)
        dao.deleteProject(id)
    }

    suspend fun getProjectBots(projectId: Long): List<ProjectBotEntity> = dao.getProjectBots(projectId)
    suspend fun insertProjectBot(bot: ProjectBotEntity): Long = dao.insertProjectBot(bot)
    suspend fun setProjectBotStatus(id: Long, status: String) = dao.setProjectBotStatus(id, status)
    suspend fun deleteProjectBot(id: Long) = dao.deleteProjectBot(id)

    suspend fun getProjectLogs(projectId: Long): List<ProjectLogEntity> = dao.getProjectLogs(projectId)
    suspend fun appendProjectLog(
        projectId: Long,
        botName: String,
        botRole: String,
        kind: String,
        content: String,
    ): Long = dao.insertProjectLog(
        ProjectLogEntity(
            projectId = projectId,
            botName = botName.trim().take(48),
            botRole = botRole.trim().take(48),
            kind = kind,
            content = content.trim().take(2000),
        ),
    )
    suspend fun clearProjectLogs(projectId: Long) = dao.deleteLogsForProject(projectId)
}



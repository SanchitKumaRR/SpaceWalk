package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AuroraDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE isReport = 1 ORDER BY updatedAt DESC")
    fun observeReports(): Flow<List<ChatSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, summary = :summary, isReport = :isReport, sourceUrl = :sourceUrl, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSession(
        sessionId: Long,
        title: String,
        summary: String,
        isReport: Boolean,
        sourceUrl: String?,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessagesDesc(sessionId: Long, limit: Int): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastMessage(sessionId: Long): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET content = :content, thinking = :thinking, isReport = :isReport WHERE id = :id")
    suspend fun updateMessage(id: Long, content: String, thinking: String, isReport: Boolean)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: Long)

    @Query("SELECT * FROM agent_steps WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeSteps(sessionId: Long): Flow<List<AgentStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: AgentStepEntity): Long

    @Query("UPDATE agent_steps SET status = :status, outputPreview = :outputPreview WHERE id = :id")
    suspend fun updateStep(id: Long, status: String, outputPreview: String)

    @Query("SELECT * FROM scheduled_checkins ORDER BY triggerAtMillis ASC")
    fun observeCheckIns(): Flow<List<ScheduledCheckInEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCheckIn(checkIn: ScheduledCheckInEntity): Long

    @Query("DELETE FROM scheduled_checkins WHERE id = :id")
    suspend fun deleteCheckIn(id: Long)

    // Persistent Memories
    @Query("SELECT * FROM agent_memories ORDER BY createdAt DESC")
    fun observeMemories(): Flow<List<AgentMemoryEntity>>

    @Query("SELECT * FROM agent_memories WHERE enabled = 1 ORDER BY createdAt DESC LIMIT 30")
    suspend fun getEnabledMemories(): List<AgentMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: AgentMemoryEntity): Long

    @Query("UPDATE agent_memories SET enabled = :enabled WHERE id = :id")
    suspend fun setMemoryEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM agent_memories WHERE id = :id")
    suspend fun deleteMemory(id: Long)

    // Saved Routines
    @Query("SELECT * FROM saved_routines ORDER BY lastRunAt DESC, createdAt DESC")
    fun observeRoutines(): Flow<List<SavedRoutineEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(routine: SavedRoutineEntity): Long

    @Query("UPDATE saved_routines SET runCount = runCount + 1, lastRunAt = :lastRunAt WHERE id = :id")
    suspend fun markRoutineRun(id: Long, lastRunAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM saved_routines WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    // ==================== v2.0.0 Custom Toolkits & Script DSL ====================

    @Query("SELECT * FROM custom_toolkits ORDER BY createdAt DESC")
    fun observeCustomToolkits(): Flow<List<CustomToolkitEntity>>

    @Query("SELECT * FROM custom_toolkits WHERE slug = :slug LIMIT 1")
    suspend fun findCustomToolkitBySlug(slug: String): CustomToolkitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomToolkit(toolkit: CustomToolkitEntity): Long

    @Query("DELETE FROM custom_toolkits WHERE id = :id")
    suspend fun deleteCustomToolkit(id: Long)

    @Query("SELECT * FROM custom_tools ORDER BY createdAt DESC")
    fun observeCustomTools(): Flow<List<CustomToolEntity>>

    @Query("SELECT * FROM custom_tools ORDER BY createdAt DESC")
    suspend fun getAllCustomTools(): List<CustomToolEntity>

    @Query("SELECT * FROM custom_tools WHERE id = :id LIMIT 1")
    suspend fun getCustomToolById(id: Long): CustomToolEntity?

    @Query("SELECT * FROM custom_tools WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getCustomToolByName(name: String): CustomToolEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomTool(tool: CustomToolEntity): Long

    @Query("UPDATE custom_tools SET loopEnabled = :enabled WHERE id = :id")
    suspend fun setCustomToolLoopEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE custom_tools SET runCount = runCount + 1, lastResult = :result, lastRunAt = :ts WHERE id = :id")
    suspend fun recordCustomToolRun(id: Long, result: String, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_tools WHERE id = :id")
    suspend fun deleteCustomTool(id: Long)

    @Query("SELECT * FROM script_run_logs ORDER BY timestamp DESC LIMIT 80")
    fun observeScriptLogs(): Flow<List<ScriptRunLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScriptLog(log: ScriptRunLogEntity): Long

    @Query("DELETE FROM script_run_logs WHERE toolId = :toolId")
    suspend fun clearScriptLogsForTool(toolId: Long)

    // ==================== DAG Task Graph & Action Replay ====================

    @Query("SELECT * FROM task_graph_nodes WHERE sessionId = :sessionId ORDER BY id ASC")
    fun observeTaskNodes(sessionId: Long): Flow<List<TaskGraphNodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaskNode(node: TaskGraphNodeEntity): Long

    @Query("UPDATE task_graph_nodes SET status = :status, outputPreview = :output WHERE id = :id")
    suspend fun updateTaskNode(id: Long, status: String, output: String)

    @Query("SELECT * FROM action_replay_frames WHERE sessionId = :sessionId ORDER BY stepIndex ASC")
    fun observeReplayFrames(sessionId: Long): Flow<List<ActionReplayFrameEntity>>

    @Query("SELECT * FROM action_replay_frames ORDER BY timestamp DESC LIMIT 60")
    fun observeRecentReplayFrames(): Flow<List<ActionReplayFrameEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplayFrame(frame: ActionReplayFrameEntity): Long

    // ==================== Pocket, Watchdog, Triggers, Citations & Briefings ====================

    @Query("SELECT * FROM pocket_items ORDER BY pinned DESC, createdAt DESC")
    fun observePocketItems(): Flow<List<PocketItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPocketItem(item: PocketItemEntity): Long

    @Query("UPDATE pocket_items SET pinned = :pinned WHERE id = :id")
    suspend fun setPocketPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM pocket_items WHERE id = :id")
    suspend fun deletePocketItem(id: Long)

    @Query("SELECT * FROM screen_watchdogs ORDER BY createdAt DESC")
    fun observeWatchdogs(): Flow<List<ScreenWatchdogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchdog(watchdog: ScreenWatchdogEntity): Long

    @Query("UPDATE screen_watchdogs SET enabled = :enabled WHERE id = :id")
    suspend fun setWatchdogEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE screen_watchdogs SET lastDeltaPct = :delta WHERE id = :id")
    suspend fun updateWatchdogDelta(id: Long, delta: Float)

    @Query("DELETE FROM screen_watchdogs WHERE id = :id")
    suspend fun deleteWatchdog(id: Long)

    @Query("SELECT * FROM sixth_sense_triggers ORDER BY createdAt DESC")
    fun observeTriggers(): Flow<List<SixthSenseTriggerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrigger(trigger: SixthSenseTriggerEntity): Long

    @Query("UPDATE sixth_sense_triggers SET enabled = :enabled WHERE id = :id")
    suspend fun setTriggerEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM sixth_sense_triggers WHERE id = :id")
    suspend fun deleteTrigger(id: Long)

    @Query("SELECT * FROM report_citations WHERE sessionId = :sessionId ORDER BY refIndex ASC")
    fun observeCitations(sessionId: Long): Flow<List<ReportCitationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCitation(citation: ReportCitationEntity): Long

    @Query("SELECT * FROM scheduled_briefings ORDER BY hourOfDay ASC, minuteOfHour ASC")
    fun observeBriefings(): Flow<List<ScheduledBriefingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBriefing(briefing: ScheduledBriefingEntity): Long

    @Query("UPDATE scheduled_briefings SET enabled = :enabled WHERE id = :id")
    suspend fun setBriefingEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE scheduled_briefings SET lastRunSummary = :summary, nextRunMillis = :nextRun WHERE id = :id")
    suspend fun markBriefingRun(id: Long, summary: String, nextRun: Long)

    @Query("DELETE FROM scheduled_briefings WHERE id = :id")
    suspend fun deleteBriefing(id: Long)

    // ==================== v2.1.0 Daily Context Ledger & Model Orchestration ====================

    @Query("SELECT * FROM daily_context_logs ORDER BY timestampMs ASC")
    fun observeDailyContext(): Flow<List<DailyContextEntryEntity>>

    @Query("SELECT * FROM daily_context_logs ORDER BY timestampMs ASC")
    suspend fun getAllDailyContext(): List<DailyContextEntryEntity>

    @Query("SELECT * FROM daily_context_logs WHERE dayKey = :dayKey ORDER BY timestampMs ASC")
    suspend fun getDailyContextForDay(dayKey: String): List<DailyContextEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyContextEntry(entry: DailyContextEntryEntity): Long

    @Query("DELETE FROM daily_context_logs")
    suspend fun clearDailyContext()

    @Query("SELECT * FROM model_slots ORDER BY id ASC")
    fun observeModelSlots(): Flow<List<ModelSlotEntity>>

    @Query("SELECT * FROM model_slots ORDER BY id ASC")
    suspend fun getAllModelSlots(): List<ModelSlotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModelSlot(slot: ModelSlotEntity): Long

    @Query("UPDATE model_slots SET enabled = :enabled WHERE id = :id")
    suspend fun setModelSlotEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM model_slots WHERE id = :id")
    suspend fun deleteModelSlot(id: Long)

    // ==================== v2.1.0 Multi-Bot Collaborative Projects ====================

    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): ProjectEntity?

    @Query("SELECT * FROM projects WHERE slug = :slug LIMIT 1")
    suspend fun getProjectBySlug(slug: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    @Query("SELECT * FROM project_bots WHERE projectId = :projectId ORDER BY id ASC")
    fun observeProjectBots(projectId: Long): Flow<List<ProjectBotEntity>>

    @Query("SELECT * FROM project_bots WHERE projectId = :projectId ORDER BY id ASC")
    suspend fun getProjectBots(projectId: Long): List<ProjectBotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProjectBot(bot: ProjectBotEntity): Long

    @Query("UPDATE project_bots SET status = :status WHERE id = :id")
    suspend fun setProjectBotStatus(id: Long, status: String)

    @Query("DELETE FROM project_bots WHERE id = :id")
    suspend fun deleteProjectBot(id: Long)

    @Query("DELETE FROM project_bots WHERE projectId = :projectId")
    suspend fun deleteBotsForProject(projectId: Long)

    @Query("SELECT * FROM project_logs WHERE projectId = :projectId ORDER BY timestampMs ASC")
    fun observeProjectLogs(projectId: Long): Flow<List<ProjectLogEntity>>

    @Query("SELECT * FROM project_logs WHERE projectId = :projectId ORDER BY timestampMs ASC")
    suspend fun getProjectLogs(projectId: Long): List<ProjectLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProjectLog(log: ProjectLogEntity): Long

    @Query("DELETE FROM project_logs WHERE projectId = :projectId")
    suspend fun deleteLogsForProject(projectId: Long)
}



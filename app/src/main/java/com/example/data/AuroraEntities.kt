package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val isReport: Boolean = false,
    val sourceUrl: String? = null,
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String, // "user", "assistant", "system", "tool"
    val content: String,
    val thinking: String = "",
    val imageBase64: String? = null,
    val attachedUrl: String? = null,
    val isReport: Boolean = false,
    val toolName: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "agent_steps")
data class AgentStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val stepIndex: Int,
    val toolName: String,
    val toolArgsJson: String,
    val status: String, // "pending", "approved", "denied", "done", "error", "paused"
    val outputPreview: String = "",
    val displayLabel: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "scheduled_checkins")
data class ScheduledCheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prompt: String,
    val triggerAtMillis: Long,
    val repeatIntervalMillis: Long = 0L,
    val enabled: Boolean = true,
    val lastRunSummary: String = "",
)

@Entity(tableName = "agent_memories")
data class AgentMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val category: String = "Preference", // Preference / Fact / Habit / Rule
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "saved_routines")
data class SavedRoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val prompt: String,
    val quizMode: Boolean = false,
    val stepHint: String = "",
    val runCount: Int = 0,
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

// ==================== v2.0.0 Room Entities ====================

@Entity(tableName = "custom_toolkits")
data class CustomToolkitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val slug: String,
    val name: String,
    val description: String = "",
    val iconName: String = "auto_awesome",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "custom_tools")
data class CustomToolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolkitId: Long,
    val name: String,
    val description: String = "",
    val scriptJson: String,
    val appPackage: String = "",
    val loopEnabled: Boolean = false,
    val loopIntervalMs: Long = 1000L,
    val maxTicks: Int = 200,
    val runCount: Int = 0,
    val lastResult: String = "",
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "script_run_logs")
data class ScriptRunLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolId: Long,
    val toolName: String,
    val status: String, // "ok", "matched", "skipped", "error", "stopped"
    val detail: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "task_graph_nodes")
data class TaskGraphNodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val nodeKey: String,
    val roleType: String, // "Planner", "Research", "UI", "Verify"
    val title: String,
    val dependsOn: String = "",
    val status: String = "queued", // "queued", "running", "done", "error"
    val outputPreview: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "action_replay_frames")
data class ActionReplayFrameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val stepIndex: Int,
    val label: String,
    val beforeHash: String = "",
    val afterHash: String = "",
    val diffPercent: Float = 0f,
    val summary: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pocket_items")
data class PocketItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val itemType: String = "note", // "note", "url", "snippet", "capture"
    val tags: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "screen_watchdogs")
data class ScreenWatchdogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val appPackage: String = "",
    val watchX: Int = 37,
    val watchY: Int = 28,
    val targetColorHex: String = "#00FF00",
    val thresholdPct: Float = 12f,
    val actionNote: String = "",
    val enabled: Boolean = true,
    val lastDeltaPct: Float = 0f,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sixth_sense_triggers")
data class SixthSenseTriggerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val triggerType: String, // "app", "battery", "time", "clipboard", "pixel"
    val triggerValue: String,
    val actionPrompt: String,
    val enabled: Boolean = true,
    val firedCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "report_citations")
data class ReportCitationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val refIndex: Int,
    val title: String,
    val url: String,
    val domainTier: String = "Web", // "Official", "Academic", "Gov/Edu", "Web"
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "scheduled_briefings")
data class ScheduledBriefingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val prompt: String,
    val hourOfDay: Int = 8,
    val minuteOfHour: Int = 0,
    val recurrence: String = "Daily", // "Daily", "Weekdays", "Weekly"
    val enabled: Boolean = true,
    val lastRunSummary: String = "",
    val nextRunMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

// ==================== v2.1.0 Daily Context Ledger & Model Orchestration ====================

@Entity(tableName = "daily_context_logs")
data class DailyContextEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayKey: String,
    val role: String, // "user", "assistant", "tool", "screen", "app", "system"
    val summary: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "model_slots")
data class ModelSlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val slotName: String,
    val role: String, // "Planner", "Vision", "Coder", "Verifier", "Fallback"
    val baseUrl: String,
    val modelId: String,
    val enabled: Boolean = true,
    val blobVariantSeed: Long = 0L,
)

// ==================== v2.1.0 Multi-Bot Collaborative Projects ====================

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val slug: String,
    val name: String,
    val goal: String,
    val workspaceDir: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "project_bots")
data class ProjectBotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val role: String,
    val taskPrompt: String,
    val modelId: String = "",
    val spawnedBy: String = "User",
    val tier: Int = 0, // 0 = Main (up to 5 SubModels), 1 = SubModel (up to 1 NanoModel), 2 = NanoModel (leaf)
    val blobVariantSeed: Long = 0L,
    val status: String = "idle", // "idle", "working", "done", "error"
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "project_logs")
data class ProjectLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val botName: String,
    val botRole: String,
    val kind: String = "chat", // "chat", "file", "summon", "system"
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
)



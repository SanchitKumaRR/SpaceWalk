package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.agent.AgentEventBus
import com.example.agent.ReActAgentRunner
import com.example.agent.ReportPayload
import com.example.audio.GeminiLiveClient
import com.example.audio.HapticEngine
import com.example.audio.MessageSoundPreset
import com.example.audio.SoundEffectEngine
import com.example.audio.VoiceEngine
import com.example.agent.AuroraIntelligence
import com.example.automation.CustomScriptRuntime
import com.example.chess.ChessEngine
import com.example.chess.ChessPosition
import com.example.context.ContextLedgerEntry
import com.example.data.ActionReplayFrameEntity
import com.example.data.AgentMemoryEntity
import com.example.data.AgentStepEntity
import com.example.data.AuroraDatabase
import com.example.data.AuroraRepository
import com.example.data.AuroraSettings
import com.example.data.ChatMessageEntity
import com.example.data.ChatSessionEntity
import com.example.data.CustomToolEntity
import com.example.data.EncryptedSettingsStore
import com.example.data.MessageFrequency
import com.example.data.PocketItemEntity
import com.example.data.ProjectBotEntity
import com.example.data.ProjectEntity
import com.example.data.ProjectLogEntity
import com.example.data.ProviderPreset
import com.example.data.SavedRoutineEntity
import com.example.data.ScheduledBriefingEntity
import com.example.data.ScheduledCheckInEntity
import com.example.projects.DramaArgumentEvent
import com.example.projects.JailedBlobRecord
import com.example.projects.OrchestratedIdentityCatalog
import com.example.projects.OrchestratedModelIdentity
import com.example.projects.PersonaDramaCatalog
import com.example.projects.ProjectTeamRunner
import com.example.navigation.NavigationToolkitsCatalog
import com.example.navigation.SmartNavigator
import com.example.navigation.WhatsAppToolkit
import com.example.toolkits.ToolkitExecutors
import com.example.toolkits.ToolkitRegistry
import com.example.ui.components.ProceduralCityCatalog
import com.example.workspace.WorkspaceFileInfo
import com.example.workspace.WorkspaceSandbox
import org.json.JSONObject
import com.example.motion.IdlePersonality
import com.example.motion.TaskArchetype
import com.example.network.OpenAiStreamingClient
import com.example.presence.AuroraPresenceMonitor
import com.example.presence.CheckInScheduler
import com.example.presence.ProactiveNotifier
import com.example.service.AgentAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AuroraViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = EncryptedSettingsStore(application)
    private val repository = AuroraRepository(AuroraDatabase.getInstance(application).auroraDao())
    private val apiClient = OpenAiStreamingClient()
    val voiceEngine = VoiceEngine(application)
    val geminiLiveClient = GeminiLiveClient()
    private val agentRunner = ReActAgentRunner(
        context = application,
        repository = repository,
        client = apiClient,
        voiceEngine = voiceEngine,
    )

    val settings: StateFlow<AuroraSettings> = settingsStore.settings

    val sessions: StateFlow<List<ChatSessionEntity>> = repository.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<ChatSessionEntity>> = repository.reports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val checkIns: StateFlow<List<ScheduledCheckInEntity>> = repository.checkIns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<AgentMemoryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val routines: StateFlow<List<SavedRoutineEntity>> = repository.routines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // v2.0.0 Studio, Custom Tools, Pocket, Replay & Briefings
    val customTools: StateFlow<List<CustomToolEntity>> = repository.customTools
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pocketItems: StateFlow<List<PocketItemEntity>> = repository.pocketItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentReplayFrames: StateFlow<List<ActionReplayFrameEntity>> = repository.recentReplayFrames
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val briefings: StateFlow<List<ScheduledBriefingEntity>> = repository.briefings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // v2.1.0 Daily Context Ledger, Multi-Bot Projects, Chess & Workspace
    val dailyContextEntries: StateFlow<List<ContextLedgerEntry>> = repository.dailyContext
        .map { list -> list.map { e -> ContextLedgerEntry(e.id, e.dayKey, e.role, e.summary, e.timestampMs) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<ProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedProjectId = MutableStateFlow<Long?>(null)
    val selectedProjectId: StateFlow<Long?> = _selectedProjectId.asStateFlow()

    val selectedProjectBots: StateFlow<List<ProjectBotEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeProjectBots(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedProjectLogs: StateFlow<List<ProjectLogEntity>> = _selectedProjectId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeProjectLogs(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _workspaceFiles = MutableStateFlow<List<WorkspaceFileInfo>>(emptyList())
    val workspaceFiles: StateFlow<List<WorkspaceFileInfo>> = _workspaceFiles.asStateFlow()

    private val _chessAnalysisReport = MutableStateFlow<String?>(null)
    val chessAnalysisReport: StateFlow<String?> = _chessAnalysisReport.asStateFlow()

    private val _projectRunStatus = MutableStateFlow<String?>(null)
    val projectRunStatus: StateFlow<String?> = _projectRunStatus.asStateFlow()

    // v2.2.0 Orchestrated Model Identities (click any blob to wear over apps!), Megacity, Drama & 60m Jail
    private val _orchestratedRoster = MutableStateFlow<List<OrchestratedModelIdentity>>(
        OrchestratedIdentityCatalog.createDefaultRoster(),
    )
    val orchestratedRoster: StateFlow<List<OrchestratedModelIdentity>> = _orchestratedRoster.asStateFlow()

    private val _citySeed = MutableStateFlow(42073L)
    val citySeed: StateFlow<Long> = _citySeed.asStateFlow()

    private val _dramaEvents = MutableStateFlow<List<DramaArgumentEvent>>(emptyList())
    val dramaEvents: StateFlow<List<DramaArgumentEvent>> = _dramaEvents.asStateFlow()

    private val _jailedRecords = MutableStateFlow<List<JailedBlobRecord>>(emptyList())
    val jailedRecords: StateFlow<List<JailedBlobRecord>> = _jailedRecords.asStateFlow()

    private val _currentSessionId = MutableStateFlow<Long?>(null)
    val currentSessionId: StateFlow<Long?> = _currentSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _currentSessionId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSteps: StateFlow<List<AgentStepEntity>> = _currentSessionId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeSteps(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _streamingContent = MutableStateFlow("")
    val streamingContent: StateFlow<String> = _streamingContent.asStateFlow()

    private val _streamingThinking = MutableStateFlow("")
    val streamingThinking: StateFlow<String> = _streamingThinking.asStateFlow()

    private val _connectionStatus = MutableStateFlow<String?>(null)
    val connectionStatus: StateFlow<String?> = _connectionStatus.asStateFlow()

    private val _screenDiagStatus = MutableStateFlow<String?>(null)
    val screenDiagStatus: StateFlow<String?> = _screenDiagStatus.asStateFlow()

    private val _activeReportModal = MutableStateFlow<ReportPayload?>(null)
    val activeReportModal: StateFlow<ReportPayload?> = _activeReportModal.asStateFlow()

    init {
        AuroraPresenceMonitor.register(application)
        viewModelScope.launch {
            settings.collect { s ->
                SoundEffectEngine.enabled = s.sfxEnabled
                SoundEffectEngine.messagePreset = MessageSoundPreset.entries.firstOrNull {
                    it.id.equals(s.messageSoundPreset, ignoreCase = true)
                } ?: MessageSoundPreset.AURORA_CHIME
                SoundEffectEngine.customMessageSoundUri = s.customMessageSoundUri
                HapticEngine.enabled = s.hapticsEnabled
                voiceEngine.isMuted = s.voiceMuted
                voiceEngine.voiceMode = s.voiceMode
                voiceEngine.neuralVoiceId = s.neuralVoiceId
                voiceEngine.speechRate = s.voiceSpeed
                voiceEngine.speechPitch = s.voicePitch
                voiceEngine.preferredLanguageCode = s.preferredLanguageCode
                voiceEngine.customTtsEndpoint = s.customTtsEndpoint
                voiceEngine.customTtsApiKey = s.customTtsApiKey
                voiceEngine.customTtsModel = s.customTtsModel
                voiceEngine.customTtsVoice = s.customTtsVoice
                voiceEngine.customSttEndpoint = s.customSttEndpoint
                voiceEngine.customSttApiKey = s.customSttApiKey
                voiceEngine.customSttModel = s.customSttModel
                if (s.autoIdlePersonality) {
                    applyAutoPersonality()
                }
                // Sync persisted orchestrated roster & active worn overlay blob
                val parsedRoster = OrchestratedIdentityCatalog.fromJson(s.orchestratedIdentitiesJson)
                if (parsedRoster.isNotEmpty()) {
                    _orchestratedRoster.value = parsedRoster
                }
                if (s.activeOverlayBlobCustom && s.activeOverlayBlobSeed != 0L) {
                    AgentEventBus.setOverlayBlob(
                        seed = s.activeOverlayBlobSeed,
                        name = s.activeOverlayBlobName,
                        job = s.activeOverlayBlobJob,
                        custom = true,
                    )
                }
            }
        }
        viewModelScope.launch {
            AgentEventBus.remoteReplies.collect { reply -> sendPrompt(reply, attachUrl = false) }
        }
        viewModelScope.launch {
            AgentEventBus.stopSignal.collect { stopAgent() }
        }
    }

    fun newChat() {
        _currentSessionId.value = null
        _streamingContent.value = ""
        _streamingThinking.value = ""
        AgentEventBus.dismissBlobMorph()
        AgentEventBus.setTaskArchetype(TaskArchetype.IDLE, "Omni is ready", morph = 0f)
    }

    /** Completely erases the current conversation, today's rolling 5,000-char context ledger, and any active morph panel. */
    fun eraseAllContext() {
        stopAgent()
        val activeId = _currentSessionId.value
        _currentSessionId.value = null
        _streamingContent.value = ""
        _streamingThinking.value = ""
        AgentEventBus.dismissBlobMorph()
        AgentEventBus.clearCapturedImage()
        AgentEventBus.drainFollowUps()
        AgentEventBus.setTaskArchetype(TaskArchetype.IDLE, "Context erased", morph = 0f)
        HapticEngine.tapLight(getApplication())
        viewModelScope.launch {
            runCatching { repository.clearDailyContext() }
            if (activeId != null) {
                runCatching { repository.deleteSession(activeId) }
            }
        }
    }

    fun selectSession(sessionId: Long) {
        _currentSessionId.value = sessionId
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_currentSessionId.value == sessionId) _currentSessionId.value = null
        }
    }

    fun sendPrompt(rawPrompt: String, attachUrl: Boolean = true) {
        val prompt = rawPrompt.trim()
        val capturedB64 = AgentEventBus.capturedImageBase64.value
        if (prompt.isEmpty() && capturedB64 == null) return

        // Mid-task Follow-Up Queue: steer Omni cleanly without stopping the active task!
        if (AgentEventBus.isRunning.value && prompt.isNotEmpty() && capturedB64 == null) {
            AgentEventBus.enqueueFollowUp(prompt)
            HapticEngine.tapLight(getApplication())
            return
        }

        val effectivePrompt = prompt.ifEmpty { "Analyze this captured image." }
        val url = if (attachUrl) runCatching { AgentAccessibilityService.instance?.getCurrentBrowserUrl() }.getOrNull() else null
        AgentEventBus.clearCapturedImage()

        viewModelScope.launch {
            try {
                val sessionId = _currentSessionId.value
                    ?: repository.createSession(effectivePrompt.take(54), sourceUrl = url).also {
                        _currentSessionId.value = it
                    }
                repository.insertMessage(
                    ChatMessageEntity(
                        sessionId = sessionId,
                        role = "user",
                        content = effectivePrompt,
                        imageBase64 = capturedB64,
                        attachedUrl = url,
                    ),
                )
                _streamingContent.value = ""
                _streamingThinking.value = ""
                agentRunner.runTask(
                    sessionId = sessionId,
                    userPrompt = effectivePrompt,
                    settings = settings.value,
                    imageBase64 = capturedB64,
                    attachedUrl = url,
                    onStreamUpdate = { content, thinking ->
                        _streamingContent.value = content
                        _streamingThinking.value = thinking
                    },
                )
            } catch (t: Throwable) {
                AgentEventBus.setTaskArchetype(TaskArchetype.ERROR_ALERT, t.message?.take(44) ?: "Chat error", morph = 1f)
                AgentEventBus.isRunning.value = false
            } finally {
                _streamingContent.value = ""
                _streamingThinking.value = ""
            }
        }
    }

    fun stopAgent() {
        agentRunner.cancel()
        _streamingContent.value = ""
    }

    fun toggleQuizMode() {
        settingsStore.update { it.copy(quizModeEnabled = !it.quizModeEnabled) }
    }

    // Persistent Memories
    fun addMemory(content: String, category: String = "Preference") {
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.addMemory(content, category)
        }
    }

    fun toggleMemory(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.setMemoryEnabled(id, enabled)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            repository.deleteMemory(id)
        }
    }

    // Saved Routines & One-Tap Replay
    fun saveRoutine(title: String, prompt: String, quizMode: Boolean = false, stepHint: String = "") {
        if (title.isBlank() || prompt.isBlank()) return
        viewModelScope.launch {
            repository.saveRoutine(title, prompt, quizMode, stepHint)
            SoundEffectEngine.playWakeChime()
        }
    }

    fun saveLastPromptAsRoutine() {
        val lastUser = messages.value.lastOrNull { it.role == "user" } ?: return
        saveRoutine(
            title = lastUser.content.take(42),
            prompt = lastUser.content,
            quizMode = settings.value.quizModeEnabled,
            stepHint = "${activeSteps.value.size} actions",
        )
    }

    fun runRoutine(routine: SavedRoutineEntity, onOpenChat: () -> Unit) {
        viewModelScope.launch {
            repository.markRoutineRun(routine.id)
            if (routine.quizMode != settings.value.quizModeEnabled) {
                settingsStore.update { it.copy(quizModeEnabled = routine.quizMode) }
            }
            newChat()
            onOpenChat()
            sendPrompt(routine.prompt, attachUrl = false)
        }
    }

    fun deleteRoutine(id: Long) {
        viewModelScope.launch {
            repository.deleteRoutine(id)
        }
    }

    fun openReport(report: ReportPayload) {
        _activeReportModal.value = report
    }

    fun openSessionAsReport(session: ChatSessionEntity) {
        viewModelScope.launch {
            val last = repository.getLastMessage(session.id)
            _activeReportModal.value = ReportPayload(
                sessionId = session.id,
                title = session.title,
                markdown = last?.content ?: session.summary,
                sourceUrl = session.sourceUrl,
                summary = session.summary,
            )
        }
    }

    fun closeReportModal() {
        _activeReportModal.value = null
    }

    fun updateSettings(transform: (AuroraSettings) -> AuroraSettings) {
        settingsStore.update(transform)
    }

    fun selectProviderPreset(preset: ProviderPreset) {
        settingsStore.update {
            it.copy(provider = preset, baseUrl = preset.baseUrl, model = preset.defaultModel)
        }
    }

    fun setEffortLevel(effort: String) {
        settingsStore.update { it.copy(effortLevel = effort) }
    }

    fun setMessageFrequency(freq: MessageFrequency) {
        settingsStore.update { it.copy(messageFrequency = freq) }
    }

    fun testConnection() {
        viewModelScope.launch {
            _connectionStatus.value = "Testing endpoint..."
            val res = apiClient.testConnection(settings.value)
            _connectionStatus.value = res.fold(
                onSuccess = {
                    SoundEffectEngine.playTaskCompleteChord()
                    "✓ $it"
                },
                onFailure = {
                    SoundEffectEngine.playErrorThud()
                    "✕ ${it.message}"
                },
            )
        }
    }

    suspend fun verifyCandidateProvider(
        providerName: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ): Result<String> {
        val res = apiClient.verifyProviderConnection(providerName, baseUrl, apiKey, model)
        res.onSuccess { SoundEffectEngine.playTaskCompleteChord() }
            .onFailure { SoundEffectEngine.playErrorThud() }
        return res
    }

    fun testScreenReadAndTap() {
        val acc = AgentAccessibilityService.instance
        if (acc == null) {
            _screenDiagStatus.value = "Accessibility service is not enabled yet. Use the shortcut below."
            return
        }
        val url = acc.getCurrentBrowserUrl()
        val dump = acc.getScreenStateSummary(maxNodes = 12)
        _screenDiagStatus.value = buildString {
            appendLine("✓ Accessibility active (@eN handles ready)")
            if (!url.isNullOrBlank()) appendLine("Detected URL: $url")
            append(dump.take(320))
        }
        SoundEffectEngine.playToolTick()
    }

    fun scheduleSampleCheckIn(prompt: String, delayMinutes: Long) {
        viewModelScope.launch {
            val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
            val id = repository.addCheckIn(
                ScheduledCheckInEntity(prompt = prompt, triggerAtMillis = triggerAt),
            )
            CheckInScheduler.schedule(getApplication(), id, prompt, triggerAt)
            SoundEffectEngine.playWakeChime()
        }
    }

    fun deleteCheckIn(id: Long) {
        viewModelScope.launch {
            CheckInScheduler.cancel(getApplication(), id)
            repository.deleteCheckIn(id)
        }
    }

    fun applyAutoPersonality(recentTopic: String = "") {
        runCatching {
            val app = getApplication<Application>()
            val batteryIntent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 80) ?: 80
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = (level * 100) / scale.coerceAtLeast(1)
            val p = IdlePersonality.autoSelect(charging, pct, recentTopic)
            AgentEventBus.motionState.value = AgentEventBus.motionState.value.copy(personality = p)
        }
    }

    // v2.0.0 Toolkit Explorer & Custom Script Studio actions
    fun runToolkitVariantQuick(variantId: String): String {
        val variant = ToolkitRegistry.resolveVariant(variantId) ?: return "Tool not found."
        return ToolkitExecutors.execute(getApplication(), variant, JSONObject())
    }

    fun createCustomToolFromTemplate(
        toolkitName: String,
        name: String,
        description: String,
        scriptJson: String,
        appPackage: String = "",
    ) {
        viewModelScope.launch {
            val tkId = repository.createOrGetCustomToolkit(toolkitName)
            repository.createCustomTool(
                CustomToolEntity(
                    toolkitId = tkId,
                    name = name,
                    description = description,
                    scriptJson = scriptJson,
                    appPackage = appPackage,
                ),
            )
            SoundEffectEngine.playWakeChime()
        }
    }

    fun runCustomToolOnce(tool: CustomToolEntity, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val report = CustomScriptRuntime.runOnce(getApplication(), repository, tool)
            onResult("${tool.name}: matched=${report.matchedCondition} • ${report.logs.lastOrNull().orEmpty()}")
        }
    }

    fun toggleCustomToolLoop(tool: CustomToolEntity, enable: Boolean) {
        viewModelScope.launch {
            repository.setCustomToolLoopEnabled(tool.id, enable)
            if (enable) CustomScriptRuntime.startLoop(getApplication(), repository, tool.copy(loopEnabled = true))
            else CustomScriptRuntime.stop(tool.id)
        }
    }

    fun deleteCustomTool(id: Long) {
        viewModelScope.launch {
            CustomScriptRuntime.stop(id)
            repository.deleteCustomTool(id)
        }
    }

    fun deletePocketItem(id: Long) {
        viewModelScope.launch { repository.deletePocketItem(id) }
    }

    fun addSampleBriefing() {
        viewModelScope.launch {
            val next = AuroraIntelligence.nextBriefingMillis(8, 30, "Daily")
            repository.addBriefing(
                ScheduledBriefingEntity(
                    title = "Morning AI Briefing",
                    prompt = "Summarize top 3 AI & Android news updates for today with cited sources.",
                    hourOfDay = 8,
                    minuteOfHour = 30,
                    recurrence = "Daily",
                    nextRunMillis = next,
                ),
            )
            SoundEffectEngine.playWakeChime()
        }
    }

    // ==================== v2.1.0 Arena, Projects, Grok, Skydive, Chess & Workspace ====================

    fun resetDailyContext() {
        viewModelScope.launch { repository.clearDailyContext() }
    }

    fun runGrokAction(mode: String) {
        updateSettings { it.copy(grokBotEnabled = true) }
        val prompt = when (mode) {
            "Truth-Check" -> "Run a Grok Bot Truth-Check on what's currently on my screen or in our conversation. Separate facts from hype."
            "Rapid Brief" -> "Give me a razor-sharp Grok Bot Rapid Brief of our latest context in 4 crisp bullets."
            "Roast Screen" -> "Use Grok Bot style to playfully roast the UI/content on my current screen and point out real flaws."
            else -> "Give a Live Pulse breakdown with concrete next steps."
        }
        sendPrompt(prompt, attachUrl = true)
    }

    fun runSkydive() {
        updateSettings { it.copy(skydiveEnabled = true) }
        sendPrompt("Run a GPT Skydive 4-layer deep dive on my current screen using `skydive_analyze`, then summarize the exact action plan.", attachUrl = true)
    }

    fun createProjectGame(name: String, goal: String) {
        viewModelScope.launch {
            val id = ProjectTeamRunner.createProjectWithDefaultSquad(
                repository = repository,
                name = name,
                goal = goal,
                useGameStudioDefaults = true,
            )
            _selectedProjectId.value = id
            _projectRunStatus.value = "Created '$name' with 4 unique bots sharing one codebase!"
            SoundEffectEngine.playWakeChime()
        }
    }

    fun selectProject(projectId: Long) {
        _selectedProjectId.value = projectId
    }

    fun summonChildBot(projectId: Long, parentBot: ProjectBotEntity, name: String, role: String) {
        viewModelScope.launch {
            val res = ProjectTeamRunner.summonSubBot(
                repository = repository,
                projectId = projectId,
                name = name,
                role = role,
                taskPrompt = "Assist ${parentBot.name} (${parentBot.role}) on the shared project codebase.",
                spawnedBy = parentBot.name,
                parentTier = parentBot.tier,
            )
            _projectRunStatus.value = res.fold(
                onSuccess = { b -> "Summoned ${b.name} (${b.role})!" },
                onFailure = { e -> "⚠ ${e.message}" },
            )
        }
    }

    fun runProjectBot(projectId: Long, bot: ProjectBotEntity, directive: String) {
        viewModelScope.launch {
            _projectRunStatus.value = "Running ${bot.name} (${bot.role})..."
            val out = ProjectTeamRunner.runSingleBotTurn(
                context = getApplication(),
                repository = repository,
                client = apiClient,
                settings = settings.value,
                projectId = projectId,
                bot = bot,
                userDirective = directive,
            )
            _projectRunStatus.value = "${bot.name}: ${out.take(90)}"
            refreshWorkspaceFiles()
        }
    }

    fun runFullProjectRound(projectId: Long, directive: String) {
        viewModelScope.launch {
            _projectRunStatus.value = "Running all bots collaboratively..."
            ProjectTeamRunner.runFullTeamRound(
                context = getApplication(),
                repository = repository,
                client = apiClient,
                settings = settings.value,
                projectId = projectId,
                userDirective = directive,
            )
            _projectRunStatus.value = "Team round complete! Check Shared Team Log."
            refreshWorkspaceFiles()
        }
    }

    fun openProjectIndexGame(workspaceDir: String, title: String) {
        viewModelScope.launch {
            val rel = "$workspaceDir/index.html"
            val html = WorkspaceSandbox.readFile(getApplication(), rel).getOrNull()
            if (html != null) {
                AgentEventBus.openGamePlayer(title, html)
            } else {
                val starter = WorkspaceSandbox.buildStarterGameHtml("snake", title)
                WorkspaceSandbox.writeFile(getApplication(), rel, starter)
                AgentEventBus.openGamePlayer(title, starter)
                refreshWorkspaceFiles()
            }
        }
    }

    fun analyzeChessFen(fen: String, depth: Int = 3) {
        viewModelScope.launch(Dispatchers.Default) {
            val pos = ChessPosition.fromFen(fen.trim())
            _chessAnalysisReport.value = if (pos == null) {
                "Invalid FEN string."
            } else {
                val eval = ChessEngine.findBestMove(pos, depth)
                ChessEngine.formatEvaluationReport(pos, eval)
            }
        }
    }

    fun refreshWorkspaceFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            _workspaceFiles.value = WorkspaceSandbox.listFiles(getApplication())
        }
    }

    fun createStarterGame(genre: String, title: String) {
        viewModelScope.launch {
            val html = WorkspaceSandbox.buildStarterGameHtml(genre, title)
            val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            val path = "games/$slug.html"
            withContext(Dispatchers.IO) {
                WorkspaceSandbox.writeFile(getApplication(), path, html)
            }
            refreshWorkspaceFiles()
            AgentEventBus.openGamePlayer(title, html)
            ProactiveNotifier.notifyTaskComplete(
                context = getApplication(),
                settings = settings.value,
                title = "Game Ready: $title",
                summary = "Built $path and opened in Game Player!",
                forceNotify = true,
            )
        }
    }

    fun openWorkspaceGame(relativePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val html = WorkspaceSandbox.readFile(getApplication(), relativePath).getOrNull() ?: return@launch
            AgentEventBus.openGamePlayer(relativePath.substringAfterLast('/'), html)
        }
    }

    fun deleteWorkspaceFile(relativePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            WorkspaceSandbox.deleteFile(getApplication(), relativePath)
            refreshWorkspaceFiles()
        }
    }

    // ==================== v2.2.0 Blobs Over Apps, Identities, Megacity, Drama & Jail ====================

    fun selectOverlayBlob(seed: Long, name: String, job: String) {
        AgentEventBus.setOverlayBlob(seed = seed, name = name, job = job, custom = true)
        settingsStore.update {
            it.copy(
                activeOverlayBlobSeed = seed,
                activeOverlayBlobName = name,
                activeOverlayBlobJob = job,
                activeOverlayBlobCustom = true,
            )
        }
    }

    fun resetOverlayBlobToClassic() {
        AgentEventBus.resetOverlayBlobToClassic()
        settingsStore.update {
            it.copy(
                activeOverlayBlobSeed = 0L,
                activeOverlayBlobName = "Omni",
                activeOverlayBlobJob = "Lead Orchestrator",
                activeOverlayBlobCustom = false,
            )
        }
    }

    fun randomizeModelIdentity(id: String) {
        val next = _orchestratedRoster.value.map { m ->
            if (m.id == id) OrchestratedIdentityCatalog.randomizeIdentity(m) else m
        }
        _orchestratedRoster.value = next
        settingsStore.update {
            it.copy(orchestratedIdentitiesJson = OrchestratedIdentityCatalog.toJson(next))
        }
    }

    fun addCustomOrchestratedModel(jobTitle: String, mission: String) {
        val cleanJob = jobTitle.trim().ifBlank { "Task Specialist" }
        val cleanMission = mission.trim().ifBlank { "Assists with focused tasks and verification." }
        val created = OrchestratedIdentityCatalog.createCustomIdentity(cleanJob, cleanMission)
        val next = _orchestratedRoster.value + created
        _orchestratedRoster.value = next
        settingsStore.update {
            it.copy(orchestratedIdentitiesJson = OrchestratedIdentityCatalog.toJson(next))
        }
    }

    fun shuffleCitySeed() {
        _citySeed.value = ProceduralCityCatalog.nextRandomSeed(_citySeed.value)
    }

    fun triggerDramaRound() {
        val roster = _orchestratedRoster.value
        val bots = selectedProjectBots.value
        val pool: List<Triple<Long, String, Long>> = if (bots.size >= 2) {
            bots.map { Triple(it.id, it.name, it.blobVariantSeed) }
        } else {
            roster.mapIndexed { idx, m -> Triple(idx.toLong() + 100L, m.name, m.blobSeed) }
        }
        if (pool.size < 2) return
        val now = System.currentTimeMillis()
        val activeJailedIds = _jailedRecords.value.filter { !it.isReleased(now) }.map { it.botId }.toSet()
        val freePool = pool.filter { it.first !in activeJailedIds }
        if (freePool.size < 2) return

        val aggressor = freePool.random()
        val victim = freePool.firstOrNull { it.first != aggressor.first } ?: return
        val persona = PersonaDramaCatalog.personalityForSeed(aggressor.third)
        val (event, jail) = PersonaDramaCatalog.simulateDramaEncounter(
            aggressorId = aggressor.first,
            aggressorName = aggressor.second,
            aggressorSeed = aggressor.third,
            aggressorPersona = persona,
            victimName = victim.second,
            nowMs = now,
        )
        _dramaEvents.value = (listOf(event) + _dramaEvents.value).take(24)
        if (jail != null) {
            val cleaned = _jailedRecords.value.filter { !it.isReleased(now) && it.botId != jail.botId }
            _jailedRecords.value = listOf(jail) + cleaned
            _projectRunStatus.value = "🚨 ${jail.botName} jailed 60m: ${jail.crime}"
        } else {
            _projectRunStatus.value = "💬 ${event.aggressorName} argued with ${event.targetName}"
        }
    }

    fun pardonJailedBlob(botId: Long) {
        _jailedRecords.value = _jailedRecords.value.filter { it.botId != botId }
        _projectRunStatus.value = "Released blob early from City Jail."
    }

    fun runWhatsAppQuickAction(action: String, contact: String, phone: String, message: String) {
        val args = WhatsAppToolkit.toNavArgs(action, contact, phone, message)
        val acc = AgentAccessibilityService.instance
        if (acc != null) {
            viewModelScope.launch {
                val res = SmartNavigator.execute(getApplication(), acc, SmartNavigator.compilePlan(args))
                _projectRunStatus.value = res.take(120)
            }
        } else if (phone.isNotBlank() || action.contains("link", true)) {
            val url = WhatsAppToolkit.buildDirectChatUrl(phone, message)
            runCatching {
                getApplication<Application>().startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        } else {
            sendPrompt("Use whatsapp_action to $action for ${contact.ifBlank { phone.ifBlank { "WhatsApp" } }}: $message")
        }
    }

    fun runNavToolkitRecipe(toolkitId: String, recipeId: String, customText: String = "") {
        val tk = NavigationToolkitsCatalog.resolveToolkit(toolkitId) ?: return
        val recipeObj = tk.recipes.firstOrNull {
            it.id.equals(recipeId, true) || it.label.contains(recipeId, true)
        } ?: tk.recipes.firstOrNull() ?: return
        val args = NavigationToolkitsCatalog.buildRecipeArgs(tk, recipeObj, customText)
        val acc = AgentAccessibilityService.instance
        if (acc != null) {
            viewModelScope.launch {
                val res = SmartNavigator.execute(getApplication(), acc, SmartNavigator.compilePlan(args))
                _projectRunStatus.value = res.take(120)
            }
        } else {
            sendPrompt("Use run_nav_toolkit with toolkit='${tk.id}', recipe='${recipeObj.id}', text='$customText'")
        }
    }

    override fun onCleared() {
        geminiLiveClient.disconnect()
        voiceEngine.release()
        super.onCleared()
    }
}


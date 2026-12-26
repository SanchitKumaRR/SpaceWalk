package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.chess.ChessPosition
import com.example.context.ContextLedgerEntry
import com.example.context.RollingContextLedger
import com.example.data.ProjectBotEntity
import com.example.motion.BlobDesignCatalog
import com.example.motion.BlobShapeStyle
import com.example.motion.ModelBlobAvatar
import com.example.projects.ProjectCoordinator
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraError
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AuroraViewModel
import com.example.workspace.WorkspaceSandbox

private enum class ArenaSection(val label: String) {
    PROJECTS("Lab & Projects"),
    MEGACITY("Megacity & Jail"),
    MODELS("Models (108+)"),
    TOOLKITS("WhatsApp & 125+"),
    GROK_SKYDIVE("Grok & Dive"),
    ORCHESTRATE("Orchestrator"),
    BLOBS("Blobs"),
    CHESS_GAMES("Chess & Games"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArenaHubScreen(
    viewModel: AuroraViewModel,
    onOpenChatTab: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val dailyLogs by viewModel.dailyContextEntries.collectAsState()
    val projects by viewModel.projects.collectAsState()
    val selectedProjectId by viewModel.selectedProjectId.collectAsState()
    val projectBots by viewModel.selectedProjectBots.collectAsState()
    val projectLogs by viewModel.selectedProjectLogs.collectAsState()
    val chessReport by viewModel.chessAnalysisReport.collectAsState()
    val projectStatus by viewModel.projectRunStatus.collectAsState()
    val workspaceFiles by viewModel.workspaceFiles.collectAsState()

    var section by remember { mutableStateOf(ArenaSection.PROJECTS) }

    LaunchedEffect(Unit) {
        viewModel.refreshWorkspaceFiles()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Arena Hub", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                "Liquid Glass Lab • 1.2M+ Megacity & Jail • 108+ Personalities • WhatsApp & 10.5K Nav Tools",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            // Horizontal Section Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArenaSection.entries.forEach { tab ->
                    val selected = section == tab
                    Surface(
                        shape = CircleShape,
                        color = if (selected) AuroraCyan.copy(alpha = 0.22f) else Color(0x8813182A),
                        border = BorderStroke(
                            0.9.dp,
                            if (selected) AuroraCyan else Color.White.copy(alpha = 0.14f),
                        ),
                        modifier = Modifier
                            .clickable { section = tab }
                            .testTag("arena_tab_${tab.name.lowercase()}"),
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) AuroraCyan else TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            when (section) {
                ArenaSection.PROJECTS -> ProjectsSection(
                    viewModel = viewModel,
                    projects = projects,
                    selectedProjectId = selectedProjectId,
                    bots = projectBots,
                    logs = projectLogs,
                    status = projectStatus,
                    workspaceDir = projects.firstOrNull { it.id == selectedProjectId }?.workspaceDir,
                )

                ArenaSection.MEGACITY -> MegacitySection(
                    viewModel = viewModel,
                    bots = projectBots,
                    onOpenChatTab = onOpenChatTab,
                )

                ArenaSection.MODELS -> ModelRosterSection(viewModel = viewModel)

                ArenaSection.TOOLKITS -> WhatsAppAndToolkitsSection(viewModel = viewModel)

                ArenaSection.GROK_SKYDIVE -> GrokAndSkydiveSection(
                    viewModel = viewModel,
                    grokOn = settings.grokBotEnabled,
                    skydiveOn = settings.skydiveEnabled,
                    onOpenChatTab = onOpenChatTab,
                )

                ArenaSection.ORCHESTRATE -> OrchestratorSection(
                    viewModel = viewModel,
                    dailyLogs = dailyLogs,
                )

                ArenaSection.BLOBS -> BlobLabSection(
                    viewModel = viewModel,
                    currentSeed = settings.omniBlobVariantSeed,
                )

                ArenaSection.CHESS_GAMES -> ChessAndGamesSection(
                    context = context,
                    viewModel = viewModel,
                    chessReport = chessReport,
                    files = workspaceFiles,
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectsSection(
    viewModel: AuroraViewModel,
    projects: List<com.example.data.ProjectEntity>,
    selectedProjectId: Long?,
    bots: List<ProjectBotEntity>,
    logs: List<com.example.data.ProjectLogEntity>,
    status: String?,
    workspaceDir: String?,
) {
    var newName by remember { mutableStateOf("projectGame") }
    var newGoal by remember { mutableStateOf("Build a glowing neon arcade game with sound & crisp controls.") }
    var directive by remember { mutableStateOf("") }
    var summonName by remember { mutableStateOf("") }
    var summonRole by remember { mutableStateOf("QA Tester") }

    LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.28f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Groups, null, tint = AuroraCyan, modifier = Modifier.size(20.dp))
                Text("Multi-Bot Projects", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            Text(
                "Main Models summon up to 5 SubModels. Each SubModel can summon up to 1 NanoModel. All bots share one codebase and read ALL team logs.",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Project Name", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = arenaFieldColors(),
            )
            OutlinedTextField(
                value = newGoal,
                onValueChange = { newGoal = it },
                label = { Text("Shared Goal", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = arenaFieldColors(),
            )
            Button(
                onClick = { viewModel.createProjectGame(newName, newGoal) },
                colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = Color(0xFF040914)),
                modifier = Modifier.testTag("create_project_game_button"),
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Create Project (4 Bots)")
            }

            if (projects.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    projects.forEach { p ->
                        val active = p.id == selectedProjectId
                        Surface(
                            shape = CircleShape,
                            color = if (active) AuroraViolet.copy(alpha = 0.28f) else Color(0x7713182A),
                            border = BorderStroke(0.8.dp, if (active) AuroraViolet else Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier.clickable { viewModel.selectProject(p.id) },
                        ) {
                            Text(
                                text = p.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedProjectId != null) {
        val activeProj = projects.firstOrNull { it.id == selectedProjectId }
        val wornSeed by com.example.agent.AgentEventBus.activeOverlayBlobSeed.collectAsState()
        val wornCustom by com.example.agent.AgentEventBus.activeOverlayBlobCustom.collectAsState()
        if (activeProj != null) {
            com.example.ui.components.ProjectLiquidGlassLab(
                project = activeProj,
                bots = bots,
                activeOverlayBlobSeed = wornSeed,
                activeOverlayBlobCustom = wornCustom,
                onWearBlob = { bot ->
                    val seed = if (bot.blobVariantSeed != 0L) bot.blobVariantSeed else bot.name.hashCode().toLong()
                    viewModel.selectOverlayBlob(seed, bot.name, bot.role)
                },
            )
        }
        LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${activeProj?.name ?: "Project"} Team (${bots.size} Bots • Tap any blob to wear over apps)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                status?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = AuroraEmerald)
                }

                // Render each bot with its UNIQUE procedural Blob avatar & tier/quota badge
                bots.forEach { bot ->
                    val variant = remember(bot.blobVariantSeed, bot.role, bot.name) {
                        if (bot.blobVariantSeed != 0L) BlobDesignCatalog.resolveVariant(bot.blobVariantSeed)
                        else BlobDesignCatalog.defaultVariantForRole(bot.role, bot.name)
                    }
                    val childCount = bots.count { it.spawnedBy.equals(bot.name, ignoreCase = true) }
                    val maxChildren = ProjectCoordinator.maxChildrenForTier(bot.tier)
                    val isWorn = wornCustom && wornSeed == variant.seed
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x7712192E),
                        border = BorderStroke(
                            if (isWorn) 1.4.dp else 0.75.dp,
                            if (isWorn) AuroraEmerald else variant.color.primary.copy(alpha = 0.42f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectOverlayBlob(variant.seed, bot.name, bot.role) },
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ModelBlobAvatar(
                                variant = variant,
                                modifier = Modifier.size(54.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(bot.name, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                    Surface(shape = CircleShape, color = variant.color.primary.copy(alpha = 0.2f)) {
                                        Text(
                                            ProjectCoordinator.tierLabel(bot.tier),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = variant.color.glow,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(bot.role, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(
                                    "Spawned by ${bot.spawnedBy} • Quota $childCount/$maxChildren • ${variant.shape.label} • ${bot.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            if (bot.tier < 2 && childCount < maxChildren) {
                                Surface(
                                    shape = CircleShape,
                                    color = AuroraCyan.copy(alpha = 0.16f),
                                    modifier = Modifier.clickable {
                                        viewModel.summonChildBot(
                                            projectId = selectedProjectId,
                                            parentBot = bot,
                                            name = summonName.ifBlank { if (bot.tier == 0) "${bot.name}Helper" else "${bot.name}Nano" },
                                            role = summonRole.ifBlank { if (bot.tier == 0) "SubModel Specialist" else "NanoModel" },
                                        )
                                        summonName = ""
                                    },
                                ) {
                                    Text(
                                        text = if (bot.tier == 0) "+Sub" else "+Nano",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AuroraCyan,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.runProjectBot(selectedProjectId, bot, directive) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run ${bot.name}", tint = AuroraEmerald)
                            }
                        }
                    }
                }

                // Summon name/role quick inputs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = summonName,
                        onValueChange = { summonName = it },
                        label = { Text("New Bot Name", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = arenaFieldColors(),
                    )
                    OutlinedTextField(
                        value = summonRole,
                        onValueChange = { summonRole = it },
                        label = { Text("Role", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = arenaFieldColors(),
                    )
                }

                OutlinedTextField(
                    value = directive,
                    onValueChange = { directive = it },
                    label = { Text("Team Directive (optional)", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = arenaFieldColors(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.runFullProjectRound(selectedProjectId, directive) },
                        colors = ButtonDefaults.buttonColors(containerColor = AuroraViolet, contentColor = Color.White),
                        modifier = Modifier.testTag("run_project_round_button"),
                    ) {
                        Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run All Bots")
                    }
                    workspaceDir?.let { dir ->
                        Surface(
                            shape = CircleShape,
                            color = AuroraCyan.copy(alpha = 0.14f),
                            border = BorderStroke(0.8.dp, AuroraCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { viewModel.openProjectIndexGame(dir, activeProj?.name ?: "Project Game") },
                        ) {
                            Text("Play Game", style = MaterialTheme.typography.labelLarge, color = AuroraCyan, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                        }
                    }
                }
            }
        }

        // Shared Team Log (ALL models see every line here!)
        LiquidGlassCard(accentGlow = AuroraEmerald, accentAlpha = 0.2f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Shared Team Log (${logs.size} events • visible to ALL models)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                if (logs.isEmpty()) {
                    Text("No logs yet. Tap Run All Bots or Play a bot turn.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                } else {
                    logs.takeLast(20).forEach { log ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x55121B32))
                                .padding(9.dp),
                        ) {
                            Text(
                                "[${log.kind.uppercase()}] ${log.botName} • ${log.botRole}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = when (log.kind) {
                                    "summon" -> AuroraViolet
                                    "file" -> AuroraEmerald
                                    "system" -> Color(0xFFFCD34D)
                                    else -> AuroraCyan
                                },
                            )
                            Text(log.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrokAndSkydiveSection(
    viewModel: AuroraViewModel,
    grokOn: Boolean,
    skydiveOn: Boolean,
    onOpenChatTab: () -> Unit,
) {
    LiquidGlassCard(accentGlow = Color(0xFFF43F5E), accentAlpha = 0.26f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ModelBlobAvatar(BlobDesignCatalog.defaultVariantForRole("grok", "Grok Bot"), Modifier.size(46.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Grok Bot", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("Razor-sharp, candid, anti-fluff fact-check & roast mode.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Switch(
                    checked = grokOn,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(grokBotEnabled = v) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFF43F5E)),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArenaActionChip("Truth-Check") { viewModel.runGrokAction("Truth-Check"); onOpenChatTab() }
                ArenaActionChip("Rapid Brief") { viewModel.runGrokAction("Rapid Brief"); onOpenChatTab() }
                ArenaActionChip("Roast Screen") { viewModel.runGrokAction("Roast Screen"); onOpenChatTab() }
                ArenaActionChip("Live Pulse") { viewModel.runGrokAction("Live Pulse"); onOpenChatTab() }
            }
        }
    }

    LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.26f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ModelBlobAvatar(BlobDesignCatalog.defaultVariantForRole("skydive", "GPT Skydive"), Modifier.size(46.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("GPT Skydive", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("4-layer deep dive: Overview -> Elements -> Risks -> Action Plan.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Switch(
                    checked = skydiveOn,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(skydiveEnabled = v) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = AuroraCyan),
                )
            }
            Button(
                onClick = { viewModel.runSkydive(); onOpenChatTab() },
                colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = Color(0xFF040914)),
                modifier = Modifier.testTag("run_skydive_button"),
            ) {
                Icon(Icons.Rounded.TravelExplore, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Skydive Current Screen")
            }
        }
    }
}

@Composable
private fun OrchestratorSection(
    viewModel: AuroraViewModel,
    dailyLogs: List<ContextLedgerEntry>,
) {
    val settings by viewModel.settings.collectAsState()
    val rendered = remember(dailyLogs) { RollingContextLedger.render(dailyLogs) }
    val charCount = rendered.length
    val pct = (charCount.toFloat() / RollingContextLedger.MAX_CONTEXT_CHARS).coerceIn(0f, 1f)

    LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.25f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Hub, null, tint = AuroraViolet, modifier = Modifier.size(20.dp))
                Text("Model Orchestration & 503 Failover", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            OutlinedTextField(
                value = settings.visionModel,
                onValueChange = { v -> viewModel.updateSettings { it.copy(visionModel = v) } },
                label = { Text("Vision Model (Circle-to-Search priority)", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = arenaFieldColors(),
            )
            OutlinedTextField(
                value = settings.fallbackModel,
                onValueChange = { v -> viewModel.updateSettings { it.copy(fallbackModel = v) } },
                label = { Text("Fallback / Verifier Model (auto-used on 503)", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = arenaFieldColors(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Infinite Steps (∞)", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                Switch(
                    checked = settings.infiniteSteps,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(infiniteSteps = v) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = AuroraCyan),
                )
            }
            Text("Step Delay Gap: ${settings.stepDelayMs} ms (default 1,000 ms)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Slider(
                value = settings.stepDelayMs.toFloat(),
                onValueChange = { v -> viewModel.updateSettings { it.copy(stepDelayMs = v.toLong()) } },
                valueRange = 0f..5000f,
                colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan),
            )
        }
    }

    LiquidGlassCard(accentGlow = AuroraEmerald, accentAlpha = 0.22f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Daily Context Ledger ($charCount / 5,000 chars)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Surface(
                    shape = CircleShape,
                    color = AuroraError.copy(alpha = 0.16f),
                    modifier = Modifier.clickable { viewModel.resetDailyContext() },
                ) {
                    Text("Reset", style = MaterialTheme.typography.labelSmall, color = AuroraError, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                }
            }
            LinearProgressIndicator(
                progress = { pct },
                color = if (pct > 0.85f) AuroraError else AuroraEmerald,
                trackColor = Color(0x44FFFFFF),
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            )
            Text(
                "Auto-resets every calendar day or once context passes 5,000 characters. ${dailyLogs.size} events tracked today.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
            if (rendered.isNotBlank()) {
                Text(
                    rendered.takeLast(900),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlobLabSection(
    viewModel: AuroraViewModel,
    currentSeed: Long,
) {
    val activeVariant = remember(currentSeed) { BlobDesignCatalog.resolveVariant(currentSeed) }
    var colorQuery by remember { mutableStateOf("") }
    val matchingColors = remember(colorQuery) { BlobDesignCatalog.searchThemes(colorQuery, limit = 36) }

    LiquidGlassCard(accentGlow = activeVariant.color.primary, accentAlpha = 0.34f, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Palette, null, tint = activeVariant.color.glow, modifier = Modifier.size(20.dp))
                Text(
                    "Blob Vault • ${"%,d".format(BlobDesignCatalog.TOTAL_VARIANT_COUNT)}+ Variants",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
            }
            ModelBlobAvatar(variant = activeVariant, modifier = Modifier.size(116.dp))
            Text(
                "${activeVariant.color.name} • ${activeVariant.shape.label} • ${activeVariant.finish.label} • ${activeVariant.halo.label} (${activeVariant.displayCode})",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            Button(
                onClick = {
                    val rv = BlobDesignCatalog.randomVariant()
                    viewModel.updateSettings { it.copy(omniBlobVariantSeed = rv.seed) }
                },
                colors = ButtonDefaults.buttonColors(containerColor = activeVariant.color.primary, contentColor = Color(0xFF040914)),
                modifier = Modifier.testTag("shuffle_blob_variant_button"),
            ) {
                Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Randomize from 125M+ Variants")
            }

            // Shape chooser (8 shapes)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BlobShapeStyle.entries.forEach { sh ->
                    val selected = activeVariant.shape == sh
                    Surface(
                        shape = CircleShape,
                        color = if (selected) activeVariant.color.primary.copy(alpha = 0.25f) else Color(0x7713182A),
                        border = BorderStroke(0.75.dp, if (selected) activeVariant.color.glow else Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.clickable {
                            val next = BlobDesignCatalog.encodeSeed(
                                sh, activeVariant.color.index, activeVariant.finish, activeVariant.halo, activeVariant.eyeAccent, activeVariant.morphSlot,
                            )
                            viewModel.updateSettings { it.copy(omniBlobVariantSeed = next) }
                        },
                    ) {
                        Text(sh.label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
            }

            // Search across all 512 Blob Colors (12 signature + 500 extra)
            OutlinedTextField(
                value = colorQuery,
                onValueChange = { colorQuery = it },
                label = { Text("Search 512 Blob Colors (e.g. Emerald, #250, Nebula)", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = arenaFieldColors(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                matchingColors.forEach { theme ->
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(theme.primary)
                            .clickable {
                                val next = BlobDesignCatalog.encodeSeed(
                                    activeVariant.shape, theme.index, activeVariant.finish, activeVariant.halo, activeVariant.eyeAccent, activeVariant.morphSlot,
                                )
                                viewModel.updateSettings { it.copy(omniBlobVariantSeed = next) }
                            },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChessAndGamesSection(
    context: android.content.Context,
    viewModel: AuroraViewModel,
    chessReport: String?,
    files: List<com.example.workspace.WorkspaceFileInfo>,
) {
    var fenInput by remember { mutableStateOf(ChessPosition.START_FEN) }

    LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.SmartToy, null, tint = AuroraCyan, modifier = Modifier.size(20.dp))
                Text("Chess Engine (Alpha-Beta Depth 3)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            OutlinedTextField(
                value = fenInput,
                onValueChange = { fenInput = it },
                label = { Text("Board FEN", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = arenaFieldColors(),
            )
            Button(
                onClick = { viewModel.analyzeChessFen(fenInput, depth = 3) },
                colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = Color(0xFF040914)),
                modifier = Modifier.testTag("analyze_chess_button"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Analyze Best Move")
            }
            chessReport?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = AuroraEmerald,
                )
            }
        }
    }

    LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.SportsEsports, null, tint = AuroraViolet, modifier = Modifier.size(20.dp))
                    Text("Game Maker & Workspace Files", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                IconButton(onClick = { viewModel.refreshWorkspaceFiles() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh files", tint = AuroraCyan)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArenaActionChip("New Neon Snake") { viewModel.createStarterGame("snake", "Neon Snake") }
                ArenaActionChip("New Star Blaster") { viewModel.createStarterGame("shooter", "Star Blaster") }
                ArenaActionChip("New 2048") { viewModel.createStarterGame("2048", "Aurora 2048") }
            }
            if (files.isEmpty()) {
                Text("No workspace files yet. Tap a game above or ask Omni to build one!", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            } else {
                files.forEach { file ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x66121A30),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.relativePath, style = MaterialTheme.typography.labelMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${file.sizeBytes} bytes${if (file.isHtmlGame) " • Playable Game" else ""}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            if (file.isHtmlGame) {
                                IconButton(onClick = { viewModel.openWorkspaceGame(file.relativePath) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${file.relativePath}", tint = AuroraEmerald)
                                }
                            }
                            IconButton(onClick = { WorkspaceSandbox.shareWorkspaceFile(context, file.relativePath) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share ${file.relativePath}", tint = AuroraCyan)
                            }
                            IconButton(onClick = { viewModel.deleteWorkspaceFile(file.relativePath) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${file.relativePath}", tint = AuroraError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArenaActionChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = Color(0x88141C33),
        border = BorderStroke(0.75.dp, AuroraCyan.copy(alpha = 0.42f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun arenaFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AuroraCyan.copy(alpha = 0.72f),
    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AuroraCyan,
)

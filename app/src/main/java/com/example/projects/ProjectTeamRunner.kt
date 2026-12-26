package com.example.projects

import android.content.Context
import com.example.agent.AgentEventBus
import com.example.agent.AgentTools
import com.example.data.AuroraRepository
import com.example.data.AuroraSettings
import com.example.data.ProjectBotEntity
import com.example.data.ProjectEntity
import com.example.motion.BlobDesignCatalog
import com.example.network.ChatPromptMessage
import com.example.network.OpenAiStreamingClient
import com.example.network.StreamEvent
import com.example.presence.ProactiveNotifier
import com.example.workspace.WorkspaceSandbox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

/**
 * Executes collaborative turns for Multi-Bot Projects (`projectGame`, etc.).
 * - Every bot reads the shared codebase in `filesDir/aurora_workspace/<project.workspaceDir>`
 * - Every bot sees ALL logs from EVERY bot in the project
 * - Bots can read/write shared files, post notes, launch games, and summon NEW sub-model bots!
 */
object ProjectTeamRunner {

    suspend fun createProjectWithDefaultSquad(
        repository: AuroraRepository,
        name: String,
        goal: String,
        useGameStudioDefaults: Boolean = true,
    ): Long = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifBlank { "projectGame" }
        val slug = ProjectCoordinator.projectSlug(cleanName)
        val existing = repository.getProjectBySlug(slug)
        if (existing != null) return@withContext existing.id

        val workspaceDir = ProjectCoordinator.workspaceDirFor(cleanName)
        val projectId = repository.insertProject(
            ProjectEntity(
                slug = slug,
                name = cleanName,
                goal = goal.trim().ifBlank { "Build a polished playable HTML5 game together." },
                workspaceDir = workspaceDir,
            ),
        )
        if (useGameStudioDefaults) {
            for (bp in ProjectCoordinator.defaultProjectGameBots()) {
                val variant = BlobDesignCatalog.defaultVariantForRole(bp.role, bp.name)
                repository.insertProjectBot(
                    ProjectBotEntity(
                        projectId = projectId,
                        name = bp.name,
                        role = bp.role,
                        taskPrompt = bp.taskPrompt,
                        spawnedBy = "User",
                        tier = 0,
                        blobVariantSeed = variant.seed,
                    ),
                )
            }
            repository.appendProjectLog(
                projectId = projectId,
                botName = "System",
                botRole = "Coordinator",
                kind = "system",
                content = "Created $cleanName with 4 bots: Dev, Reviewer, Graphic Designer, and Music Designer sharing `$workspaceDir`.",
            )
        } else {
            repository.appendProjectLog(
                projectId = projectId,
                botName = "System",
                botRole = "Coordinator",
                kind = "system",
                content = "Created $cleanName sharing `$workspaceDir`.",
            )
        }
        projectId
    }

    suspend fun summonSubBot(
        repository: AuroraRepository,
        projectId: Long,
        name: String,
        role: String,
        taskPrompt: String,
        spawnedBy: String,
        modelId: String = "",
        parentTier: Int = 0,
    ): Result<ProjectBotEntity> = withContext(Dispatchers.IO) {
        val existingBots = repository.getProjectBots(projectId)
        val isUserSpawn = spawnedBy.equals("User", ignoreCase = true)
        val newTier = if (isUserSpawn) 0 else (parentTier + 1).coerceAtMost(2)
        if (!isUserSpawn) {
            val childCount = existingBots.count { it.spawnedBy.equals(spawnedBy, ignoreCase = true) }
            val limit = ProjectCoordinator.maxChildrenForTier(parentTier)
            if (!ProjectCoordinator.canSummonChild(parentTier, childCount)) {
                val msg = when (parentTier) {
                    0 -> "$spawnedBy already summoned $limit/5 SubModels (max reached)."
                    1 -> "$spawnedBy is a SubModel and already summoned its $limit/1 NanoModel."
                    else -> "$spawnedBy is a NanoModel and cannot summon further models."
                }
                repository.appendProjectLog(projectId, spawnedBy, "Summoner", "system", "Summon limit reached: $msg")
                return@withContext Result.failure(IllegalStateException(msg))
            }
        }
        val cleanName = name.trim().ifBlank {
            when (newTier) {
                1 -> "SubBot"
                2 -> "NanoBot"
                else -> "Model"
            }
        }.take(36)
        val cleanRole = role.trim().ifBlank { ProjectCoordinator.tierLabel(newTier) }.take(48)
        val variant = BlobDesignCatalog.randomVariant(System.nanoTime() + (cleanName + cleanRole).hashCode().toLong())
        val bot = ProjectBotEntity(
            projectId = projectId,
            name = cleanName,
            role = cleanRole,
            taskPrompt = taskPrompt.trim().ifBlank { "Assist the team on the shared codebase." }.take(600),
            modelId = modelId.trim(),
            spawnedBy = spawnedBy.trim().ifBlank { "User" },
            tier = newTier,
            blobVariantSeed = variant.seed,
            status = "idle",
        )
        val id = repository.insertProjectBot(bot)
        repository.appendProjectLog(
            projectId = projectId,
            botName = spawnedBy,
            botRole = "Summoner",
            kind = "summon",
            content = "Summoned ${ProjectCoordinator.tierLabel(newTier)} **${bot.name}** (${bot.role}, Blob ${variant.displayCode}) — ${bot.taskPrompt.take(150)}",
        )
        Result.success(bot.copy(id = id))
    }

    suspend fun runSingleBotTurn(
        context: Context,
        repository: AuroraRepository,
        client: OpenAiStreamingClient,
        settings: AuroraSettings,
        projectId: Long,
        bot: ProjectBotEntity,
        userDirective: String = "",
    ): String = withContext(Dispatchers.IO) {
        val project = repository.getProjectById(projectId) ?: return@withContext "Project not found."
        repository.setProjectBotStatus(bot.id, "working")
        try {
            val allBots = repository.getProjectBots(projectId)
            val logs = repository.getProjectLogs(projectId)
            val codebaseFiles = WorkspaceSandbox.listFiles(context, project.workspaceDir).map { it.relativePath }

            val sysPrompt = ProjectCoordinator.buildSharedTeamPrompt(
                project = project,
                currentBot = bot,
                allBots = allBots,
                codebaseFiles = codebaseFiles,
                sharedLogs = logs,
                userDirective = userDirective,
            )
            val routedSettings = if (bot.modelId.isNotBlank()) settings.copy(model = bot.modelId) else settings
            val history = mutableListOf(
                ChatPromptMessage("system", sysPrompt),
                ChatPromptMessage(
                    "user",
                    userDirective.ifBlank {
                        "It's your turn as ${bot.name} (${bot.role}). Check the shared codebase and all teammate logs, do one concrete step toward the goal, and post your handoff."
                    },
                ),
            )

            var finalReply = ""
            repeat(4) {
                val outBuf = StringBuilder()
                var errTxt: String? = null
                client.streamChat(routedSettings, history).collect { ev ->
                    when (ev) {
                        is StreamEvent.ContentDelta -> outBuf.append(ev.text)
                        is StreamEvent.Completed -> if (outBuf.isEmpty()) outBuf.append(ev.fullContent)
                        is StreamEvent.Error -> errTxt = ev.message
                        else -> Unit
                    }
                }
                if (errTxt != null) {
                    repository.setProjectBotStatus(bot.id, "error")
                    repository.appendProjectLog(projectId, bot.name, bot.role, "system", "Error: $errTxt")
                    return@withContext "Error: $errTxt"
                }

                finalReply = outBuf.toString().trim()
                val calls = AgentTools.parseAllToolCalls(finalReply)
                if (calls.isEmpty()) {
                    val clean = AgentTools.stripThinkingBlocks(finalReply).trim().ifBlank { "Turn completed." }
                    repository.appendProjectLog(projectId, bot.name, bot.role, "chat", clean)
                    repository.setProjectBotStatus(bot.id, "done")
                    return@withContext clean
                }

                val feedback = StringBuilder()
                for (tc in calls) {
                    val res = when (tc.tool) {
                        "project_read_file" -> {
                            val rel = normalizeProjectPath(project.workspaceDir, tc.args.optString("path", "index.html"))
                            WorkspaceSandbox.readFile(context, rel).getOrElse { "Read error: ${it.message}" }.take(4500)
                        }
                        "project_write_file" -> {
                            val rel = normalizeProjectPath(project.workspaceDir, tc.args.optString("path", "index.html"))
                            val content = tc.args.optString("content", "")
                            WorkspaceSandbox.writeFile(context, rel, content).fold(
                                onSuccess = { f ->
                                    repository.appendProjectLog(
                                        projectId, bot.name, bot.role, "file",
                                        "Updated `$rel` (${f.length()} bytes).",
                                    )
                                    "Wrote `$rel` (${f.length()} bytes)."
                                },
                                onFailure = { "Write error: ${it.message}" },
                            )
                        }
                        "project_log" -> {
                            val msg = tc.args.optString("message", "")
                            if (msg.isNotBlank()) {
                                repository.appendProjectLog(projectId, bot.name, bot.role, "chat", msg)
                                "Posted note to shared team log."
                            } else "Empty message ignored."
                        }
                        "summon_bot" -> {
                            val newName = tc.args.optString("name", "Helper")
                            val newRole = tc.args.optString("role", "Specialist")
                            val newTask = tc.args.optString("taskPrompt", "Support the project.")
                            val newModel = tc.args.optString("modelId", "")
                            summonSubBot(
                                repository = repository,
                                projectId = projectId,
                                name = newName,
                                role = newRole,
                                taskPrompt = newTask,
                                spawnedBy = bot.name,
                                modelId = newModel,
                                parentTier = bot.tier,
                            ).fold(
                                onSuccess = { created ->
                                    "Summoned ${ProjectCoordinator.tierLabel(created.tier)} '${created.name}' (${created.role}) into ${project.name}!"
                                },
                                onFailure = { err -> "Cannot summon: ${err.message}" },
                            )
                        }
                        "project_play_game" -> {
                            val rel = normalizeProjectPath(project.workspaceDir, tc.args.optString("path", "index.html"))
                            val title = tc.args.optString("title", project.name)
                            val html = WorkspaceSandbox.readFile(context, rel).getOrNull()
                            if (html != null) {
                                AgentEventBus.openGamePlayer(title, html)
                                ProactiveNotifier.notifyTaskComplete(
                                    context, settings, "Project Ready: $title", "Launched from $rel!", forceNotify = true,
                                )
                                "Launched `$rel` in Aurora Game Player and notified user!"
                            } else "File `$rel` not found yet."
                        }
                        else -> "Unknown project tool: ${tc.tool}"
                    }
                    feedback.appendLine("${tc.tool} -> $res")
                }
                history += ChatPromptMessage("assistant", finalReply)
                history += ChatPromptMessage("user", feedback.toString().trim())
            }
            repository.appendProjectLog(
                projectId, bot.name, bot.role, "chat",
                AgentTools.stripThinkingBlocks(finalReply).take(1200).ifBlank { "Completed tool actions." },
            )
            repository.setProjectBotStatus(bot.id, "done")
            finalReply
        } catch (t: Throwable) {
            repository.setProjectBotStatus(bot.id, "error")
            repository.appendProjectLog(projectId, bot.name, bot.role, "system", "Failed: ${t.message}")
            "Failed: ${t.message}"
        }
    }

    /** Runs one collaborative round where every bot in the project takes a turn seeing ALL shared logs & codebase. */
    suspend fun runFullTeamRound(
        context: Context,
        repository: AuroraRepository,
        client: OpenAiStreamingClient,
        settings: AuroraSettings,
        projectId: Long,
        userDirective: String = "",
    ): String = withContext(Dispatchers.IO) {
        val project = repository.getProjectById(projectId) ?: return@withContext "Project not found."
        if (userDirective.isNotBlank()) {
            repository.appendProjectLog(projectId, "User", "Director", "chat", userDirective)
        }
        val initialBots = repository.getProjectBots(projectId)
        val outputs = mutableListOf<String>()
        for (bot in initialBots) {
            AgentEventBus.statusText.value = "${project.name}: ${bot.name} (${bot.role})..."
            val out = runSingleBotTurn(context, repository, client, settings, projectId, bot, userDirective)
            outputs += "${bot.name}: ${out.take(140)}"
        }
        // Run any newly summoned sub-models once in the same round!
        val afterBots = repository.getProjectBots(projectId)
        val initialIds = initialBots.map { it.id }.toSet()
        val summoned = afterBots.filter { it.id !in initialIds }
        for (sub in summoned) {
            AgentEventBus.statusText.value = "${project.name}: Sub-model ${sub.name}..."
            val out = runSingleBotTurn(context, repository, client, settings, projectId, sub, userDirective)
            outputs += "${sub.name} (summoned): ${out.take(140)}"
        }
        ProactiveNotifier.notifyTaskComplete(
            context = context,
            settings = settings,
            title = "${project.name} Round Complete",
            summary = "${afterBots.size} bots collaborated on the shared codebase.",
            forceNotify = true,
        )
        outputs.joinToString("\n")
    }

    private fun normalizeProjectPath(workspaceDir: String, rawPath: String): String {
        val clean = rawPath.trim().replace('\\', '/').trimStart('/')
        return if (clean.startsWith(workspaceDir)) clean else "$workspaceDir/$clean"
    }
}

package com.example.projects

import com.example.data.ProjectBotEntity
import com.example.data.ProjectEntity
import com.example.data.ProjectLogEntity

data class BotBlueprint(
    val name: String,
    val role: String,
    val taskPrompt: String,
)

/**
 * Pure JVM-testable coordinator for Multi-Bot Collaborative Projects
 * (e.g. `projectGame` with Dev, Reviewer, Graphic Designer, Music Designer + dynamically summoned sub-models).
 *
 * Every bot in a project:
 * - Has its own focused role & task prompt
 * - Shares the exact same codebase directory inside `filesDir/aurora_workspace/<workspaceDir>`
 * - Sees ALL logs produced by EVERY teammate in the project
 * - Can message teammates, edit shared files, and summon additional specialized sub-models
 */
object ProjectCoordinator {

    const val MAX_SUBMODELS_PER_MAIN = 5
    const val MAX_NANOMODELS_PER_SUB = 1
    const val MAX_CHILDREN_PER_NANO = 0

    fun maxChildrenForTier(tier: Int): Int = when (tier) {
        0 -> MAX_SUBMODELS_PER_MAIN
        1 -> MAX_NANOMODELS_PER_SUB
        else -> MAX_CHILDREN_PER_NANO
    }

    fun tierLabel(tier: Int): String = when (tier) {
        0 -> "Main Model"
        1 -> "SubModel"
        else -> "NanoModel"
    }

    fun canSummonChild(parentTier: Int, existingChildrenCount: Int): Boolean =
        existingChildrenCount < maxChildrenForTier(parentTier)

    fun projectSlug(name: String): String =
        name.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "project" }

    fun workspaceDirFor(name: String): String = "projects/${projectSlug(name)}"

    /** Default 4-bot game studio squad for `projectGame` (and reusable template). */
    fun defaultProjectGameBots(): List<BotBlueprint> = listOf(
        BotBlueprint(
            name = "Dev",
            role = "Lead Game Developer",
            taskPrompt = "Architect and write the playable HTML5 game codebase (`index.html`, JS logic, physics, controls, score loop). Coordinate graphics and audio hooks with Graphic Designer and Music Designer, and respond to Reviewer feedback.",
        ),
        BotBlueprint(
            name = "Reviewer",
            role = "Code & Gameplay Reviewer",
            taskPrompt = "Inspect the shared codebase for bugs, edge cases, unbalanced braces, sluggish UX, and touch-control issues. Post crisp review notes and concrete fix requests to Dev, Graphic Designer, and Music Designer.",
        ),
        BotBlueprint(
            name = "Graphic Designer",
            role = "Visual & UI Designer",
            taskPrompt = "Design the color palette, neon shaders/gradients, sprite/particle drawing functions, HUD layout, and responsive mobile controls inside the shared codebase (`styles.css` or `art.js` / `index.html`).",
        ),
        BotBlueprint(
            name = "Music Designer",
            role = "Audio & SFX Designer",
            taskPrompt = "Create procedural Web Audio API sound effects, synth melodies, beat loops, hit/score chimes, and mute toggles (`audio.js` or inline helper) with zero external audio downloads.",
        ),
    )

    fun renderSharedLogs(logs: List<ProjectLogEntity>, maxChars: Int = 5500): String {
        if (logs.isEmpty()) return "(No team logs yet — you are starting this round.)"
        val body = logs.joinToString("\n") { log ->
            val tag = when (log.kind.lowercase()) {
                "file" -> "FILE"
                "summon" -> "SUMMON"
                "system" -> "SYS"
                else -> "MSG"
            }
            "[$tag • ${log.botName} (${log.botRole})] ${log.content.replace(Regex("\\s+"), " ").trim()}"
        }
        return if (body.length > maxChars) "...\n" + body.takeLast(maxChars) else body
    }

    /**
     * Builds the shared system prompt for a specific bot turn inside a project.
     * Guarantees every model in the project sees:
     * 1. All teammates & their roles
     * 2. The shared codebase file tree
     * 3. The FULL shared team log (capped cleanly to avoid overflow)
     */
    fun buildSharedTeamPrompt(
        project: ProjectEntity,
        currentBot: ProjectBotEntity,
        allBots: List<ProjectBotEntity>,
        codebaseFiles: List<String>,
        sharedLogs: List<ProjectLogEntity>,
        userDirective: String = "",
    ): String = buildString {
        appendLine("You are **${currentBot.name}** (${currentBot.role} • ${tierLabel(currentBot.tier)}) collaborating inside multi-bot project **${project.name}**.")
        appendLine("Project Goal: ${project.goal}")
        appendLine("Shared Codebase Directory: `${project.workspaceDir}`")
        appendLine("Your Specific Task: ${currentBot.taskPrompt}")
        val usedChildren = allBots.count { it.spawnedBy.equals(currentBot.name, ignoreCase = true) }
        val maxChildren = maxChildrenForTier(currentBot.tier)
        appendLine("Summon Quota: $usedChildren / $maxChildren (${if (currentBot.tier == 0) "SubModels" else if (currentBot.tier == 1) "NanoModel" else "leaf — cannot summon"})")
        appendLine()
        appendLine("TEAM ROSTER (${allBots.size} bots — each has a unique Blob design, talk to them directly by name):")
        allBots.forEach { b ->
            val marker = if (b.id == currentBot.id) " (YOU)" else ""
            appendLine("- ${b.name}$marker [${tierLabel(b.tier)}] — ${b.role} [status=${b.status}, spawnedBy=${b.spawnedBy}]")
        }
        appendLine()
        appendLine("SHARED CODEBASE FILES (${codebaseFiles.size}):")
        if (codebaseFiles.isEmpty()) {
            appendLine("- (empty — create `${project.workspaceDir}/index.html` or module files)")
        } else {
            codebaseFiles.take(30).forEach { appendLine("- $it") }
        }
        appendLine()
        appendLine("=== SHARED TEAM LOG (visible to ALL models in ${project.name}) ===")
        appendLine(renderSharedLogs(sharedLogs))
        appendLine("=== END SHARED TEAM LOG ===")
        appendLine()
        if (userDirective.isNotBlank()) {
            appendLine("USER DIRECTIVE: $userDirective")
            appendLine()
        }
        appendLine("TEAM TOOLS (emit ```tool JSON blocks to act on the shared codebase or summon teammates):")
        appendLine("- project_read_file {path} — read any file in the shared codebase (relative to `${project.workspaceDir}`)")
        appendLine("- project_write_file {path, content} — create/update a file in `${project.workspaceDir}` (all bots see it!)")
        appendLine("- project_log {message} — post a note to the shared team log so every model sees it")
        appendLine("- summon_bot {name, role, taskPrompt, modelId?} — summon a NEW specialized sub-model bot into this project (e.g. QA Tester, Physics Tuner, Level Designer)!")
        appendLine("- project_play_game {path?, title?} — launch `${project.workspaceDir}/index.html` live in Aurora Game Player & notify the user")
        appendLine()
        appendLine("COLLABORATION RULES:")
        appendLine("1. Read what teammates already logged above and build directly on their work.")
        appendLine("2. If you need an extra specialist (e.g., Shader Artist, Balance Designer, Bug Hunter), call `summon_bot`!")
        appendLine("3. Always leave a concise handoff message in your final reply (it is automatically posted to the shared team log for ALL models to see).")
    }
}

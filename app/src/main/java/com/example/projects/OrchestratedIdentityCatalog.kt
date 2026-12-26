package com.example.projects

import com.example.motion.BlobDesignCatalog
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Unique, randomized persona & job identity assigned to every orchestrated model.
 * Any model's Blob can be clicked to wear/display live over other apps!
 */
data class OrchestratedModelIdentity(
    val id: String,
    val roleKey: String, // "primary", "grok", "skydive", "vision", "fallback", "coder", "chess", or custom
    val name: String,
    val jobTitle: String,
    val mission: String,
    val trait: String,
    val blobSeed: Long,
    val handleTag: String,
)

object OrchestratedIdentityCatalog {

    private val firstNames = listOf(
        "Kael", "Lyra", "Zephyr", "Nova", "Orion", "Vesper", "Nyx", "Soren",
        "Mira", "Axon", "Echo", "Aero", "Quanta", "Helix", "Sol", "Riven",
        "Vega", "Juno", "Talon", "Cyra", "Pulse", "Drift", "Halo", "Atlas",
        "Rune", "Zora", "Kairos", "Nera", "Lumen", "Flux", "Arc", "Sage",
        "Kora", "Onyx", "Skye", "Theo", "Iris", "Dex", "Aria", "Lux",
        "Milo", "Taro", "Wren", "Ezra", "Cleo", "Neo", "Vale", "Sable",
    )

    private val traits = listOf(
        "Razor-Focused", "Calm & Exact", "Witty & Direct", "Hyper-Observant",
        "Methodical", "Playful Tactician", "Relentless", "Poetic Precision",
        "Zero-Fluff", "Creative Spark", "Speed Demon", "Grandmaster Mind",
        "Deep Diver", "Systems Thinker", "Fearless Debugger", "Stealth Navigator",
    )

    private val roleBlueprints = listOf(
        Triple("primary", "Lead Orchestrator", "Routes every task, manages memory, and coordinates all specialists."),
        Triple("grok", "Truth-Check & Rapid Brief", "Fact-checks bold claims, slices through fluff, and delivers sharp verdicts."),
        Triple("skydive", "4-Layer Deep Analyst", "Runs Overview → Elements → Risks → Action Plan on any screen or topic."),
        Triple("vision", "Screen & Circle-to-Search Scout", "Reads screenshots, visual clues, UI layouts, and circled objects."),
        Triple("fallback", "503 Resilience & Verifier", "Catches outages seamlessly and double-checks critical answers."),
        Triple("coder", "Code & Game Architect", "Writes clean HTML5 games, files, and sandboxed apps inside Aurora."),
        Triple("chess", "Grandmaster Chess Tactician", "Calculates Alpha-Beta lines and executes exact board taps."),
    )

    /** Builds a deterministic initial squad where every orchestrated model has a unique name, job, identity, and blob. */
    fun createDefaultRoster(seedSalt: Long = 104729L): List<OrchestratedModelIdentity> {
        val usedNames = mutableSetOf<String>()
        return roleBlueprints.mapIndexed { idx, (roleKey, job, mission) ->
            val mix = abs((seedSalt * 31L + idx * 9973L + roleKey.hashCode().toLong()))
            val name = if (roleKey == "primary") "Omni" else pickUniqueName(mix, usedNames)
            usedNames += name
            val trait = traits[(mix / 7).toInt().mod(traits.size)]
            val blob = BlobDesignCatalog.randomVariant(seedSalt + idx * 48271L + roleKey.hashCode())
            OrchestratedModelIdentity(
                id = "orch_$roleKey",
                roleKey = roleKey,
                name = name,
                jobTitle = job,
                mission = mission,
                trait = trait,
                blobSeed = blob.seed,
                handleTag = "@${name.lowercase()}",
            )
        }
    }

    /** Generates a fresh randomized name, trait, and 125M+ Blob design for a model slot. */
    fun randomizeIdentity(
        existing: OrchestratedModelIdentity,
        salt: Long = System.nanoTime(),
    ): OrchestratedModelIdentity {
        val mix = abs(salt * 6364136223846793005L + 1442695040888963407L)
        val newName = firstNames[(mix % firstNames.size).toInt()]
        val newTrait = traits[((mix / 13) % traits.size).toInt()]
        val newBlob = BlobDesignCatalog.randomVariant(salt xor existing.id.hashCode().toLong())
        return existing.copy(
            name = newName,
            trait = newTrait,
            blobSeed = newBlob.seed,
            handleTag = "@${newName.lowercase()}",
        )
    }

    /** Creates a brand-new custom orchestrated specialist with its own randomized identity & job. */
    fun createCustomIdentity(
        jobTitle: String,
        mission: String,
        salt: Long = System.nanoTime(),
    ): OrchestratedModelIdentity {
        val mix = abs(salt * 2862933555777941757L + 3037000493L)
        val name = firstNames[(mix % firstNames.size).toInt()]
        val trait = traits[((mix / 11) % traits.size).toInt()]
        val blob = BlobDesignCatalog.randomVariant(salt)
        val id = "orch_custom_${abs(mix % 9_999_999L)}"
        return OrchestratedModelIdentity(
            id = id,
            roleKey = "custom",
            name = name,
            jobTitle = jobTitle.trim().ifBlank { "Specialist" },
            mission = mission.trim().ifBlank { "Handles specialized orchestrated subtasks." },
            trait = trait,
            blobSeed = blob.seed,
            handleTag = "@${name.lowercase()}",
        )
    }

    private fun pickUniqueName(seed: Long, used: Set<String>): String {
        val start = (abs(seed) % firstNames.size).toInt()
        for (i in firstNames.indices) {
            val cand = firstNames[(start + i) % firstNames.size]
            if (cand !in used && cand != "Omni") return cand
        }
        return "Unit${start + 1}"
    }

    fun toJson(roster: List<OrchestratedModelIdentity>): String {
        val arr = JSONArray()
        for (m in roster) {
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("roleKey", m.roleKey)
                    .put("name", m.name)
                    .put("jobTitle", m.jobTitle)
                    .put("mission", m.mission)
                    .put("trait", m.trait)
                    .put("blobSeed", m.blobSeed)
                    .put("handleTag", m.handleTag),
            )
        }
        return arr.toString()
    }

    fun fromJson(raw: String): List<OrchestratedModelIdentity> {
        if (raw.isBlank()) return createDefaultRoster()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<OrchestratedModelIdentity>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").ifBlank { "Nova" }
                out += OrchestratedModelIdentity(
                    id = o.optString("id", "orch_$i"),
                    roleKey = o.optString("roleKey", "custom"),
                    name = name,
                    jobTitle = o.optString("jobTitle", "Specialist"),
                    mission = o.optString("mission", ""),
                    trait = o.optString("trait", "Calm & Exact"),
                    blobSeed = o.optLong("blobSeed", 0L),
                    handleTag = o.optString("handleTag", "@${name.lowercase()}"),
                )
            }
            if (out.isEmpty()) createDefaultRoster() else out
        }.getOrElse { createDefaultRoster() }
    }
}

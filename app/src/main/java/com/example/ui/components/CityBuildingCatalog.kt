package com.example.ui.components

import kotlin.math.abs

data class InteractableBuilding(
    val id: String,
    val number: Int,
    val name: String,
    val district: String,
    val category: String,
    val floors: Int,
    val status: String,
    val description: String,
    val actionLabel: String,
    val actionType: String, // "canvas" | "code" | "ask" | "drama" | "jail" | "whatsapp" | "chess" | "game" | "city_shuffle" | "lab"
    val xFrac: Float,
    val yFrac: Float,
    val tintHex: String,
)

/**
 * **120 Unique Interactable Buildings** placed across the Zoomable Aurora Megacity!
 * Every single building can be tapped on the map OR in the searchable directory to trigger live actions.
 */
object CityBuildingCatalog {

    private val coreLandmarks = listOf(
        Triple("Aurora Command Spire", "Aurora Lab", "lab"),
        Triple("City Jail Block A", "City Jail", "jail"),
        Triple("City Jail Watchtower", "City Jail", "jail"),
        Triple("Drama Tribunal Court", "Drama Court", "drama"),
        Triple("WhatsApp Relay Tower", "Data Harbor", "whatsapp"),
        Triple("Quantum Code Foundry", "Code Foundry", "code"),
        Triple("Holographic Sketch Atrium", "Aurora Lab", "canvas"),
        Triple("Grandmaster Chess Pavilion", "Arcade Plaza", "chess"),
        Triple("Arcade HTML5 Dome", "Arcade Plaza", "game"),
        Triple("Calm Matcha Cafe", "Calm Cafe", "lab"),
        Triple("1.2M Sky Observatory", "Observatory", "city_shuffle"),
        Triple("News Drama Broadcast Spire", "News Tower", "drama"),
    )

    private val districtTemplates = listOf(
        Triple("Aurora Lab", "#2DD4FF", "lab"),
        Triple("City Jail", "#FF5A79", "jail"),
        Triple("Drama Court", "#F472B6", "drama"),
        Triple("Code Foundry", "#8B7BFF", "code"),
        Triple("Calm Cafe", "#10E59D", "canvas"),
        Triple("Skytrain Hub", "#38BDF8", "city_shuffle"),
        Triple("Arcade Plaza", "#FFB547", "game"),
        Triple("News Tower", "#A78BFA", "drama"),
        Triple("Reboot Bay", "#34D399", "lab"),
        Triple("Data Harbor", "#60A5FA", "whatsapp"),
        Triple("Glass Garden", "#6EE7B7", "canvas"),
        Triple("Observatory", "#C4B5FD", "chess"),
    )

    private val prefixes = listOf(
        "Apex", "Nova", "Pulse", "Cryo", "Ion", "Solar", "Zenith", "Helix", "Vertex", "Echo",
        "Prism", "Orbit", "Quantum", "Aether", "Cobalt", "Velvet", "Vanguard", "Horizon", "Nimbus", "Vector",
    )

    private val suffixes = listOf(
        "Tower", "Annex", "Vault", "Hub", "Studio", "Wing", "Node", "Plaza", "Deck", "Lab",
    )

    private val descriptions = listOf(
        "Houses autonomous sub-models running parallel jobs.",
        "Monitored 24/7 by Aurora Lab orchestration.",
        "Linked directly to the city skytrain ring.",
        "Contains liquid-glass workspaces and telemetry displays.",
        "Active checkpoint for model drama and collaboration.",
        "Provides instant access to sandbox tools and assets.",
    )

    /** **120 distinct, interactable buildings** spanning all 12 districts. */
    val allBuildings: List<InteractableBuilding> by lazy {
        val list = mutableListOf<InteractableBuilding>()
        // 12 hero landmarks
        coreLandmarks.forEachIndexed { idx, (name, district, action) ->
            val dt = districtTemplates[idx % districtTemplates.size]
            val col = idx % 12
            val row = idx / 12
            list += InteractableBuilding(
                id = "bld_${idx + 1}",
                number = idx + 1,
                name = name,
                district = district,
                category = "Landmark",
                floors = 48 + (idx * 7) % 60,
                status = if (action == "jail") "Lockdown Active" else "Online",
                description = descriptions[idx % descriptions.size],
                actionLabel = actionLabelFor(action),
                actionType = action,
                xFrac = 0.09f + (col / 11f) * 0.82f,
                yFrac = 0.14f + (row * 0.08f),
                tintHex = dt.second,
            )
        }
        // 108 procedural interactable district buildings (total = 120!)
        for (i in 12 until 120) {
            val dt = districtTemplates[i % districtTemplates.size]
            val p = prefixes[(i * 3) % prefixes.size]
            val s = suffixes[(i * 5) % suffixes.size]
            val gridIdx = i - 12
            val col = gridIdx % 12
            val row = gridIdx / 12
            val jitterX = ((abs(i * 37) % 9) - 4) * 0.004f
            val jitterY = ((abs(i * 53) % 9) - 4) * 0.004f
            val act = dt.third
            list += InteractableBuilding(
                id = "bld_${i + 1}",
                number = i + 1,
                name = "$p ${dt.first.substringBefore(' ')} $s",
                district = dt.first,
                category = when (i % 4) {
                    0 -> "Research"
                    1 -> "Operations"
                    2 -> "Civic"
                    else -> "Creative"
                },
                floors = 6 + ((i * 11) % 72),
                status = if (i % 17 == 0) "Busy" else if (act == "jail") "Security" else "Active",
                description = descriptions[i % descriptions.size],
                actionLabel = actionLabelFor(act),
                actionType = act,
                xFrac = (0.09f + (col / 11f) * 0.82f + jitterX).coerceIn(0.06f, 0.94f),
                yFrac = (0.20f + (row / 9f) * 0.70f + jitterY).coerceIn(0.10f, 0.92f),
                tintHex = dt.second,
            )
        }
        list
    }

    val totalBuildingCount: Int get() = allBuildings.size

    fun search(query: String, districtFilter: String? = null, limit: Int = 40): List<InteractableBuilding> {
        val q = query.trim().lowercase()
        val d = districtFilter?.trim()?.lowercase().orEmpty()
        return allBuildings.filter { b ->
            val okD = d.isEmpty() || d == "all" || b.district.lowercase().contains(d)
            val okQ = q.isEmpty() || b.name.lowercase().contains(q) || b.district.lowercase().contains(q) || b.category.lowercase().contains(q)
            okD && okQ
        }.take(limit)
    }

    private fun actionLabelFor(actionType: String): String = when (actionType) {
        "canvas" -> "Open Draw Canvas"
        "code" -> "Open Code Console"
        "drama" -> "Trigger Drama"
        "jail" -> "Inspect City Jail"
        "whatsapp" -> "Open WhatsApp Tool"
        "chess" -> "Analyze Chess"
        "game" -> "Launch Game"
        "city_shuffle" -> "Shift City Skyline"
        else -> "Visit Building"
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.agent.AgentEventBus
import com.example.agent.BlobCodeExecPayload
import com.example.agent.BlobMorphHelpers
import com.example.data.ProjectBotEntity
import com.example.motion.BlobDesignCatalog
import com.example.motion.ModelBlobAvatar
import com.example.navigation.MegaNavToolRegistry
import com.example.navigation.NavigationToolkitsCatalog
import com.example.projects.OrchestratedModelIdentity
import com.example.projects.PersonaDramaCatalog
import com.example.ui.components.CityBuildingCatalog
import com.example.ui.components.ZoomableAuroraCityView
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AuroraViewModel

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color(0xFF0A0F1A),
    unfocusedContainerColor = Color(0xFF0A0F1A),
    focusedBorderColor = AuroraCyan,
    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
)

/**
 * **Zoomable 1.2M+ Megacity Tab**:
 * - Procedural city skyline (`1,200,000+` combinations)
 * - **City Jail** with exact crime labels & live **60:00 sentence timer**
 * - Live Drama & Arguments feed (Super Angry models disturb coworkers 80% of the time!)
 * - **120 Interactable Buildings** directory with 1-tap actions
 */
@Composable
fun MegacitySection(
    viewModel: AuroraViewModel,
    bots: List<ProjectBotEntity>,
    onOpenChatTab: () -> Unit,
) {
    val citySeed by viewModel.citySeed.collectAsState()
    val jailed by viewModel.jailedRecords.collectAsState()
    val drama by viewModel.dramaEvents.collectAsState()
    var bldQuery by remember { mutableStateOf("") }
    val matchedBuildings = remember(bldQuery) {
        CityBuildingCatalog.search(bldQuery, limit = 18)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ZoomableAuroraCityView(
            citySeed = citySeed,
            bots = bots,
            jailedRecords = jailed,
            dramaEvents = drama,
            onShuffleCity = { viewModel.shuffleCitySeed() },
            onTriggerDramaRound = { viewModel.triggerDramaRound() },
            onPardonBlob = { id -> viewModel.pardonJailedBlob(id) },
            onWearBlobSeed = { seed, name, job -> viewModel.selectOverlayBlob(seed, name, job) },
        )

        LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.22f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Apartment, null, tint = AuroraCyan, modifier = Modifier.size(18.dp))
                    Text(
                        "Interactable Buildings (${CityBuildingCatalog.totalBuildingCount} total)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                    )
                }
                OutlinedTextField(
                    value = bldQuery,
                    onValueChange = { bldQuery = it },
                    placeholder = { Text("Search 120 buildings (Jail, Foundry, Cafe...)", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                matchedBuildings.forEach { b ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A101D))
                            .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .clickable {
                                when (b.actionType) {
                                    "canvas" -> {
                                        AgentEventBus.showDrawCanvas(BlobMorphHelpers.starterCanvasPayload())
                                        onOpenChatTab()
                                    }
                                    "code" -> {
                                        AgentEventBus.showCodeExec(
                                            BlobCodeExecPayload(
                                                title = b.name,
                                                language = "javascript",
                                                code = "console.log('Inside ${b.name}');\nreturn ${b.floors} * 10;",
                                                output = "Tap Play to run",
                                            ),
                                        )
                                        onOpenChatTab()
                                    }
                                    "drama" -> viewModel.triggerDramaRound()
                                    "city_shuffle" -> viewModel.shuffleCitySeed()
                                    "whatsapp" -> viewModel.runWhatsAppQuickAction("unread", "", "", "")
                                    "chess" -> viewModel.analyzeChessFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
                                    "game" -> viewModel.createStarterGame("snake", "${b.name} Arcade")
                                    else -> viewModel.triggerDramaRound()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("#${b.number} ${b.name}", style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${b.district} • ${b.floors}F • ${b.status}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Text(b.actionLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = AuroraCyan)
                    }
                }
            }
        }
    }
}

/**
 * **Models & Identities Tab**:
 * Every orchestrated model has its own **name, job, mission, random personality (108+!),
 * randomized identity shuffle**, and **click any blob to display it over apps**!
 */
@Composable
fun ModelRosterSection(viewModel: AuroraViewModel) {
    val roster by viewModel.orchestratedRoster.collectAsState()
    val activeSeed by AgentEventBus.activeOverlayBlobSeed.collectAsState()
    val activeCustom by AgentEventBus.activeOverlayBlobCustom.collectAsState()
    var newJob by remember { mutableStateOf("") }
    var newMission by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.24f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Orchestrated Model Roster", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                        Text("Tap ANY blob to wear it live over apps • ${PersonaDramaCatalog.personalities.size} personalities", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    OutlinedButton(
                        onClick = { viewModel.resetOverlayBlobToClassic() },
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.2f)),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Classic", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }

                roster.forEach { m: OrchestratedModelIdentity ->
                    val variant = remember(m.blobSeed) { BlobDesignCatalog.resolveVariant(m.blobSeed) }
                    val persona = remember(m.blobSeed) { PersonaDramaCatalog.personalityForSeed(m.blobSeed) }
                    val isWorn = activeCustom && activeSeed == m.blobSeed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF0A0F1B))
                            .border(
                                if (isWorn) 1.3.dp else 0.75.dp,
                                if (isWorn) AuroraEmerald else Color.White.copy(alpha = 0.10f),
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { viewModel.selectOverlayBlob(m.blobSeed, m.name, m.jobTitle) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ModelBlobAvatar(variant = variant, modifier = Modifier.size(48.dp), showEyes = true)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(m.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                                if (isWorn) {
                                    Text("OVER APPS", style = MaterialTheme.typography.labelSmall, color = AuroraEmerald)
                                }
                            }
                            Text("${m.jobTitle} • ${m.handleTag}", style = MaterialTheme.typography.labelSmall, color = AuroraCyan)
                            Text("${persona.title} (${persona.temperament.label})", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDA4AF))
                            Text(m.mission, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { viewModel.randomizeModelIdentity(m.id) }) {
                            Icon(Icons.Rounded.Shuffle, "Randomize identity", tint = AuroraViolet)
                        }
                    }
                }
            }
        }

        // Add New Specialist Model Identity
        LiquidGlassCard(accentGlow = AuroraViolet, accentAlpha = 0.18f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add Specialist Blob", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                OutlinedTextField(
                    value = newJob,
                    onValueChange = { newJob = it },
                    placeholder = { Text("Job title (e.g. Security Auditor)", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                OutlinedTextField(
                    value = newMission,
                    onValueChange = { newMission = it },
                    placeholder = { Text("Mission / responsibility", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                Button(
                    onClick = {
                        viewModel.addCustomOrchestratedModel(newJob, newMission)
                        newJob = ""; newMission = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = Color(0xFF04070D)),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Randomized Identity")
                }
            }
        }
    }
}

/**
 * **WhatsApp Toolkit Spotlight + 125+ App Navigation Toolkits + 10,500+ MegaNav Tool Explorer**.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatsAppAndToolkitsSection(viewModel: AuroraViewModel) {
    var waContact by remember { mutableStateOf("") }
    var waPhone by remember { mutableStateOf("") }
    var waMessage by remember { mutableStateOf("Hey! Sending this via Aurora.") }
    var searchQuery by remember { mutableStateOf("") }

    val navToolkits = remember(searchQuery) {
        NavigationToolkitsCatalog.search(searchQuery, category = null, limit = 18)
    }
    val megaHits = remember(searchQuery) {
        MegaNavToolRegistry.search(searchQuery, limit = 10)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Dedicated WhatsApp Toolkit Spotlight
        LiquidGlassCard(accentGlow = AuroraEmerald, accentAlpha = 0.28f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Chat, null, tint = AuroraEmerald, modifier = Modifier.size(20.dp))
                    Text("WhatsApp Navigation Toolkit", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                }
                OutlinedTextField(
                    value = waContact,
                    onValueChange = { waContact = it },
                    placeholder = { Text("Contact name (or leave blank for phone)", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                OutlinedTextField(
                    value = waPhone,
                    onValueChange = { waPhone = it },
                    placeholder = { Text("Phone with country code (e.g. +15551234567)", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                OutlinedTextField(
                    value = waMessage,
                    onValueChange = { waMessage = it },
                    placeholder = { Text("Message text", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("send_message" to "Send", "direct_link" to "wa.me Link", "unread" to "Unread", "calls" to "Calls", "status" to "Updates").forEach { (act, lbl) ->
                        Surface(
                            color = if (act == "send_message") AuroraEmerald.copy(alpha = 0.22f) else Color(0xFF0E1422),
                            shape = CircleShape,
                            border = BorderStroke(0.75.dp, AuroraEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { viewModel.runWhatsAppQuickAction(act, waContact, waPhone, waMessage) },
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = AuroraEmerald, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                        }
                    }
                }
            }
        }

        // 125+ App Navigation Toolkits + 10,500+ MegaNav Search
        LiquidGlassCard(accentGlow = AuroraCyan, accentAlpha = 0.20f, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${NavigationToolkitsCatalog.totalToolkitCount} App Toolkits • ${MegaNavToolRegistry.totalToolCount} Nav Tools",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
                Text(
                    "${MegaNavToolRegistry.HARDCODED_1000_NAV_TOOL_NAMES.size} exact tool names loaded into system prompt for 8B precision.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search WhatsApp, YouTube, Settings, Uber...", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = darkFieldColors(),
                )
                navToolkits.forEach { tk ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0A101D))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tk.name, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${tk.category} • ${tk.recipes.size} recipes", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        IconButton(onClick = { viewModel.runNavToolkitRecipe(tk.id, tk.recipes.firstOrNull()?.id.orEmpty(), "") }) {
                            Icon(Icons.Rounded.PlayArrow, "Run ${tk.name}", tint = AuroraCyan)
                        }
                    }
                }
                if (megaHits.isNotEmpty()) {
                    Text("Direct Executable Tools (${megaHits.size} shown)", style = MaterialTheme.typography.labelSmall, color = AuroraViolet)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        megaHits.forEach { hit ->
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF101729),
                                border = BorderStroke(0.65.dp, AuroraViolet.copy(alpha = 0.35f)),
                            ) {
                                Text(hit.name, style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

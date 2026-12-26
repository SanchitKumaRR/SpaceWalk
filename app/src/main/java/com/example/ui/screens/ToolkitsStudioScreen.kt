package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.CustomScriptRuntime
import com.example.automation.CustomToolDslEngine
import com.example.toolkits.ToolkitCatalog
import com.example.toolkits.ToolkitRegistry
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraError
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AuroraViewModel

@Composable
fun ToolkitsStudioScreen(viewModel: AuroraViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAdStudio by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Aurora Studio",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${ToolkitRegistry.totalToolkitCount} toolkits • ${ToolkitRegistry.totalVariantCount} executable tools",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuroraCyan,
                )
            }
            OutlinedButton(
                onClick = { showAdStudio = true },
                modifier = Modifier.testTag("studio_open_ad_studio"),
            ) {
                Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(16.dp))
                Text(" Ad Studio")
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0x660B1224),
            contentColor = AuroraCyan,
            modifier = Modifier.clip(RoundedCornerShape(14.dp)),
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Toolkits") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Scripts") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Hub") })
        }

        when (selectedTab) {
            0 -> ToolkitExplorerTab(viewModel)
            1 -> CustomToolsTab(viewModel)
            2 -> IntelligenceHubTab(viewModel)
        }
    }

    if (showAdStudio) {
        AdStudioSheet(onDismiss = { showAdStudio = false })
    }
}

@Composable
private fun ToolkitExplorerTab(viewModel: AuroraViewModel) {
    var query by remember { mutableStateOf("") }
    var selectedFamilyId by remember { mutableStateOf<String?>(null) }
    var lastTestOutput by remember { mutableStateOf("") }
    val families = remember { ToolkitRegistry.familiesSummary() }

    val searchHits = remember(query, selectedFamilyId) {
        if (query.isNotBlank()) ToolkitRegistry.searchTools(query, selectedFamilyId, limit = 30)
        else emptyList()
    }
    val toolkits = remember(selectedFamilyId, query) {
        if (query.isBlank()) ToolkitRegistry.listToolkits(selectedFamilyId)
        else emptyList()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search 141,000+ tools (e.g. dual stick, star, JWT, km to mi)...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AuroraCyan) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search", tint = TextMuted) }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AuroraCyan,
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
            ),
            modifier = Modifier.fillMaxWidth().testTag("toolkit_search_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = selectedFamilyId == null,
                onClick = { selectedFamilyId = null },
                label = { Text("All (${ToolkitRegistry.totalToolkitCount})") },
            )
            families.forEach { (famId, famLabel, _) ->
                FilterChip(
                    selected = selectedFamilyId == famId,
                    onClick = { selectedFamilyId = if (selectedFamilyId == famId) null else famId },
                    label = { Text(famLabel) },
                )
            }
        }

        if (lastTestOutput.isNotBlank()) {
            Text(
                text = lastTestOutput,
                style = MaterialTheme.typography.bodySmall,
                color = AuroraEmerald,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AuroraEmerald.copy(alpha = 0.12f))
                    .padding(10.dp),
            )
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (query.isNotBlank()) {
                items(searchHits, key = { it.variant.id }) { hit ->
                    val v = hit.variant
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x990D162B),
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(v.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${v.toolkitName} • ${v.description}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                            }
                            IconButton(
                                onClick = { lastTestOutput = viewModel.runToolkitVariantQuick(v.id) },
                                modifier = Modifier.testTag("run_variant_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, "Run tool", tint = AuroraCyan)
                            }
                        }
                    }
                }
            } else {
                items(toolkits, key = { it.id }) { tk ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x990D162B),
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { query = tk.name.split(" ").first() },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tk.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(tk.familyName, style = MaterialTheme.typography.labelSmall, color = AuroraCyan)
                            }
                            Text(
                                text = "${tk.toolCount} tools",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraEmerald,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AuroraEmerald.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomToolsTab(viewModel: AuroraViewModel) {
    val customTools by viewModel.customTools.collectAsState()
    val activeScripts by CustomScriptRuntime.activeScripts.collectAsState()
    var lastStatus by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        // Active running scripts strip with Pause/Stop
        if (activeScripts.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AuroraEmerald.copy(alpha = 0.14f),
                border = androidx.compose.foundation.BorderStroke(1.dp, AuroraEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${activeScripts.size} live loop(s) • ${activeScripts.first().name} (#${activeScripts.first().ticks})",
                        style = MaterialTheme.typography.labelMedium,
                        color = AuroraEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { CustomScriptRuntime.stopAll() }) {
                        Icon(Icons.Rounded.Stop, "Stop all scripts", tint = AuroraError)
                    }
                }
            }
        }

        // 1-Tap Starter Templates
        Text("Quick-Create Safe Script Templates", style = MaterialTheme.typography.labelLarge, color = AuroraCyan)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF133B70)),
                onClick = {
                    viewModel.createCustomToolFromTemplate(
                        toolkitName = "Pixel Reflexes",
                        name = "Pixel (37,28) Green Trigger",
                        description = "If pixel (37,28) turns green, tap (540,1200) and notify",
                        scriptJson = CustomToolDslEngine.buildPixelColorTriggerTemplate(),
                    )
                },
                modifier = Modifier.testTag("template_pixel_green"),
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Text(" Pixel (37,28) Green")
            }
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B1B54)),
                onClick = {
                    viewModel.createCustomToolFromTemplate(
                        toolkitName = "YouTube Macros",
                        name = "YouTube Auto-Scroll",
                        description = "Automatically scrolls to the next video after each finishes",
                        scriptJson = CustomToolDslEngine.buildYouTubeAutoScrollTemplate(),
                        appPackage = "youtube",
                    )
                },
                modifier = Modifier.testTag("template_youtube_autoscroll"),
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Text(" YouTube Auto-Scroll")
            }
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E3D31)),
                onClick = {
                    viewModel.createCustomToolFromTemplate(
                        toolkitName = "Gaming Reflexes",
                        name = "Game HP Watcher",
                        description = "Alerts & triggers heal tap when HP bar turns red",
                        scriptJson = CustomToolDslEngine.buildGameHpWatchTemplate(),
                    )
                },
                modifier = Modifier.testTag("template_game_hp"),
            ) {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                Text(" Game HP Watcher")
            }
        }

        if (lastStatus.isNotBlank()) {
            Text(lastStatus, style = MaterialTheme.typography.bodySmall, color = AuroraEmerald)
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (customTools.isEmpty()) {
                item {
                    Text(
                        "No custom tools yet. Tap a template above or ask Omni in chat to invent one!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            items(customTools, key = { it.id }) { tool ->
                val running = activeScripts.any { it.toolId == tool.id }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0x990D162B),
                    border = androidx.compose.foundation.BorderStroke(
                        0.75.dp,
                        if (running) AuroraEmerald.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tool.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            IconButton(onClick = { viewModel.deleteCustomTool(tool.id) }) {
                                Icon(Icons.Rounded.Delete, "Delete tool", tint = TextMuted)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.runCustomToolOnce(tool) { lastStatus = it }
                                },
                            ) { Text("Run Once") }
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = if (running) AuroraError else AuroraViolet),
                                onClick = { viewModel.toggleCustomToolLoop(tool, !running) },
                            ) { Text(if (running) "Stop Loop" else "Start Loop") }
                        }
                        if (tool.lastResult.isNotBlank()) {
                            Text("Last: ${tool.lastResult}", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntelligenceHubTab(viewModel: AuroraViewModel) {
    val pocketItems by viewModel.pocketItems.collectAsState()
    val replayFrames by viewModel.recentReplayFrames.collectAsState()
    val briefings by viewModel.briefings.collectAsState()

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Bookmark, null, tint = AuroraCyan, modifier = Modifier.size(18.dp))
                    Text("Omni Pocket (${pocketItems.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                OutlinedButton(onClick = { viewModel.addSampleBriefing() }) { Text("+ Daily Briefing") }
            }
        }
        items(pocketItems.take(8), key = { "p_${it.id}" }) { p ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0x990D162B),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(p.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                    }
                    IconButton(onClick = { viewModel.deletePocketItem(p.id) }) {
                        Icon(Icons.Rounded.Delete, "Delete pocket item", tint = TextMuted)
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Recurring Briefings (${briefings.size})", style = MaterialTheme.typography.titleSmall, color = AuroraViolet)
        }
        items(briefings, key = { "b_${it.id}" }) { b ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0x990D162B),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("${b.recurrence} • ${b.hourOfDay}:${b.minuteOfHour.toString().padStart(2, '0')}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    OutlinedButton(onClick = { viewModel.sendPrompt(b.prompt, attachUrl = false) }) { Text("Run Now") }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.History, null, tint = AuroraEmerald, modifier = Modifier.size(18.dp))
                Text("Action Replay Timeline (${replayFrames.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
        }
        items(replayFrames.take(15), key = { "r_${it.id}" }) { rf ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0x880B1224),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Step #${rf.stepIndex} • ${rf.label}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(rf.summary.ifBlank { "Device" }, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        text = "${rf.diffPercent.toInt()}% diff",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuroraCyan,
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

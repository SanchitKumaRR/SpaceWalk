package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.agent.AgentEventBus
import com.example.data.CatalogProvider
import com.example.data.EncryptedSettingsStore
import com.example.data.ProviderCatalog
import com.example.data.ProviderCategory
import com.example.data.ProviderPreset
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.SkyBackdropDeep
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.SkyFill
import com.example.ui.theme.SkyIce
import com.example.ui.theme.SkyOk
import com.example.ui.theme.SkyOnLight
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyRimSubtle
import com.example.ui.theme.SkyText
import com.example.ui.theme.SkyText2
import com.example.ui.theme.SkyText3
import com.example.ui.theme.SkyViolet
import com.example.ui.theme.SkyWarn
import com.example.ui.theme.SkyWell
import com.example.ui.theme.SpaceWalkCreditCard
import com.example.ui.theme.SpaceWalkPrimaryButton
import com.example.ui.theme.SpaceWalkSecondaryButton
import com.example.ui.theme.SpaceWalkSheet
import com.example.ui.theme.SpaceWalkStatusDot
import com.example.viewmodel.AuroraViewModel
import kotlinx.coroutines.launch

/**
 * Faithful Opensky-style "Phone check" diagnostic sheet (matching settings-checks.jpg).
 */
@Composable
fun PhoneCheckDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val accConnected by AgentEventBus.isAccessibilityConnected.collectAsState()
    var refreshTick by remember { mutableIntStateOf(0) }

    val dm = remember(refreshTick) { context.resources.displayMetrics }
    val overlayOk = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val micOk = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SpaceWalkSheet(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = SkyText2)
                        }
                        Text(
                            text = "Phone check",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SkyText,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = SkyText2)
                    }
                }

                CheckRow(
                    title = "Floating bar",
                    subtitle = if (overlayOk) "Allowed to draw over other apps." else "Turn on “Display over other apps”.",
                    ok = overlayOk,
                )
                CheckDivider()
                CheckRow(
                    title = "Display",
                    subtitle = "${dm.widthPixels} × ${dm.heightPixels} · ${dm.densityDpi} dpi",
                    ok = true,
                )
                CheckDivider()
                CheckRow(
                    title = "Screen control",
                    subtitle = if (accConnected) {
                        "Active window can be inspected."
                    } else {
                        "Enable Allow restricted settings first if unavailable, then turn on SpaceWalk in Accessibility."
                    },
                    ok = accConnected,
                )
                CheckDivider()
                CheckRow(
                    title = "Pointer",
                    subtitle = if (accConnected) "Gesture dispatch ready without tapping." else "Needs Accessibility enabled.",
                    ok = accConnected,
                )
                CheckDivider()
                CheckRow(
                    title = "Voice",
                    subtitle = if (micOk) "Microphone permission granted." else "Off. Typing still works.",
                    ok = micOk,
                )

                if (!accConnected) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SkyFill.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, SkyWarn.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Restricted settings note",
                                    tint = SkyWarn,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Accessibility greyed out?",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = SkyText,
                                )
                            }
                            Text(
                                text = "Open App info → tap ⋮ (top right) → Allow restricted settings, then go back to Accessibility and turn on SpaceWalk.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                                color = SkyText2,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SpaceWalkSecondaryButton(
                                    text = "Open App info",
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:${context.packageName}"),
                                                ),
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("phone_check_app_info_button"),
                                )
                                SpaceWalkSecondaryButton(
                                    text = "Accessibility",
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("phone_check_accessibility_button"),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "No typing, clicks or recording. Results stay on this phone.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = SkyText3,
                )
                Spacer(modifier = Modifier.height(14.dp))
                SpaceWalkSecondaryButton(
                    text = "Check again",
                    onClick = { refreshTick++ },
                    modifier = Modifier.fillMaxWidth().testTag("phone_check_again_button"),
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun CheckRow(
    title: String,
    subtitle: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SpaceWalkStatusDot(ok = ok, modifier = Modifier.size(26.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = SkyText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SkyText2)
        }
        Text(
            text = if (ok) "Ready" else "Off",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = if (ok) SkyText2 else SkyWarn,
        )
    }
}

@Composable
private fun CheckDivider() {
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(SkyRimSubtle))
}

/**
 * Faithful Opensky-style "More" menu sheet (matching settings-more.jpg),
 * including BYOK editor, Phone Check, Set up again, Updates, and Sanchit Kumar attribution.
 */
@Composable
fun MoreMenuDialog(
    viewModel: AuroraViewModel,
    onDismiss: () -> Unit,
    onOpenPhoneCheck: () -> Unit,
    onOpenSetupAgain: () -> Unit,
    onOpenByokEditor: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val hasKey = settings.apiKey.isNotBlank() || EncryptedSettingsStore.isLocalServerUrl(settings.baseUrl)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SpaceWalkSheet(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = SkyText2)
                        }
                        Text(
                            text = "More",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SkyText,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = SkyText2)
                    }
                }

                MoreNavRow(
                    title = "Your AI (BYOK)",
                    subtitle = if (hasKey) "${settings.provider.label} · ${settings.model.substringAfterLast('/')}" else "Paste your API key",
                    onClick = {
                        onDismiss()
                        onOpenByokEditor()
                    },
                )
                CheckDivider()
                MoreNavRow(
                    title = "Phone check",
                    subtitle = "Check overlay, screen control, and voice",
                    onClick = {
                        onDismiss()
                        onOpenPhoneCheck()
                    },
                )
                CheckDivider()
                MoreToggleRow(
                    title = "Ask before sensitive actions",
                    subtitle = "Checks before sending, paying, or deleting",
                    checked = settings.askBeforeSensitiveActions,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(askBeforeSensitiveActions = v) } },
                )
                CheckDivider()
                MoreToggleRow(
                    title = "One app focus",
                    subtitle = "Keep background suggestions out of view",
                    checked = settings.oneWindowOnly,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(oneWindowOnly = v) } },
                )
                CheckDivider()
                MoreToggleRow(
                    title = "Slower pointer",
                    subtitle = "So you can follow every tap along",
                    checked = settings.slowerPointer,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(slowerPointer = v) } },
                )
                CheckDivider()
                MoreToggleRow(
                    title = "Share button names",
                    subtitle = "Helps your AI find things. Can include screen text.",
                    checked = settings.shareButtonNames,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(shareButtonNames = v) } },
                )
                CheckDivider()
                MoreNavRow(
                    title = "Updates & source",
                    subtitle = "Star on GitHub · SanchitKumaRR/SpaceWalk",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(EncryptedSettingsStore.GITHUB_REPO_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                )
                CheckDivider()
                MoreNavRow(
                    title = "Set up again",
                    subtitle = "Re-open the SpaceWalk orbital setup",
                    onClick = {
                        onDismiss()
                        onOpenSetupAgain()
                    },
                )

                Spacer(modifier = Modifier.height(14.dp))
                SpaceWalkCreditCard()
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun MoreNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = SkyText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SkyText2)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = SkyText3)
    }
}

@Composable
private fun MoreToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = SkyText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SkyText2)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SkyAccent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = SkyFill,
            ),
        )
    }
}

/**
 * Dedicated BYOK Provider & Key Editor Dialog accessible from Home or More -> Your AI.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ByokEditorDialog(
    viewModel: AuroraViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    var selectedPreset by remember { mutableStateOf(settings.provider) }
    var selectedName by remember {
        mutableStateOf(settings.providerDisplayName.ifBlank { settings.provider.label })
    }
    var keyHint by remember { mutableStateOf(settings.provider.keyHint) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var model by remember { mutableStateOf(settings.model) }
    var showKey by remember { mutableStateOf(false) }
    var showDirectory by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
    val detected = remember(apiKey) { ProviderCatalog.detectFromKey(apiKey) }

    if (showDirectory) {
        ProviderDirectoryDialog(
            onSelect = { item ->
                val matchingPreset = ProviderPreset.entries.firstOrNull { it.id == item.id } ?: ProviderPreset.CUSTOM
                selectedPreset = matchingPreset
                selectedName = item.name
                keyHint = item.keyHint
                baseUrl = item.baseUrl
                model = item.defaultModel
                statusMsg = null
                showDirectory = false
            },
            onDismiss = { showDirectory = false },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SpaceWalkSheet(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Your AI (BYOK)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = SkyText)
                        Text("${ProviderCatalog.count}+ providers · Gemini Live ready", style = MaterialTheme.typography.bodySmall, color = SkyText3)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = SkyText2)
                    }
                }

                // Active provider summary + Browse 100+ button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SkyFill.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, SkyRimSubtle),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(selectedName, style = MaterialTheme.typography.titleSmall, color = SkyText, maxLines = 1)
                            Text(
                                if (baseUrl.contains("generativelanguage.googleapis.com")) "Supports Gemini Live voice" else "OpenAI-compatible API",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (baseUrl.contains("generativelanguage.googleapis.com")) SkyIce else SkyText3,
                            )
                        }
                    }
                    SpaceWalkSecondaryButton(
                        text = "Browse ${ProviderCatalog.count}+",
                        onClick = { showDirectory = true },
                        modifier = Modifier.testTag("byok_browse_providers_button"),
                    )
                }

                if (detected != null && !detected.name.equals(selectedName, ignoreCase = true)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SkyAccent.copy(alpha = 0.24f))
                            .clickable {
                                selectedPreset = ProviderPreset.entries.firstOrNull { it.id == detected.id } ?: ProviderPreset.CUSTOM
                                selectedName = detected.name
                                keyHint = detected.keyHint
                                baseUrl = detected.baseUrl
                                model = detected.defaultModel
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = SkyIce, modifier = Modifier.size(16.dp))
                        Text("Detected ${detected.name} key — tap to switch", style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = SkyIce)
                    }
                }

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = {
                        apiKey = it
                        statusMsg = null
                    },
                    label = { Text("API Key ($keyHint)", color = SkyText3) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    leadingIcon = { Icon(Icons.Rounded.Key, null, tint = SkyIce) },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, tint = SkyText2)
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = SkyText),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBlue,
                        unfocusedBorderColor = SkyRimSubtle,
                        focusedContainerColor = SkyWell,
                        unfocusedContainerColor = SkyWell,
                        cursorColor = SkyBlue,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL", color = SkyText3) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = SkyText),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBlue,
                        unfocusedBorderColor = SkyRimSubtle,
                        focusedContainerColor = SkyWell,
                        unfocusedContainerColor = SkyWell,
                        cursorColor = SkyBlue,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model", color = SkyText3) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = SkyText),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBlue,
                        unfocusedBorderColor = SkyRimSubtle,
                        focusedContainerColor = SkyWell,
                        unfocusedContainerColor = SkyWell,
                        cursorColor = SkyBlue,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Only $selectedName receives this key. Encrypted locally with Android Keystore.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = SkyText3,
                )

                if (statusMsg != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpaceWalkStatusDot(ok = statusOk, modifier = Modifier.size(20.dp))
                        Text(statusMsg.orEmpty(), style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = if (statusOk) SkyOk else SkyWarn)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SpaceWalkSecondaryButton(
                        text = "Clear key",
                        onClick = {
                            apiKey = ""
                            viewModel.updateSettings { it.copy(apiKey = "") }
                            statusOk = false
                            statusMsg = "Key removed from this phone."
                        },
                    )
                    SpaceWalkPrimaryButton(
                        text = "Check & save",
                        loading = checking,
                        onClick = {
                            checking = true
                            statusMsg = null
                            scope.launch {
                                val res = viewModel.verifyCandidateProvider(
                                    providerName = selectedName,
                                    baseUrl = baseUrl,
                                    apiKey = apiKey.trim(),
                                    model = model.trim(),
                                )
                                checking = false
                                res.onSuccess { msg ->
                                    statusOk = true
                                    statusMsg = msg
                                    viewModel.updateSettings {
                                        it.copy(
                                            provider = selectedPreset,
                                            providerDisplayName = selectedName,
                                            baseUrl = EncryptedSettingsStore.normalizeBaseUrl(baseUrl),
                                            apiKey = apiKey.trim(),
                                            model = model.trim().ifBlank { selectedPreset.defaultModel },
                                        )
                                    }
                                    onDismiss()
                                }.onFailure { err ->
                                    statusOk = false
                                    statusMsg = err.message ?: "Connection failed."
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Searchable modal catalog of 126+ real BYOK AI providers across categories.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderDirectoryDialog(
    onSelect: (CatalogProvider) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ProviderCategory.ALL) }
    val filtered = remember(query, category) { ProviderCatalog.search(query, category) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        SpaceWalkSheet(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 28.dp),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "${ProviderCatalog.count}+ AI Providers",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = SkyText,
                        )
                        Text(
                            text = "Tap any provider to pre-fill URL & model",
                            style = MaterialTheme.typography.bodySmall,
                            color = SkyText3,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Close", tint = SkyText2)
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Groq, Cerebras, Ollama, Gemini…", color = SkyText3) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = SkyIce) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SkyBlue,
                        unfocusedBorderColor = SkyRimSubtle,
                        focusedContainerColor = SkyWell,
                        unfocusedContainerColor = SkyWell,
                        focusedTextColor = SkyText,
                        unfocusedTextColor = SkyText,
                        cursorColor = SkyBlue,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("provider_directory_search"),
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ProviderCategory.entries.forEach { cat ->
                        val active = category == cat
                        Surface(
                            shape = CircleShape,
                            color = if (active) SkyPrimary else SkyFill,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { category = cat },
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (active) SkyOnLight else SkyText2,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SkyFill.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (item.supportsGeminiLive) SkyBlue.copy(alpha = 0.55f) else SkyRimSubtle,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelect(item) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(item.name, style = MaterialTheme.typography.titleSmall, color = SkyText, maxLines = 1)
                                        if (item.supportsGeminiLive) {
                                            Text(
                                                text = "LIVE",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                color = SkyOnLight,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(SkyBlue)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        } else if (item.isLocal) {
                                            Text(
                                                text = "LOCAL",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                color = SkyIce,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(SkyViolet.copy(alpha = 0.35f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.defaultModel,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp),
                                        color = SkyText3,
                                        maxLines = 1,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = SkyText3)
                            }
                        }
                    }
                }
            }
        }
    }
}


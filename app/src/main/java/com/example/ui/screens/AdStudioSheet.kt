package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ad.AdPosterSpec
import com.example.ad.AdStudioExporter
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdStudioSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedScene by remember { mutableIntStateOf(0) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var lastUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    val previewBitmap = remember(selectedScene) {
        AdStudioExporter.renderPosterBitmap(AdPosterSpec(540, 960, "Preview", "image/png"), selectedScene)
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2800L)
            if (!isExporting) {
                selectedScene = (selectedScene + 1) % AdStudioExporter.SCENES.size
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0A1020),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Downloadable Ad Studio", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("Export crisp PNG posters or an H.264 MP4 promo", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("ad_studio_close")) {
                    Icon(Icons.Rounded.Close, "Close Ad Studio", tint = TextPrimary)
                }
            }

            // Live 4-scene selector chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AdStudioExporter.SCENES.forEach { scene ->
                    FilterChip(
                        selected = selectedScene == scene.index,
                        onClick = { selectedScene = scene.index },
                        label = { Text("Scene ${scene.index + 1}") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF05070E))
                    .border(1.dp, AuroraCyan.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Promo ad preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(276.dp).clip(RoundedCornerShape(14.dp)),
                )
            }

            if (isExporting) {
                LinearProgressIndicator(
                    progress = { exportProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = AuroraCyan,
                )
            }
            if (statusMessage.isNotBlank()) {
                Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = AuroraEmerald)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    enabled = !isExporting,
                    onClick = {
                        scope.launch {
                            isExporting = true
                            exportProgress = 0.5f
                            val res = AdStudioExporter.savePosterToGallery(context, AdStudioExporter.VERTICAL_PNG_SPEC, selectedScene)
                            isExporting = false
                            exportProgress = 0f
                            res.onSuccess {
                                lastUri = it to "image/png"
                                statusMessage = "Saved 1080×1920 vertical PNG to Pictures/Aurora."
                            }.onFailure { statusMessage = "Export failed: ${it.message}" }
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("ad_save_vertical_png"),
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Text(" 9:16 PNG")
                }
                OutlinedButton(
                    enabled = !isExporting,
                    onClick = {
                        scope.launch {
                            isExporting = true
                            exportProgress = 0.5f
                            val res = AdStudioExporter.savePosterToGallery(context, AdStudioExporter.WIDE_PNG_SPEC, selectedScene)
                            isExporting = false
                            exportProgress = 0f
                            res.onSuccess {
                                lastUri = it to "image/png"
                                statusMessage = "Saved 1920×1080 wide PNG to Pictures/Aurora."
                            }.onFailure { statusMessage = "Export failed: ${it.message}" }
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("ad_save_wide_png"),
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Text(" 16:9 PNG")
                }
            }

            Button(
                enabled = !isExporting,
                colors = ButtonDefaults.buttonColors(containerColor = AuroraViolet),
                onClick = {
                    scope.launch {
                        isExporting = true
                        exportProgress = 0.05f
                        val res = AdStudioExporter.exportPromoMp4ToGallery(context) { exportProgress = it }
                        isExporting = false
                        exportProgress = 0f
                        res.onSuccess {
                            lastUri = it to "video/mp4"
                            statusMessage = "Exported H.264 MP4 promo to Movies/Aurora."
                        }.onFailure { statusMessage = "MP4 export failed: ${it.message}" }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("ad_export_mp4"),
            ) {
                Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(18.dp))
                Text("  Export 4-Scene H.264 MP4")
            }

            lastUri?.let { (uri, mime) ->
                OutlinedButton(
                    onClick = { AdStudioExporter.shareMediaUri(context, uri, mime) },
                    modifier = Modifier.fillMaxWidth().testTag("ad_share_last"),
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Text("  Share Last Export")
                }
            }

            Text(
                text = "Rendered locally on-device with Canvas + MediaCodec/MediaMuxer.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(bottom = 18.dp),
            )
        }
    }
}

package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Full-screen sandboxed HTML5 / JS Game & App Player.
 * Runs user/model-built games safely inside an in-app WebView (zero dynamic `.dex`/`.jar`/`.so` loading).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GamePlayerModal(
    title: String,
    html: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var reloadToken by remember { mutableIntStateOf(0) }
    var lastConsoleLine by remember { mutableStateOf("Ready • Touch controls enabled") }
    var lastConsoleIsError by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF04060D)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1020))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = AuroraCyan, modifier = Modifier.size(22.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { reloadToken++ },
                    modifier = Modifier.testTag("game_player_reload_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload game", tint = AuroraCyan)
                }
                IconButton(
                    onClick = {
                        runCatching {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/html"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, html)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(share, "Share $title").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    modifier = Modifier.testTag("game_player_share_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share HTML", tint = TextSecondary)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("game_player_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close game player", tint = TextPrimary)
                }
            }

            // Sandboxed WebView Canvas Host
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(0xFF05070E.toInt())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        webViewClient = WebViewClient()
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(cm: ConsoleMessage): Boolean {
                                val err = cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                                lastConsoleIsError = err
                                lastConsoleLine = "${cm.messageLevel().name}: ${cm.message().take(120)}"
                                return true
                            }
                        }
                        loadDataWithBaseURL("https://aurora.local/", html, "text/html", "UTF-8", null)
                    }
                },
                update = { wv ->
                    val tagKey = (html.hashCode() * 31) + reloadToken
                    if (wv.tag != tagKey) {
                        wv.tag = tagKey
                        wv.loadDataWithBaseURL("https://aurora.local/", html, "text/html", "UTF-8", null)
                    }
                },
            )

            // Compact live console output strip
            Surface(
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                color = Color(0xFF090D1A),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (lastConsoleIsError) "ERR" else "CONSOLE",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (lastConsoleIsError) AuroraError else AuroraEmerald,
                    )
                    Text(
                        text = lastConsoleLine,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

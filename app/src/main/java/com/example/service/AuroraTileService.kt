package com.example.service

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.agent.AgentEventBus
import com.example.overlay.FloatingAuroraService

/**
 * Quick Settings Tile to toggle the floating Omni orb from anywhere on the device.
 */
class AuroraTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return
        }
        if (AgentEventBus.isOverlayRunning.value) {
            FloatingAuroraService.stop(this)
        } else {
            FloatingAuroraService.start(this)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val t = qsTile ?: return
        val active = AgentEventBus.isOverlayRunning.value
        t.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "Aurora — SpaceWalk"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            t.subtitle = if (active) "Omni floating" else "Tap to launch Omni"
        }
        t.updateTile()
    }
}

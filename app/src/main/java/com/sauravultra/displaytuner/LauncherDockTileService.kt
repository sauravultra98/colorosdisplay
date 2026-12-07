package com.sauravultra.displaytuner

import android.content.Intent
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class LauncherDockTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        if (!StatusBarOverlayPrefs.isAccessibilityEnabled(this)) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivityAndCollapse(intent)
            return
        }
        val current = LauncherDockPrefs.load(this)
        LauncherDockPrefs.save(this, current.copy(enabled = !current.enabled))
        syncTileState()
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val accOn = StatusBarOverlayPrefs.isAccessibilityEnabled(this)
        val cfg = LauncherDockPrefs.load(this)
        tile.state = when {
            !accOn -> Tile.STATE_INACTIVE
            cfg.enabled -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = getString(R.string.tile_launcher_dock_label)
        tile.updateTile()
    }
}

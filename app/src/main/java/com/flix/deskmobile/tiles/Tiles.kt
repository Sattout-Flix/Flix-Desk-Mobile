package com.flix.deskmobile.tiles

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.AdhanService
import com.flix.deskmobile.alerts.Alerts

class MuteTile : TileService() {
    override fun onStartListening() = paint()

    override fun onClick() {
        val s = Store(this)
        val mute = !s.bool("muted", false)
        s.set("muted", mute)
        // One that is sounding right now stops too.
        if (mute) stopService(Intent(this, AdhanService::class.java))
        paint()
    }

    private fun paint() {
        val s = Store(this)
        qsTile?.apply {
            state = if (s.bool("muted", false)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = s.tr("كتم الأذان", "Mute adhan")
            subtitle = if (state == Tile.STATE_ACTIVE) s.tr("مكتوم", "Muted") else s.tr("غير مكتوم", "Not muted")
            updateTile()
        }
    }
}

class SayingTile : TileService() {
    override fun onClick() = Alerts.newSaying(this, notify = true)
}

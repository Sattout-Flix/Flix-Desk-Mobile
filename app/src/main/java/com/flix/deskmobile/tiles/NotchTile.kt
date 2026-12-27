package com.flix.deskmobile.tiles

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.flix.deskmobile.MainActivity
import com.flix.deskmobile.R
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.notch.NotchService

/** Android's own question whether to put the tile into the quick panel. */
fun addNotchTile(c: Context) {
    if (Build.VERSION.SDK_INT < 33) return
    c.getSystemService(StatusBarManager::class.java).requestAddTileService(
        ComponentName(c, NotchTile::class.java), Store(c).tr("تشغيل نوتشي", "Notchi"), Icon.createWithResource(c, R.drawable.ic_notch), c.mainExecutor) {}
}

class NotchTile : TileService() {
    override fun onStartListening() = paint()

    override fun onClick() {
        // Without the permission the app's own page explains it and asks for it.
        if (!NotchService.allowed(this)) return ask()
        val s = Store(this)
        s.set("notch_on", !s.bool("notch_on", false))
        NotchService.sync(this)
        paint()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun ask() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(Alerts.open(this, "notch"))
        else @Suppress("DEPRECATION") startActivityAndCollapse(Intent(this, MainActivity::class.java).putExtra("page", "notch").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun paint() {
        val s = Store(this)
        qsTile?.apply {
            state = if (s.bool("notch_on", false) && NotchService.allowed(this@NotchTile)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = s.tr("تشغيل نوتشي", "Notchi")
            subtitle = if (state == Tile.STATE_ACTIVE) s.tr("يعمل", "On") else s.tr("متوقف", "Off")
            updateTile()
        }
    }
}

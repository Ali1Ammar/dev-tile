package io.github.hasanalqaisi.devtile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

class DevTileService : TileService() {
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = render()
    }

    override fun onStartListening() {
        DevSettings.watchedUris.forEach { contentResolver.registerContentObserver(it, false, observer) }
        render()
    }

    override fun onStopListening() {
        contentResolver.unregisterContentObserver(observer)
    }

    override fun onClick() {
        if (!DevSettings.hasPermission(this)) {
            openSetup()
            return
        }
        val turnOn = !(DevSettings.isDevOn(this) && DevSettings.isUsbOn(this))
        // Turning debugging on needs an unlocked phone; turning it off is always allowed.
        if (turnOn && isLocked) unlockAndRun { apply(true) } else apply(turnOn)
    }

    private fun apply(on: Boolean) {
        try {
            DevSettings.set(this, on)
        } catch (e: SecurityException) {
            Toast.makeText(this, "This phone blocked the change", Toast.LENGTH_LONG).show()
        }
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val dev = DevSettings.isDevOn(this)
        val usb = DevSettings.isUsbOn(this)
        tile.state = if (dev && usb) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            !DevSettings.hasPermission(this) -> "Tap to set up"
            dev && usb -> "On"
            dev -> "USB debugging off"
            else -> "Off"
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openSetup() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

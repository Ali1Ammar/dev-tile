package io.github.hasanalqaisi.devtile

import android.app.Activity
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** One-time setup screen. Also receives long-presses on the tile. */
class MainActivity : Activity() {
    private val adbCommand
        get() = "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"

    private val developerPage = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

    private lateinit var status: TextView
    private lateinit var grantSection: LinearLayout
    private lateinit var addTile: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        if (savedInstanceState == null) handleLongPress(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLongPress(intent)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun handleLongPress(intent: Intent) {
        if (intent.action != TileService.ACTION_QS_TILE_PREFERENCES) return
        // With developer options off there is no page to open, so this screen stays up instead.
        if (!DevSettings.hasPermission(this) || !DevSettings.isDevOn(this)) return
        if (developerPageReady()) {
            openDeveloperPage()
        } else {
            // Settings keeps its developer page disabled until one of its sub-pages has opened since
            // the value changed. Show one briefly, then move on to the developer page.
            startActivityForResult(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), REQUEST_REFRESH)
            waitForDeveloperPage(attemptsLeft = 20)
        }
    }

    private fun waitForDeveloperPage(attemptsLeft: Int) {
        if (isFinishing || isDestroyed) return
        when {
            developerPageReady() -> {
                openDeveloperPage()
                finishActivity(REQUEST_REFRESH)
            }
            attemptsLeft > 0 ->
                window.decorView.postDelayed({ waitForDeveloperPage(attemptsLeft - 1) }, 100)
        }
    }

    private fun developerPageReady(): Boolean {
        val page = developerPage.resolveActivityInfo(packageManager, 0) ?: return true
        return !page.name.endsWith("DevelopmentSettingsDisabledActivity")
    }

    private fun openDeveloperPage() {
        try {
            startActivity(developerPage)
            finish()
        } catch (e: ActivityNotFoundException) {
            toast("Couldn't open Developer options")
        }
    }

    private fun requestTile() {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, DevTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile),
            mainExecutor,
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                toast("The tile is already added")
            }
        }
    }

    private fun refresh() {
        val ready = DevSettings.hasPermission(this)
        status.text =
            if (ready) "Ready. Tap the Dev mode tile in Quick Settings to turn Developer options and USB debugging on or off."
            else "One step left: allow this app to change developer settings. You only do this once."
        grantSection.visibility = if (ready) View.GONE else View.VISIBLE
        addTile.visibility = if (ready && Build.VERSION.SDK_INT >= 33) View.VISIBLE else View.GONE
        if (ready && Build.VERSION.SDK_INT < 33) {
            status.append("\n\nTo add it, open Quick Settings, tap the edit pencil and drag in Dev mode.")
        }
    }

    private fun buildUi() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun text(value: String) = TextView(this).apply {
            text = value
            textSize = 16f
            setPadding(0, pad / 2, 0, pad / 2)
        }
        fun button(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        }

        status = text("")
        grantSection = column().apply {
            addView(text("Connect the phone to a computer with USB debugging on, then run this command:"))
            addView(text(adbCommand).apply {
                typeface = Typeface.MONOSPACE
                textSize = 14f
                setTextIsSelectable(true)
            })
            addView(button("Copy command") {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("adb command", adbCommand))
            })
            addView(text("After running the command, close this app and open it again to finish setup."))
        }
        addTile = button("Add tile to Quick Settings") { requestTile() }

        val content = column().apply {
            setPadding(pad, pad, pad, pad)
            addView(status)
            addView(grantSection)
            addView(addTile)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val REQUEST_REFRESH = 1
    }
}

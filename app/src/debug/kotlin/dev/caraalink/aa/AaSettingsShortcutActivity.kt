package dev.caraalink.aa

import android.app.Activity
import android.os.Bundle

/** Launcher shortcut (debug build only) that opens Android Auto's settings directly. */
class AaSettingsShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidAutoServer.openSettings(this)
        finish()
    }
}

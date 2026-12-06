package dev.caraalink.diagnostics

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.caraalink.LocaleWrap
import dev.caraalink.ui.GlassButton
import dev.caraalink.ui.GradientButton
import dev.caraalink.ui.SubScreen
import dev.caraalink.ui.Tone
import dev.caraalink.ui.theme.AaBridgeTheme
import dev.caraalink.ui.theme.Dash

/**
 * What's actually still useful day to day: export logs, and the interactive
 * on-phone AA preview.
 */
class DeveloperToolsActivity : ComponentActivity() {

    companion object {
        private const val TAG = "DeveloperToolsActivity"
    }

    override fun attachBaseContext(newBase: android.content.Context) =
        super.attachBaseContext(LocaleWrap.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AaBridgeTheme {
                SubScreen("Developer tools", onBack = { finish() }) {
                    DevSection(
                        title = "Car Preview",
                        subtitle = "Starts (or attaches to) a real Android Auto session on this phone, with decoded video and touch, for testing without the car.",
                    ) {
                        GradientButton("Car Preview", Tone.Live, Dash.OnAccent) {
                            startActivity(Intent(this@DeveloperToolsActivity, dev.caraalink.aa.AaPreviewActivity::class.java))
                        }
                        Spacer(Modifier.height(Dash.Space.sm))
                        GlassButton("Connection diagnostics", Dash.Teal) {
                            startActivity(Intent(this@DeveloperToolsActivity, ConnectionDiagnosticsActivity::class.java))
                        }
                    }

                    DevSection(
                        title = "Logs",
                        subtitle = "Export, save to Downloads, or clear diagnostic logs.",
                    ) {
                        GlassButton("Export latest log", Dash.AccentAlt) { exportLatestLog() }
                        Spacer(Modifier.height(Dash.Space.sm))
                        GlassButton("Save log to Downloads", Dash.AccentAlt) { saveLogToDownloads() }
                        Spacer(Modifier.height(Dash.Space.sm))
                        GlassButton("Clear logs", Dash.Orange) { clearLogs() }
                    }

                    DevSection(
                        title = "Support & Capture",
                        subtitle = "Reset support prompts or capture car support pages as PNG.",
                    ) {
                        GlassButton("Reset support asks", Dash.Muted) {
                            dev.caraalink.settings.AppSettings.resetSupportAsks(this@DeveloperToolsActivity)
                            Toast.makeText(this@DeveloperToolsActivity, "Support asks reset", Toast.LENGTH_SHORT).show()
                        }
                        Spacer(Modifier.height(Dash.Space.sm))
                        GlassButton("Save car support pages", Dash.Muted) {
                            saveCarSupportPage(1024, 536, egypt = true) {
                                saveCarSupportPage(768, 1024, egypt = true) {
                                    saveCarSupportPage(1024, 536, egypt = false) {
                                        saveCarSupportPage(768, 1024, egypt = false)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(Dash.Space.lg))
                }
            }
        }
    }

    @Composable
    private fun DevSection(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Dash.Space.md, vertical = Dash.Space.xs)
                .clip(shape)
                .background(Dash.Tile)
                .border(1.dp, Dash.TileBorder, shape)
                .padding(Dash.Space.md),
            verticalArrangement = Arrangement.Top,
        ) {
            Text(title, color = Dash.Text, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = Dash.Muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(Dash.Space.md))
            content()
        }
    }

    /** Renders the car page the way the car gets it (a private virtual display) and saves it to Downloads as a PNG. */
    private fun saveCarSupportPage(w: Int, h: Int, egypt: Boolean, then: () -> Unit = {}) {
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2)
        val dpi = (minOf(w, h) / 720f * 213).toInt()
        val virtual = getSystemService(android.hardware.display.DisplayManager::class.java)
            .createVirtualDisplay("car-page-preview", w, h, dpi, reader.surface, 0)
        val page = dev.caraalink.video.CarStatusPresentation(this, virtual.display, dev.caraalink.video.CarScreen.SUPPORT, onOpenAa = {}, egypt = egypt)
        page.show()
        window.decorView.postDelayed({
            val name = reader.acquireLatestImage()?.use { image ->
                val plane = image.planes[0]
                val padded = android.graphics.Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, android.graphics.Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                savePng(android.graphics.Bitmap.createBitmap(padded, 0, 0, w, h), "AABridge-car-support-page-${if (egypt) "egypt" else "abroad"}-${w}x$h.png")
            }
            page.dismiss()
            virtual.release()
            reader.close()
            Toast.makeText(this, name?.let { "Saved $it to Downloads" } ?: "Car page capture failed", Toast.LENGTH_LONG).show()
            then()
        }, 1500)
    }

    private fun savePng(bitmap: android.graphics.Bitmap, name: String): String? {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "image/png")
        }
        val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            contentResolver.openOutputStream(uri)?.use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            name
        }.getOrNull()
    }

    private fun exportLatestLog() {
        val logger = DiagnosticLogger(this, "app")
        val file = logger.latestLogFile()
        if (!file.exists() || file.length() == 0L) {
            Toast.makeText(this, "No logs yet", Toast.LENGTH_LONG).show()
            return
        }
        Log.i(TAG, "exportLatestLog: sharing ${file.name} (${file.length()} bytes)")
        Toast.makeText(this, "Sharing ${file.name}", Toast.LENGTH_SHORT).show()
        startActivity(
            Intent.createChooser(
                logger.shareFileIntent(file),
                "Share AA Bridge logs",
            ),
        )
    }

    private fun clearLogs() {
        DiagnosticLogger.clearAll(this)
        Toast.makeText(this, "Logs cleared", Toast.LENGTH_SHORT).show()
    }

    private fun saveLogToDownloads() {
        val logger = DiagnosticLogger(this, "app")
        val file = logger.latestLogFile()
        if (!file.exists() || file.length() == 0L) {
            Toast.makeText(this, "No logs yet", Toast.LENGTH_LONG).show()
            return
        }
        val name = logger.saveToDownloads(file)
        Toast.makeText(
            this,
            if (name != null) "Saved $name to Downloads" else "Save failed",
            Toast.LENGTH_LONG,
        ).show()
    }
}

package dev.caraalink.link

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.diagnostics.DiagnosticLogger

/**
 * Head-unit hardware keys (steering-wheel next/prev, etc.) arrive as Mirror
 * SCREEN_EVENT type=4 with a protocol-specific key code.
 *
 * When Android Auto is active and has bound to INPUT_SOURCE keycodes, we
 * forward the key directly to AA (`InputReport.key_event`). Otherwise we fall
 * back to `AudioManager.dispatchMediaKeyEvent` with proper `uptimeMillis()`
 * timestamps so the phone's active media session handles it.
 */
object CarKeyDispatcher {

    private val CUSTOM_MEDIA_KEYS = mapOf(
        // Candidate EasyConnection codes seen in this family of head units.
        1045 to KeyEvent.KEYCODE_MEDIA_NEXT,
        1046 to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        1047 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        1048 to KeyEvent.KEYCODE_MEDIA_NEXT,
        1049 to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        1050 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        // Standard Android keycodes and common steering-wheel aliases.
        KeyEvent.KEYCODE_MEDIA_NEXT to KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY to KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE to KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_REWIND to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_CHANNEL_UP to KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_CHANNEL_DOWN to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
    )

    internal fun mapKeyCode(rawKey: Int): Int? = CUSTOM_MEDIA_KEYS[rawKey]

    fun dispatch(context: Context, logger: DiagnosticLogger, rawKey: Int) {
        val androidKey = mapKeyCode(rawKey)
        if (androidKey == null) {
            logger.log("car key $rawKey: unmapped (press again after enabling verbose logging)")
            return
        }
        val name = when (androidKey) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> "MEDIA_NEXT"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "MEDIA_PREVIOUS"
            KeyEvent.KEYCODE_MEDIA_PLAY -> "MEDIA_PLAY"
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "MEDIA_PAUSE"
            else -> "MEDIA_PLAY_PAUSE"
        }
        if (AaSessionProbe.active?.sendKeyEvent(androidKey) == true) {
            logger.log("car key $rawKey -> $name (AA InputSource)")
            return
        }
        logger.log("car key $rawKey -> $name (AudioManager)")
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, androidKey, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, androidKey, 0))
    }
}

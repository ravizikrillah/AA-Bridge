package dev.caraalink.link

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.diagnostics.DiagnosticLogger

/**
 * Bridges Bluetooth AVRCP steering-wheel buttons (Next/Prev/Play/Pause) from the
 * head unit directly into Android Auto's INPUT_SOURCE channel.
 *
 * Confirmed via SteeringTestActivity on Suzuki XL7: the head unit sends AVRCP
 * media buttons to whichever MediaSession Android considers the active media
 * button session. Holding an active MediaSession (primed with a brief silent
 * track without stealing AudioFocus) ensures XL7 steering keys reach us while
 * driving, and we forward them into AA via [AaSessionProbe.sendKeyEvent].
 */
class CarAvrcpBridge(
    private val context: Context,
    private val logger: DiagnosticLogger,
) {
    private val main = Handler(Looper.getMainLooper())
    private var session: MediaSession? = null
    private var silence: AudioTrack? = null

    fun start() = main.post {
        if (session != null) return@post
        session = MediaSession(context, "AABridgeAvrcp").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    @Suppress("DEPRECATION")
                    val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                        ?: return false
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        forwardKey(event.keyCode, "media button")
                    }
                    return true
                }

                override fun onPlay() = forwardKey(KeyEvent.KEYCODE_MEDIA_PLAY, "transport")
                override fun onPause() = forwardKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "transport")
                override fun onSkipToNext() = forwardKey(KeyEvent.KEYCODE_MEDIA_NEXT, "transport")
                override fun onSkipToPrevious() = forwardKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "transport")
            }, main)
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(
                        PlaybackState.ACTION_PLAY or
                            PlaybackState.ACTION_PAUSE or
                            PlaybackState.ACTION_PLAY_PAUSE or
                            PlaybackState.ACTION_SKIP_TO_NEXT or
                            PlaybackState.ACTION_SKIP_TO_PREVIOUS,
                    )
                    .setState(PlaybackState.STATE_PLAYING, 0, 1f)
                    .build(),
            )
            isActive = true
        }
        // Prime Android's media-button routing without requesting AudioFocus so music keeps playing.
        silence = runCatching {
            val rate = 8_000
            val samples = ShortArray(rate / 5) // 200 ms of silence
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
                .apply {
                    write(samples, 0, samples.size)
                    play()
                }
        }.getOrNull()
        logger.log("AVRCP bridge started")
    }

    private fun forwardKey(keyCode: Int, via: String) {
        val sentToAa = AaSessionProbe.active?.sendKeyEvent(keyCode) == true
        logger.log("AVRCP ${KeyEvent.keyCodeToString(keyCode)} ($via) -> aa=$sentToAa")
    }

    fun stop() = main.post {
        silence?.let { runCatching { it.stop(); it.release() } }
        silence = null
        session?.let {
            runCatching {
                it.isActive = false
                it.release()
            }
        }
        session = null
    }
}

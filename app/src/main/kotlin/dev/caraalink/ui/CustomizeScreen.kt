package dev.caraalink.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.aa.AaReconnectBus
import dev.caraalink.settings.AppSettings
import dev.caraalink.ui.theme.Dash

@Composable
fun CustomizeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val reconnect = {
        AaReconnectBus.onVideoSettingsChanged?.let {
            Toast.makeText(context, R.string.look_reconnecting, Toast.LENGTH_SHORT).show()
            it()
        }
    }
    SubScreen(stringResource(R.string.look_title), onBack) {
        Section(R.string.look_ui_size, R.string.look_ui_size_hint) {
            val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
            val options = listOf("Auto" to 0, "120" to 120, "160" to 160, "200" to 200, "240" to 240)
            var idx by remember {
                val auto = AppSettings.videoDpiAuto(context)
                val manual = AppSettings.manualVideoDpi(context)
                mutableStateOf(if (auto) 0 else options.indexOfFirst { it.second == manual }.coerceAtLeast(2))
            }
            ChoiceRow(
                options.map { it.first },
                selected = idx,
                onSelect = { i ->
                    idx = i
                    val dpi = options[i].second
                    if (dpi == 0) {
                        prefs.edit().putBoolean("video_dpi_auto", true).apply()
                    } else {
                        prefs.edit().putBoolean("video_dpi_auto", false).putString("video_dpi_manual", dpi.toString()).apply()
                    }
                    reconnect()
                },
            )
        }
        Section(R.string.look_quality, R.string.look_quality_hint) {
            var q by remember { mutableStateOf(AppSettings.quality(context)) }
            ChoiceRow(
                listOf(stringResource(R.string.quality_smooth), stringResource(R.string.quality_clear)),
                selected = if (q == AppSettings.Quality.SMOOTH) 0 else 1,
                onSelect = { i ->
                    q = if (i == 0) AppSettings.Quality.SMOOTH else AppSettings.Quality.CLEAR
                    AppSettings.setQuality(context, q)
                    reconnect()
                },
            )
        }
        Section(R.string.look_fill, R.string.look_fill_hint) {
            var fill by remember { mutableStateOf(AppSettings.aaFillMode(context)) }
            ChoiceRow(
                listOf(stringResource(R.string.look_fill_fit), stringResource(R.string.look_fill_fill)),
                selected = if (fill == AppSettings.AaFillMode.FILL) 1 else 0,
                onSelect = { i ->
                    fill = if (i == 1) AppSettings.AaFillMode.FILL else AppSettings.AaFillMode.FIT
                    AppSettings.setAaFillMode(context, fill)
                    reconnect()
                },
            )
        }
        Section(R.string.look_crop, R.string.look_crop_hint) {
            var crop by remember { mutableStateOf(AppSettings.aaAutoCrop(context)) }
            ChoiceRow(
                listOf(stringResource(R.string.look_crop_off), stringResource(R.string.look_crop_on)),
                selected = if (crop) 1 else 0,
                onSelect = { i ->
                    crop = i == 1
                    AppSettings.setAaAutoCrop(context, crop)
                    reconnect()
                },
            )
        }
        Section(R.string.look_720p, R.string.look_720p_hint) {
            var cap by remember { mutableStateOf(AppSettings.videoDownscale720p(context)) }
            ChoiceRow(
                listOf(stringResource(R.string.look_crop_off), stringResource(R.string.look_crop_on)),
                selected = if (cap) 1 else 0,
                onSelect = { i ->
                    cap = i == 1
                    AppSettings.setVideoDownscale720p(context, cap)
                    reconnect()
                },
            )
        }
        Section(R.string.look_audio, R.string.look_audio_hint) {
            var audio by remember { mutableStateOf(AppSettings.aaAudioRoute(context)) }
            ChoiceRow(
                listOf(stringResource(R.string.look_audio_phone), stringResource(R.string.look_audio_car)),
                selected = if (audio == AppSettings.AaAudioRoute.DEVICE_ONLY) 1 else 0,
                onSelect = { i ->
                    audio = if (i == 1) AppSettings.AaAudioRoute.DEVICE_ONLY else AppSettings.AaAudioRoute.PHONE_DIRECT
                    AppSettings.setAaAudioRoute(context, audio)
                    reconnect()
                },
            )
        }
        Spacer(Modifier.height(Dash.Space.lg))
    }
}

@Composable
private fun Section(title: Int, hint: Int, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Dash.Space.md, vertical = Dash.Space.xs)
            .clip(shape)
            .background(Dash.Tile)
            .border(1.dp, Dash.TileBorder, shape)
            .padding(Dash.Space.md),
    ) {
        Text(stringResource(title), color = Dash.Text, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(hint), color = Dash.Muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(Dash.Space.sm))
        content()
    }
}

package dev.caraalink.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.usb.UsbManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.caraalink.BuildConfig
import dev.caraalink.R
import dev.caraalink.aa.AndroidAutoServer
import dev.caraalink.connection.CarLink
import dev.caraalink.connection.ConnectionSnapshot
import dev.caraalink.connection.ConnectionStateHolder
import dev.caraalink.connection.WirelessPhase
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.service.UsbLinkForegroundService
import dev.caraalink.settings.AppSettings
import dev.caraalink.ui.theme.Dash
import dev.caraalink.video.CarDisplay
import dev.caraalink.wireless.HotspotStatus
import dev.caraalink.wireless.WaitingOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SERVER_POLL_MS = 2_000L

/** True while the screen is resumed: polls the head unit server every 2 s. */
@Composable
fun rememberServerRunning(): Boolean {
    var running by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                running = withContext(Dispatchers.IO) { AndroidAutoServer.isRunning() }
                delay(SERVER_POLL_MS)
            }
        }
    }
    return running
}

@Composable
private fun rememberConnection(): ConnectionSnapshot {
    var snapshot by remember { mutableStateOf(ConnectionStateHolder.snapshot) }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        val listener: (ConnectionSnapshot) -> Unit = { s -> main.post { snapshot = s } }
        ConnectionStateHolder.addListener(listener)
        onDispose { ConnectionStateHolder.removeListener(listener) }
    }
    return snapshot
}

/** The wordmark on screens without the settings gear. */
@Composable
fun BrandBar(modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text(
            stringResource(R.string.app_name).uppercase(),
            color = Dash.Teal,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.5.sp,
        )
        Byline()
    }
}

/** Starts the wireless search: the remembered car, or [address] when the driver picked one. */
fun startWireless(context: Context, address: String? = null, name: String? = null) {
    val intent = Intent(context, UsbLinkForegroundService::class.java).setAction(UsbLinkForegroundService.ACTION_START_WIRELESS)
    if (address != null) intent.putExtra(UsbLinkForegroundService.EXTRA_CAR_ADDRESS, address).putExtra(UsbLinkForegroundService.EXTRA_CAR_NAME, name)
    context.startForegroundService(intent)
}

/** Opens the session's listening ports and waits for the car to dial in over this phone's own hotspot. */
fun startHotspot(context: Context) {
    val intent = Intent(context, UsbLinkForegroundService::class.java).setAction(UsbLinkForegroundService.ACTION_START_HOTSPOT)
    context.startForegroundService(intent)
}

/**
 * The phone and the car are on the same Wi-Fi already (a router, or the car's own hotspot the phone
 * joined). Same listening session as the hotspot, minus the hotspot instructions.
 */
fun startSharedNetwork(context: Context) {
    val intent = Intent(context, UsbLinkForegroundService::class.java).setAction(UsbLinkForegroundService.ACTION_START_SHARED_NETWORK)
    context.startForegroundService(intent)
}

/** Starts USB cable session if an accessory is already attached (fallback when attach intent was missed). */
fun tryStartUsbCable(context: Context): Boolean {
    val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
    val accessory = usbManager.accessoryList?.firstOrNull() ?: return false
    val intent = Intent(context, UsbLinkForegroundService::class.java)
        .setAction(UsbLinkForegroundService.ACTION_START_SESSION)
        .putExtra(UsbManager.EXTRA_ACCESSORY, accessory)
    context.startForegroundService(intent)
    return true
}

private fun retryWireless(context: Context, connection: ConnectionSnapshot) {
    val car = carToRetry(connection, AppSettings.wirelessCar(context))
    startWireless(context, car?.address, car?.name)
}

private fun stopLink(context: Context) {
    context.startService(Intent(context, UsbLinkForegroundService::class.java).setAction(UsbLinkForegroundService.ACTION_STOP))
}

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenNearby: () -> Unit,
    showSupportBanner: Boolean = false,
    onOpenSupport: () -> Unit = {},
) {
    val context = LocalContext.current
    val serverRunning = rememberServerRunning()
    val connection = rememberConnection()
    val carConnected = connection.phase.isCarConnected()
    val state = homeState(serverRunning, carConnected, connection.wireless)

    val tone = when (state) {
        HomeState.NEEDS_TAP, HomeState.NOT_FOUND, HomeState.WIFI_OFF -> Tone.Alert
        HomeState.CONNECTED, HomeState.SEARCHING, HomeState.CONNECTING, HomeState.WAITING_HOTSPOT -> Tone.Live
        HomeState.READY -> Tone.Idle
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Column(
        Modifier
            .fillMaxSize()
            .dashGlow(tone.glow)
            .systemBarsPadding(),
    ) {
        HomeHeader(state, connection, onOpenSettings)
        val statusPane: @Composable ColumnScope.() -> Unit = {
            HomeStatus(state, tone, connection)
        }
        val controlPane: @Composable ColumnScope.() -> Unit = {
            HomeControls(
                state = state,
                tone = tone,
                steps = homeSteps(state, serverRunning, carConnected, connection),
                connection = connection,
                onOpenNearby = onOpenNearby,
                showSupportBanner = showSupportBanner,
                onOpenSupport = onOpenSupport,
            )
        }
        if (landscape) {
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = Dash.Space.lg),
                horizontalArrangement = Arrangement.spacedBy(Dash.Space.lg),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, content = statusPane)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = Dash.Space.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = controlPane,
                )
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = Dash.Space.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = statusPane,
            )
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Dash.Space.lg).padding(bottom = Dash.Space.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = controlPane,
            )
        }
    }
}

/** "AA Bridge+ • Live", the car and version, and the settings button. */
@Composable
private fun HomeHeader(state: HomeState, connection: ConnectionSnapshot, onOpenSettings: () -> Unit) {
    val (pill, pillColor) = when (state) {
        HomeState.NEEDS_TAP, HomeState.NOT_FOUND, HomeState.WIFI_OFF -> R.string.home_pill_offline to Dash.Orange
        HomeState.READY -> R.string.home_pill_ready to Dash.Muted
        HomeState.SEARCHING, HomeState.CONNECTING, HomeState.WAITING_HOTSPOT -> R.string.home_pill_connecting to Dash.Teal
        HomeState.CONNECTED -> R.string.home_pill_live to Dash.AccentAlt
    }
    val carLabel = connection.carName ?: AppSettings.wirelessCar(LocalContext.current)?.name ?: AppSettings.carName(LocalContext.current)
    Row(
        Modifier.fillMaxWidth().padding(start = Dash.Space.lg, end = Dash.Space.md, top = Dash.Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_brand), color = Dash.Text, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(10.dp))
                StatusPill(stringResource(pill), pillColor)
            }
            Text(
                "$carLabel · v${BuildConfig.VERSION_NAME}",
                color = Dash.Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        RoundIconButton(rememberVectorPainter(Icons.Rounded.Settings), stringResource(R.string.settings), onOpenSettings)
    }
}

/** The dial and status text for the current connection state. */
@Composable
private fun ColumnScope.HomeStatus(state: HomeState, tone: Tone, connection: ConnectionSnapshot) {
    val context = LocalContext.current
    val carName = connection.carName ?: AppSettings.wirelessCar(context)?.name ?: AppSettings.carName(context)
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val dial = minOf(maxHeight, maxWidth * 0.78f, 264.dp)
        if (dial >= 96.dp) HeroRing(
            tone = tone,
            icon = when (state) {
                HomeState.NEEDS_TAP -> painterResource(R.drawable.ic_power)
                HomeState.NOT_FOUND, HomeState.WIFI_OFF -> rememberVectorPainter(Icons.Rounded.Warning)
                else -> painterResource(R.drawable.ic_car)
            },
            label = stringResource(
                when (state) {
                    HomeState.READY -> R.string.ring_ready
                    HomeState.SEARCHING, HomeState.CONNECTING, HomeState.WAITING_HOTSPOT -> R.string.ring_connecting
                    HomeState.CONNECTED -> R.string.ring_connected
                    HomeState.NEEDS_TAP -> R.string.ring_needs_tap
                    HomeState.NOT_FOUND -> R.string.ring_not_found
                    HomeState.WIFI_OFF -> R.string.ring_wifi_off
                },
            ),
            caption = if (state == HomeState.NEEDS_TAP) stringResource(R.string.hero_tap) else null,
            progress = when (state) {
                HomeState.NEEDS_TAP -> 1f / 3
                HomeState.READY, HomeState.NOT_FOUND, HomeState.WIFI_OFF -> 2f / 3
                else -> 0f
            },
            spinning = state == HomeState.SEARCHING || state == HomeState.CONNECTING || state == HomeState.WAITING_HOTSPOT,
            pulse = when (state) {
                HomeState.NEEDS_TAP -> Pulse.INVITE
                HomeState.READY -> Pulse.CALM
                HomeState.SEARCHING, HomeState.CONNECTING, HomeState.WAITING_HOTSPOT -> Pulse.SEARCH
                HomeState.NOT_FOUND, HomeState.WIFI_OFF -> Pulse.WARN
                HomeState.CONNECTED -> Pulse.LIVE
            },
            done = state == HomeState.CONNECTED,
            size = dial,
        )
    }
    Spacer(Modifier.height(Dash.Space.md))
    val title = when (state) {
        HomeState.READY -> stringResource(R.string.home_ready_title)
        HomeState.NEEDS_TAP -> stringResource(R.string.home_needs_tap_title)
        HomeState.CONNECTED -> stringResource(R.string.ring_connected)
        HomeState.SEARCHING, HomeState.CONNECTING -> stringResource(R.string.home_connecting_title)
        HomeState.WAITING_HOTSPOT -> stringResource(R.string.home_hotspot_waiting_title)
        HomeState.NOT_FOUND -> stringResource(
            if (connection.wireless == WirelessPhase.FAILED) R.string.home_failed_title else R.string.home_not_found_title,
            carName,
        )
        HomeState.WIFI_OFF -> stringResource(R.string.home_wifi_off_title)
    }
    val subtitle = when (state) {
        HomeState.NEEDS_TAP -> stringResource(R.string.home_step_of, 1, stringResource(R.string.home_step_server_off))
        HomeState.READY -> stringResource(R.string.home_ready_body)
        HomeState.SEARCHING -> stringResource(R.string.home_searching_body)
        HomeState.CONNECTING -> stringResource(R.string.home_connecting_body)
        HomeState.WIFI_OFF -> stringResource(R.string.home_wifi_off_body)
        HomeState.NOT_FOUND -> stringResource(R.string.home_not_found_body)
        HomeState.WAITING_HOTSPOT -> when {
            connection.waitingOn == WaitingOn.SHARED_NETWORK -> stringResource(R.string.home_shared_waiting_body)
            connection.hotspotStatus == HotspotStatus.SEARCHING -> stringResource(R.string.home_hotspot_searching)
            connection.hotspotStatus == HotspotStatus.GREETED -> stringResource(R.string.home_hotspot_greeted)
            connection.hotspotStatus == HotspotStatus.NOT_FOUND -> stringResource(R.string.home_hotspot_not_found)
            else -> stringResource(R.string.home_step_of, 3, stringResource(R.string.home_step_waiting))
        }
        HomeState.CONNECTED -> stringResource(R.string.home_connected_on, carName)
    }
    Text(title, style = MaterialTheme.typography.headlineMedium, color = Dash.Text, textAlign = TextAlign.Center)
    Spacer(Modifier.height(Dash.Space.sm))
    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Dash.Muted, textAlign = TextAlign.Center)
    if (state == HomeState.WAITING_HOTSPOT) {
        connection.hotspotAddress?.let {
            Spacer(Modifier.height(Dash.Space.xs))
            Text(stringResource(R.string.home_hotspot_address, it), style = MaterialTheme.typography.bodySmall, color = Dash.Muted, textAlign = TextAlign.Center)
        }
    }
    if (state == HomeState.READY || state == HomeState.NOT_FOUND) {
        Spacer(Modifier.height(Dash.Space.md))
        InfoNote(painterResource(R.drawable.ic_usb), stringResource(R.string.home_usb_short))
    }
    if (state == HomeState.CONNECTED) {
        val turn = connection.nextTurn
        val song = connection.nowPlaying
        when {
            turn?.road != null || turn?.distance != null -> {
                Spacer(Modifier.height(Dash.Space.lg))
                NowPlayingPill(rememberVectorPainter(Icons.Rounded.Place), turn.road ?: turn.distance ?: "", turn.distance.takeIf { turn.road != null }, playing = false, bars = false)
            }
            song != null && (song.title != null || song.artist != null) -> {
                Spacer(Modifier.height(Dash.Space.lg))
                NowPlayingPill(painterResource(R.drawable.ic_music_note), song.title ?: song.artist ?: "", song.artist.takeIf { song.title != null }, song.playing)
            }
        }
    }
    Spacer(Modifier.height(Dash.Space.md))
}

/** Server → Link → Car step track. */
@Composable
private fun homeSteps(state: HomeState, serverRunning: Boolean, carConnected: Boolean, connection: ConnectionSnapshot): List<Step> {
    val usb = connection.link == CarLink.CABLE
    val hotspot = connection.link == CarLink.HOTSPOT || state == HomeState.WAITING_HOTSPOT
    val greeted = state == HomeState.WAITING_HOTSPOT && connection.hotspotStatus == HotspotStatus.GREETED
    val server = when {
        serverRunning -> Step(painterResource(R.drawable.ic_server), stringResource(R.string.tile_server), stringResource(R.string.step_running), StepState.DONE)
        else -> Step(painterResource(R.drawable.ic_server), stringResource(R.string.tile_server), stringResource(R.string.step_off), StepState.ACTIVE)
    }
    val linkIcon = painterResource(if (usb) R.drawable.ic_usb else R.drawable.ic_wifi)
    val linkName = stringResource(
        when {
            usb -> R.string.tile_usb
            hotspot -> R.string.tile_hotspot
            else -> R.string.tile_link
        },
    )
    val link = when {
        carConnected -> Step(linkIcon, linkName, stringResource(if (usb) R.string.step_cable else R.string.step_linked), StepState.DONE)
        greeted -> Step(linkIcon, linkName, stringResource(R.string.step_linked), StepState.DONE)
        state == HomeState.SEARCHING || state == HomeState.CONNECTING || state == HomeState.WAITING_HOTSPOT ->
            Step(linkIcon, linkName, stringResource(R.string.step_searching), StepState.ACTIVE)
        state == HomeState.READY || state == HomeState.NOT_FOUND || state == HomeState.WIFI_OFF ->
            Step(linkIcon, linkName, stringResource(R.string.step_waiting), StepState.ACTIVE)
        else -> Step(linkIcon, linkName, stringResource(R.string.step_waiting), StepState.PENDING)
    }
    val car = when {
        carConnected -> Step(painterResource(R.drawable.ic_car), stringResource(R.string.tile_car), stringResource(R.string.step_online), StepState.DONE)
        greeted -> Step(painterResource(R.drawable.ic_car), stringResource(R.string.tile_car), stringResource(R.string.step_waiting), StepState.ACTIVE)
        else -> Step(painterResource(R.drawable.ic_car), stringResource(R.string.tile_car), stringResource(R.string.step_waiting), StepState.PENDING)
    }
    return listOf(server, link, car)
}

/** Step track, primary actions (including YouTube when connected & USB cable fallback), and footer links. */
@Composable
private fun HomeControls(
    state: HomeState,
    tone: Tone,
    steps: List<Step>,
    connection: ConnectionSnapshot,
    onOpenNearby: () -> Unit,
    showSupportBanner: Boolean,
    onOpenSupport: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val idle = state == HomeState.READY || state == HomeState.NOT_FOUND
    StepTrack(steps, tone, Modifier.padding(horizontal = Dash.Space.sm))
    Spacer(Modifier.height(Dash.Space.md))
    if (idle) {
        var quality by remember { mutableStateOf(AppSettings.quality(context)) }
        SegmentedPicker(
            listOf(Segment(null, stringResource(R.string.quality_smooth)), Segment(null, stringResource(R.string.quality_clear))),
            selected = if (quality == AppSettings.Quality.SMOOTH) 0 else 1,
            onSelect = { i ->
                quality = if (i == 0) AppSettings.Quality.SMOOTH else AppSettings.Quality.CLEAR
                AppSettings.setQuality(context, quality)
            },
            height = 46.dp,
        )
        Spacer(Modifier.height(Dash.Space.md))
    } else {
        Spacer(Modifier.height(Dash.Space.sm))
    }

    when (state) {
        HomeState.NEEDS_TAP -> GradientButton(stringResource(R.string.open_aa), Tone.Alert, Dash.OnAmber, painterResource(R.drawable.ic_open_in_new)) {
            AndroidAutoServer.openSettings(context)
        }
        HomeState.WIFI_OFF -> GradientButton(stringResource(R.string.home_wifi_settings), Tone.Alert, Dash.OnAmber) {
            context.startActivity(Intent(Settings.Panel.ACTION_WIFI))
        }
        HomeState.READY -> GradientButton(stringResource(R.string.home_connect_wireless), Tone.Live, Dash.OnAccent) {
            if (!tryStartUsbCable(context)) onOpenNearby()
        }
        HomeState.SEARCHING, HomeState.CONNECTING -> GlassButton(stringResource(R.string.home_use_another_car), Dash.Teal) {
            onOpenNearby()
        }
        HomeState.WAITING_HOTSPOT -> GlassButton(stringResource(R.string.home_disconnect), Dash.Orange, painterResource(R.drawable.ic_link_off)) {
            stopLink(context)
        }
        HomeState.NOT_FOUND -> GradientButton(stringResource(R.string.home_try_again), Tone.Alert, Dash.OnAmber) {
            retryWireless(context, connection)
        }
        HomeState.CONNECTED -> {
            // Preserve the fullscreen YouTube WebView trigger when connected.
            GradientButton(stringResource(R.string.home_open_youtube), Tone.Live, Dash.OnAccent, painterResource(R.drawable.ic_open_in_new)) {
                CarDisplay.openBrowserOnActive()
            }
            if (connection.link == CarLink.WIRELESS || connection.link == CarLink.HOTSPOT) {
                Spacer(Modifier.height(Dash.Space.sm))
                GlassButton(stringResource(R.string.home_disconnect), Dash.Orange, painterResource(R.drawable.ic_link_off)) {
                    stopLink(context)
                }
            }
        }
    }

    Row(Modifier.padding(top = Dash.Space.xs), horizontalArrangement = Arrangement.Center) {
        if (idle) {
            FooterLink(painterResource(R.drawable.ic_usb), stringResource(R.string.step_cable)) {
                if (!tryStartUsbCable(context)) {
                    Toast.makeText(context, R.string.home_usb_short, Toast.LENGTH_SHORT).show()
                }
            }
            FooterLink(painterResource(R.drawable.ic_wifi), stringResource(R.string.tile_hotspot)) { startHotspot(context) }
        }
        if (state == HomeState.WAITING_HOTSPOT) {
            FooterLink(painterResource(R.drawable.ic_wifi), stringResource(R.string.home_hotspot_settings)) { openHotspotSettings(context) }
        }
        FooterLink(rememberVectorPainter(Icons.AutoMirrored.Rounded.Send), stringResource(R.string.home_send_logs)) { shareLogs(context, scope) }
    }
    if (showSupportBanner && state == HomeState.READY) {
        DashLink(stringResource(R.string.support_banner), onClick = onOpenSupport)
    }
}

private fun openHotspotSettings(context: Context) {
    val tether = Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
    runCatching { context.startActivity(tether) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
}

private fun shareLogs(context: Context, scope: kotlinx.coroutines.CoroutineScope) {
    scope.launch {
        runCatching { withContext(Dispatchers.IO) { DiagnosticLogger(context, "app").shareAllLogsIntent() } }
            .onSuccess { context.startActivity(Intent.createChooser(it, null)) }
            .onFailure { Toast.makeText(context, it.toString(), Toast.LENGTH_LONG).show() }
    }
}

/** Zips the logs and opens the share sheet, used on Setup and Support screens. */
@Composable
fun SendLogsLink() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Spacer(Modifier.height(4.dp))
    DashLink(stringResource(R.string.home_send_logs), onClick = { shareLogs(context, scope) })
}

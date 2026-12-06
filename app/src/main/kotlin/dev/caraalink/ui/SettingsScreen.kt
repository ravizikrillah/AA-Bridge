package dev.caraalink.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.caraalink.BuildConfig
import dev.caraalink.R
import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.SettingsActivity
import dev.caraalink.ui.theme.Dash
import dev.caraalink.update.UpdateChecker

/** Page with a back arrow and a title; Settings, Help and About share it. */
@Composable
fun SubScreen(title: String, onBack: () -> Unit, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize().dashGlow(Dash.GlowIdle), color = Color.Transparent, contentColor = Dash.Text) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = Dash.Accent) }
                Spacer(Modifier.width(4.dp))
                Text(title.uppercase(), color = Dash.Accent, style = MaterialTheme.typography.labelMedium)
            }
            // Rows stay a readable width on a wide (landscape) screen instead of running edge to edge.
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 640.dp)
                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                content = content,
            )
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onAbout: () -> Unit,
    onSupport: () -> Unit,
    onLogs: () -> Unit = {},
    onRunSetup: () -> Unit = {},
    onCustomize: () -> Unit = {},
    onGuide: (Guide) -> Unit = {},
) {
    val context = LocalContext.current
    var langDialog by remember { mutableStateOf(false) }
    var carNameDialog by remember { mutableStateOf(false) }
    var carName by remember { mutableStateOf(AppSettings.carName(context)) }
    SubScreen(stringResource(R.string.settings), onBack) {
        StatusCard(carName)
        WirelessCarRow()

        GroupLabel(R.string.settings_group_guides)
        DashGroup {
            SettingsRow(painterResource(R.drawable.ic_wifi), stringResource(R.string.guide_connect), stringResource(R.string.guide_connect_hint)) {
                onGuide(Guide.CONNECT)
            }
            SettingsRow(rememberVectorPainter(Icons.Rounded.PlayArrow), stringResource(R.string.guide_fermata), stringResource(R.string.guide_fermata_hint)) {
                onGuide(Guide.FERMATA)
            }
            SettingsRow(painterResource(R.drawable.ic_radio), stringResource(R.string.guide_radio), stringResource(R.string.guide_radio_hint)) {
                onGuide(Guide.RADIO)
            }
            SettingsRow(painterResource(R.drawable.ic_help), stringResource(R.string.guide_faq), stringResource(R.string.guide_faq_hint)) {
                onGuide(Guide.FAQ)
            }
        }

        GroupLabel(R.string.settings_group_custom)
        DashGroup {
            SettingsRow(painterResource(R.drawable.ic_car), stringResource(R.string.look_title), stringResource(R.string.look_row_hint), onClick = onCustomize)
            SettingsRow(painterResource(R.drawable.ic_car), stringResource(R.string.settings_car_name), carName) {
                carNameDialog = true
            }
            SettingsRow(painterResource(R.drawable.ic_tune), stringResource(R.string.settings_advanced), stringResource(R.string.settings_advanced_hint)) {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            }
        }

        GroupLabel(R.string.settings_group_app)
        DashGroup {
            var autoOn by remember { mutableStateOf(AppSettings.autoConnect(context)) }
            val autoName = AppSettings.autoConnectName(context)
            SettingsRow(
                painterResource(R.drawable.ic_car),
                if (autoOn && autoName != null) stringResource(R.string.settings_autoconnect_on, autoName) else stringResource(R.string.settings_autoconnect),
                stringResource(R.string.settings_autoconnect_hint),
            ) {
                if (autoOn) {
                    dev.caraalink.settings.disableAutoConnect(context)
                    autoOn = false
                } else if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, context.getString(R.string.autoconnect_need_13), Toast.LENGTH_LONG).show()
                } else {
                    context.startActivity(Intent(context, dev.caraalink.settings.CompanionSetupActivity::class.java))
                }
            }
            var shizukuStatus by remember { mutableStateOf(dev.caraalink.aa.HeadUnitAutoStart.status(context)) }
            DisposableEffect(Unit) {
                val listener = rikka.shizuku.Shizuku.OnRequestPermissionResultListener { code, _ ->
                    if (code == dev.caraalink.aa.HeadUnitAutoStart.PERMISSION_REQUEST_CODE) {
                        shizukuStatus = dev.caraalink.aa.HeadUnitAutoStart.status(context)
                    }
                }
                rikka.shizuku.Shizuku.addRequestPermissionResultListener(listener)
                onDispose { rikka.shizuku.Shizuku.removeRequestPermissionResultListener(listener) }
            }
            val shizukuSub = when (shizukuStatus) {
                dev.caraalink.aa.HeadUnitAutoStart.Status.OFF -> R.string.shizuku_status_off
                dev.caraalink.aa.HeadUnitAutoStart.Status.NO_ANDROID_AUTO -> R.string.shizuku_status_no_aa
                dev.caraalink.aa.HeadUnitAutoStart.Status.SHIZUKU_NOT_RUNNING -> R.string.shizuku_status_not_running
                dev.caraalink.aa.HeadUnitAutoStart.Status.SHIZUKU_TOO_OLD -> R.string.shizuku_status_too_old
                dev.caraalink.aa.HeadUnitAutoStart.Status.NEEDS_PERMISSION -> R.string.shizuku_status_needs_permission
                dev.caraalink.aa.HeadUnitAutoStart.Status.READY -> R.string.shizuku_status_ready
            }
            SettingsRow(
                painterResource(R.drawable.ic_server),
                stringResource(R.string.settings_shizuku),
                stringResource(shizukuSub),
            ) {
                if (shizukuStatus == dev.caraalink.aa.HeadUnitAutoStart.Status.NEEDS_PERMISSION) {
                    dev.caraalink.aa.HeadUnitAutoStart.requestPermission()
                } else {
                    val next = !AppSettings.shizukuAutoStart(context)
                    AppSettings.setShizukuAutoStart(context, next)
                    if (next) dev.caraalink.aa.HeadUnitAutoStart.requestPermission()
                }
                shizukuStatus = dev.caraalink.aa.HeadUnitAutoStart.status(context)
            }
            SettingsRow(painterResource(R.drawable.ic_language), stringResource(R.string.settings_language), stringResource(R.string.settings_language_hint)) {
                langDialog = true
            }
            SettingsRow(rememberVectorPainter(Icons.Rounded.Refresh), stringResource(R.string.settings_updates), stringResource(R.string.settings_updates_hint)) {
                UpdateChecker.checkNow(context, manual = true)
            }
            SettingsRow(rememberVectorPainter(Icons.Rounded.Build), stringResource(R.string.help_setup_again), stringResource(R.string.settings_setup_hint)) {
                AppSettings.setSetupComplete(context, false)
                AppSettings.setDevModeConfirmed(context, false)
                onRunSetup()
            }
            SettingsRow(rememberVectorPainter(Icons.AutoMirrored.Rounded.List), stringResource(R.string.settings_logs), stringResource(R.string.settings_logs_hint), onClick = onLogs)
            SettingsRow(painterResource(R.drawable.ic_share), stringResource(R.string.settings_share), stringResource(R.string.settings_share_hint)) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_text))
                context.startActivity(Intent.createChooser(send, context.getString(R.string.settings_share)))
            }
            SettingsRow(painterResource(R.drawable.ic_coffee), stringResource(R.string.support_action), stringResource(R.string.support_if_helped), onClick = onSupport)
            SettingsRow(rememberVectorPainter(Icons.Rounded.Info), stringResource(R.string.settings_about), stringResource(R.string.settings_about_hint), onClick = onAbout)
        }
        if (langDialog) LanguageDialog(onDismiss = { langDialog = false })
        if (carNameDialog) CarNameDialog(
            initial = carName,
            onSave = {
                AppSettings.setCarName(context, it)
                carName = AppSettings.carName(context)
                carNameDialog = false
            },
            onDismiss = { carNameDialog = false },
        )
        Byline(Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
    }
}

/** The app at a glance: brand, car name, and version. */
@Composable
private fun StatusCard(carName: String) {
    val context = LocalContext.current
    val carLabel = AppSettings.wirelessCar(context)?.name ?: carName
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Dash.GlowAccent, Dash.Tile)))
            .border(1.dp, Dash.Accent.copy(alpha = 0.35f), shape)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Dash.Accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_car), contentDescription = null, tint = Dash.Accent, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_brand), color = Dash.Text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                "$carLabel · v${BuildConfig.VERSION_NAME}",
                color = Dash.Muted,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The remembered car, with Forget; hidden when there is none. */
@Composable
private fun WirelessCarRow() {
    val context = LocalContext.current
    var car by remember { mutableStateOf(AppSettings.wirelessCar(context)) }
    val name = car?.name ?: return
    DashGroup {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(stringResource(R.string.settings_wireless_car), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold) },
            supportingContent = { Text(name, color = Dash.Muted) },
            leadingContent = {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Dash.Accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_car), contentDescription = null, tint = Dash.Accent, modifier = Modifier.size(22.dp))
                }
            },
            trailingContent = {
                TextButton(onClick = {
                    AppSettings.setWirelessCar(context, null)
                    car = null
                }) { Text(stringResource(R.string.settings_forget), fontWeight = FontWeight.Bold, color = Dash.Accent) }
            },
        )
    }
}

@Composable
private fun GroupLabel(text: Int) {
    Text(
        stringResource(text).uppercase(),
        color = Dash.Muted,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** A dashboard tile holding a few rows. */
@Composable
private fun DashGroup(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(shape).background(Dash.Tile).border(1.dp, Dash.TileBorder, shape),
        content = content,
    )
}

/** Icon in a tinted badge, title, a line of what is inside, and a chevron. */
@Composable
private fun SettingsRow(icon: Painter, label: String, supporting: String? = null, onClick: () -> Unit) {
    // Each label reads in its own script's direction (the support row is Arabic on every phone) but stays on the list's side.
    val side = if (LocalLayoutDirection.current == LayoutDirection.Ltr) TextAlign.Left else TextAlign.Right
    val own = TextStyle(textDirection = TextDirection.Content, textAlign = side)
    ListItem(
        headlineContent = { Text(label, style = MaterialTheme.typography.bodyLarge.merge(own), fontWeight = FontWeight.SemiBold) },
        supportingContent = supporting?.let { { Text(it, color = Dash.Muted, style = LocalTextStyle.current.merge(own)) } },
        leadingContent = {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Dash.Accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Dash.Accent, modifier = Modifier.size(22.dp))
            }
        },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Dash.Muted) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = AppSettings.appLang(context)
    val options = listOf("system" to R.string.lang_system, "in" to R.string.lang_in, "en" to R.string.lang_en)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            Column {
                options.forEach { (tag, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (tag != current) {
                                    AppSettings.setAppLang(context, tag)
                                    (context as? android.app.Activity)?.recreate()
                                }
                                onDismiss()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = tag == current, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(label))
                    }
                }
            }
        },
    )
}

@Composable
private fun CarNameDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_car_name)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = { Text("Suzuki XL7") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

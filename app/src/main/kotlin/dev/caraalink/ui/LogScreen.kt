package dev.caraalink.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.caraalink.R
import dev.caraalink.diagnostics.DiagnosticLogger
import dev.caraalink.ui.theme.Dash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAIL_LINES = 500

enum class LogFilter { ALL, PROBLEMS, ANDROID_AUTO, CAR }

private val problemWords = Regex("fail|error|exception|fatal|timeout|refus|reject", RegexOption.IGNORE_CASE)
private val noise = Regex("failed lock verification")

private fun LogFilter.matches(line: String): Boolean = when (this) {
    LogFilter.ALL -> true
    LogFilter.PROBLEMS -> problemWords.containsMatchIn(line) && !noise.containsMatchIn(line)
    LogFilter.ANDROID_AUTO -> line.contains("[aa-")
    LogFilter.CAR -> line.contains("[car-") || line.contains("[wireless]") || line.contains("[phone]")
}

@Composable
fun LogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val logger = remember { DiagnosticLogger(context, "app") }
    var lines by remember { mutableStateOf<List<String>?>(null) }
    var filter by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        lines = withContext(Dispatchers.IO) {
            val file = logger.latestLogFile()
            if (!file.exists()) emptyList()
            else file.readLines().takeLast(TAIL_LINES).asReversed()
        }
    }

    val shown = lines?.filter { LogFilter.entries[filter].matches(it) }.orEmpty()
    SubScreen(stringResource(R.string.logs_title), onBack, scroll = false) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Dash.Space.md, vertical = Dash.Space.sm)) {
            item(key = "controls") {
                val labels = listOf(
                    stringResource(R.string.logs_filter_all),
                    stringResource(R.string.logs_filter_problems),
                    stringResource(R.string.logs_filter_aa),
                    stringResource(R.string.logs_filter_car),
                )
                ChoiceRow(labels, filter, { filter = it }, Modifier.padding(bottom = Dash.Space.sm))
                Row(Modifier.fillMaxWidth().padding(bottom = Dash.Space.md), horizontalArrangement = Arrangement.spacedBy(Dash.Space.sm)) {
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                        GlowButton(
                            stringResource(R.string.home_send_logs),
                            onClick = {
                                scope.launch {
                                    runCatching { withContext(Dispatchers.IO) { logger.shareAllLogsIntent() } }
                                        .onSuccess { context.startActivity(Intent.createChooser(it, null)) }
                                        .onFailure { Toast.makeText(context, it.toString(), Toast.LENGTH_LONG).show() }
                                }
                            },
                        )
                    }
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                        GlassButton(
                            stringResource(R.string.logs_clear),
                            Dash.Orange,
                        ) {
                            scope.launch {
                                withContext(Dispatchers.IO) { DiagnosticLogger.clearAll(context) }
                                reload++
                                Toast.makeText(context, R.string.logs_cleared, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            if (lines != null && shown.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.logs_empty),
                        color = Dash.Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(Dash.Space.md),
                    )
                }
            } else {
                itemsIndexed(shown, key = { idx, _ -> idx }) { _, line ->
                    SelectionContainer {
                        Text(
                            line,
                            color = Dash.Text,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(Dash.Tile)
                                .border(1.dp, Dash.TileBorder, MaterialTheme.shapes.small)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

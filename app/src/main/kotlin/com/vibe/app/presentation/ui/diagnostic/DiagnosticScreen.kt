package com.vibe.app.presentation.ui.diagnostic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibe.app.R
import com.vibe.app.data.model.LogLevel
import com.vibe.app.presentation.common.formatBytes
import com.vibe.app.presentation.common.shareExportedFile
import com.vibe.app.presentation.theme.JetBrainsMonoFontFamily
import com.vibe.app.presentation.theme.StatusError
import com.vibe.app.presentation.theme.StatusSuccess
import com.vibe.app.presentation.theme.StatusWarning
import com.vibe.app.presentation.ui.main.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticScreen(
    projectId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenFiles: () -> Unit
) {
    val context = LocalContext.current
    val latestReport by remember(projectId) { viewModel.observeLatestBuild(projectId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val outcome = remember(latestReport) { latestReport?.let { viewModel.parseOutcome(it) } }
    var levelFilter by remember { mutableStateOf<LogLevel?>(null) }

    val filteredLogs = remember(outcome, levelFilter) {
        val logs = outcome?.logs.orEmpty()
        if (levelFilter == null) logs else logs.filter { it.level == levelFilter }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Build Diagnostics", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenFiles) {
                        Icon(Icons.Default.FolderOpen, contentDescription = stringResource(R.string.cd_open_files))
                    }
                    IconButton(
                        onClick = { viewModel.runBuild(projectId) },
                        modifier = Modifier.testTag("diag_rebuild_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.cd_run_build), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (outcome == null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No build report yet", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(onClick = { viewModel.runBuild(projectId) }) {
                                    Text("Run Validation & ZIP")
                                }
                            }
                        }
                    }
                } else {
                    item {
                        val accent = if (outcome.success) StatusSuccess else StatusError
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = accent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (outcome.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = accent
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (outcome.success) "Validation Passed (No APK Built)" else "Validation Failed",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = accent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text("${outcome.totalDurationMs} ms", style = MaterialTheme.typography.labelSmall)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "${outcome.resourceFilesCount} XML • ${outcome.javaFilesCount} Java • ${outcome.rSymbolsCount} R symbols",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!outcome.sha256Checksum.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "ZIP: ${formatBytes(outcome.packageSizeBytes)} • SHA-256 ${outcome.sha256Checksum.take(18)}… (checksum only)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    stringResource(R.string.paste_build_help_apk),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (outcome.success) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { shareExportedFile(context, outcome.packagePath) },
                                        modifier = Modifier.testTag("export_zip_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.paste_build_export_zip))
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("Pipeline Stages", style = MaterialTheme.typography.titleMedium)
                    }

                    items(outcome.stages) { stage ->
                        val color = if (stage.success) StatusSuccess else StatusError
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (stage.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stage.stage.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stage.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${stage.durationMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Logs (${filteredLogs.size})", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = levelFilter == null,
                                        onClick = { levelFilter = null },
                                        label = { Text("All") }
                                    )
                                }
                                items(LogLevel.entries) { lvl ->
                                    FilterChip(
                                        selected = levelFilter == lvl,
                                        onClick = { levelFilter = if (levelFilter == lvl) null else lvl },
                                        label = { Text(lvl.name) }
                                    )
                                }
                            }
                        }
                    }

                    items(filteredLogs) { log ->
                        val logColor = when (log.level) {
                            LogLevel.ERROR -> StatusError
                            LogLevel.WARN -> StatusWarning
                            LogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    when (log.level) {
                                        LogLevel.ERROR -> Icons.Default.Error
                                        LogLevel.WARN -> Icons.Default.Warning
                                        LogLevel.INFO -> Icons.Default.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = logColor,
                                    modifier = Modifier.size(15.dp).padding(top = 2.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "[${log.stage.label}] ${log.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = logColor
                                    )
                                    if (!log.filePath.isNullOrBlank()) {
                                        Text(
                                            "${log.filePath}${log.lineNumber?.let { ":$it" }.orEmpty()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

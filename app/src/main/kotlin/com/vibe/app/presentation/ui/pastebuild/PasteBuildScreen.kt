package com.vibe.app.presentation.ui.pastebuild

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibe.app.R
import com.vibe.app.feature.pastebuild.ConflictPolicy
import com.vibe.app.feature.pastebuild.PasteFormat
import com.vibe.app.presentation.common.formatBytes
import com.vibe.app.presentation.common.shareExportedFile
import com.vibe.app.presentation.theme.JetBrainsMonoFontFamily
import com.vibe.app.presentation.theme.StatusError
import com.vibe.app.presentation.theme.StatusSuccess
import com.vibe.app.presentation.theme.StatusWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasteBuildScreen(
    viewModel: PasteBuildViewModel,
    onBack: () -> Unit,
    onOpenFiles: (Long) -> Unit,
    onOpenDiagnostics: (Long) -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showHelpDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusBanner) {
        state.statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusBanner()
        }
    }

    val conflictPaths = remember(state.conflicts) { state.conflicts.map { it.path }.toSet() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.paste_build_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stringResource(R.string.paste_build_offline_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusSuccess
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showHelpDialog = true },
                        modifier = Modifier.testTag("paste_build_help_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = stringResource(R.string.cd_paste_build_help))
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.OfflineBolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "Validation & ZIP Export Only (Offline)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Text(
                                stringResource(R.string.paste_build_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                stringResource(R.string.paste_build_limits_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Target workspace selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Target Workspace", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.selectedProjectId == null,
                                    onClick = { viewModel.selectProject(null) },
                                    label = { Text("+ New Project") },
                                    modifier = Modifier.testTag("paste_target_new")
                                )
                            }
                            items(projects, key = { it.id }) { proj ->
                                FilterChip(
                                    selected = state.selectedProjectId == proj.id,
                                    onClick = { viewModel.selectProject(proj.id) },
                                    label = { Text(proj.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("paste_target_${proj.id}")
                                )
                            }
                        }
                        if (state.selectedProjectId == null) {
                            OutlinedTextField(
                                value = state.newProjectName,
                                onValueChange = viewModel::onNewProjectNameChanged,
                                label = { Text("New Project Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("paste_new_project_name")
                            )
                        }
                    }
                }

                // Format chips + Input field
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Format", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = viewModel::loadSample,
                                modifier = Modifier.testTag("paste_load_sample_button")
                            ) {
                                Text("Sample")
                            }
                            if (state.rawInput.isNotEmpty()) {
                                IconButton(
                                    onClick = viewModel::clearInput,
                                    modifier = Modifier.testTag("paste_clear_button")
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_clear_paste))
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PasteFormat.entries) { fmt ->
                                val labelRes = when (fmt) {
                                    PasteFormat.AUTO -> R.string.paste_build_format_auto
                                    PasteFormat.PATH_DELIMITED -> R.string.paste_build_format_delimited
                                    PasteFormat.JSON_MANIFEST -> R.string.paste_build_format_json
                                }
                                FilterChip(
                                    selected = state.selectedFormat == fmt,
                                    onClick = { viewModel.onFormatChanged(fmt) },
                                    label = { Text(stringResource(labelRes)) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = state.rawInput,
                            onValueChange = viewModel::onInputChanged,
                            label = { Text(stringResource(R.string.paste_build_input_label)) },
                            placeholder = { Text(stringResource(R.string.paste_build_input_hint), fontFamily = JetBrainsMonoFontFamily) },
                            minLines = 7,
                            maxLines = 14,
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_build_input")
                        )
                    }
                }

                // Validation errors & warnings
                val parse = state.parseResult
                if (parse != null) {
                    if (parse.errors.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = StatusError.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth().testTag("paste_errors_card")
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Error, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            "${parse.errors.size} validation error(s) — apply blocked",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = StatusError
                                        )
                                    }
                                    parse.errors.forEach { issue ->
                                        Text(
                                            "• ${issue.message}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = StatusError
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (parse.warnings.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = StatusWarning.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    parse.warnings.forEach { warning ->
                                        Row(verticalAlignment = Alignment.Top) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Gradle detection & honest capability notice
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("paste_capability_card")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(parse.capability.headline, style = MaterialTheme.typography.titleSmall)
                                }
                                Text(
                                    parse.gradleInfo.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    parse.capability.explanation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Conflict policy when targeting an existing workspace
                    if (state.selectedProjectId != null && state.conflicts.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = StatusWarning.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        "${stringResource(R.string.paste_build_conflicts_title)} (${state.conflicts.size})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = state.conflictPolicy == ConflictPolicy.OVERWRITE,
                                            onClick = { viewModel.onConflictPolicyChanged(ConflictPolicy.OVERWRITE) },
                                            label = { Text(stringResource(R.string.paste_build_conflict_overwrite)) }
                                        )
                                        FilterChip(
                                            selected = state.conflictPolicy == ConflictPolicy.SKIP,
                                            onClick = { viewModel.onConflictPolicyChanged(ConflictPolicy.SKIP) },
                                            label = { Text(stringResource(R.string.paste_build_conflict_skip)) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Preview parsed files list
                    if (parse.files.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${stringResource(R.string.paste_build_preview_title)} (${parse.files.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${parse.detectedFormat.label} • ${formatBytes(parse.totalBytes.toLong())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(parse.files, key = { it.path }) { item ->
                            val isConflict = conflictPaths.contains(item.path)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isConflict) StatusWarning.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Code,
                                        contentDescription = null,
                                        tint = if (isConflict) StatusWarning else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.path,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${formatBytes(item.sizeBytes.toLong())} • ${if (isConflict) "Overwrites existing" else "New file"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isConflict) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Apply / Undo CTA buttons
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (state.selectedProjectId == null) viewModel.createWorkspaceAndApply()
                                    else viewModel.applyToSelectedProject()
                                },
                                enabled = parse.isValid && !state.isBusy,
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("paste_apply_button")
                            ) {
                                if (state.isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    if (state.selectedProjectId == null) stringResource(R.string.paste_build_new_workspace)
                                    else stringResource(R.string.paste_build_apply)
                                )
                            }

                            if (state.lastApplyResult?.snapshotKey != null && state.selectedProjectId != null) {
                                OutlinedButton(
                                    onClick = viewModel::undoLastApply,
                                    enabled = !state.isBusy,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("paste_undo_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.paste_build_undo))
                                }
                            }
                        }
                    }
                }

                // Workspace Validation & ZIP Export actions
                val activeProjectId = state.selectedProjectId
                if (activeProjectId != null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Workspace Actions", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = viewModel::runValidationAndZip,
                                        enabled = !state.isBusy,
                                        modifier = Modifier.weight(1f).testTag("paste_validate_zip_button")
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            state.activeBuildStage?.label ?: stringResource(R.string.paste_build_validate),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(onClick = { onOpenFiles(activeProjectId) }) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Files")
                                    }
                                }

                                val outcome = state.lastBuildOutcome
                                if (outcome != null) {
                                    val accent = if (outcome.success) StatusSuccess else StatusError
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = accent.copy(alpha = 0.1f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    if (outcome.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    if (outcome.success) {
                                                        "Validated & ZIP ready (${formatBytes(outcome.packageSizeBytes)}) — Not an APK"
                                                    } else {
                                                        "Validation failed (${outcome.stages.sumOf { it.errorCount }} error(s))"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = accent,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (outcome.success) {
                                                    OutlinedButton(
                                                        onClick = { shareExportedFile(context, outcome.packagePath, "Export Source ZIP") },
                                                        modifier = Modifier.testTag("paste_export_zip_button")
                                                    ) {
                                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(stringResource(R.string.paste_build_export_zip))
                                                    }
                                                }
                                                TextButton(onClick = { onOpenDiagnostics(activeProjectId) }) {
                                                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Diagnostics")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text(stringResource(R.string.paste_build_help_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.paste_build_help_validation), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.paste_build_help_zip), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.paste_build_help_apk), style = MaterialTheme.typography.bodySmall)
                    Text(
                        stringResource(R.string.paste_build_limits_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showHelpDialog = false }) { Text("Got it") }
            }
        )
    }
}

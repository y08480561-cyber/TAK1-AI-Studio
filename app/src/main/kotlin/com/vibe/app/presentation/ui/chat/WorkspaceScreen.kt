package com.vibe.app.presentation.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibe.app.R
import com.vibe.app.presentation.common.formatRelativeTime
import com.vibe.app.presentation.common.shareExportedFile
import com.vibe.app.presentation.theme.StatusError
import com.vibe.app.presentation.theme.StatusSuccess
import com.vibe.app.presentation.ui.main.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    projectId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenPasteBuild: () -> Unit,
    onOpenProviders: () -> Unit
) {
    val context = LocalContext.current
    val project by remember(projectId) { viewModel.observeProject(projectId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val snapshots by remember(projectId) { viewModel.observeSnapshots(projectId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val latestReport by remember(projectId) { viewModel.observeLatestBuild(projectId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val liveAgent by viewModel.liveAgentState.collectAsStateWithLifecycle()
    val activeBuildStage by viewModel.activeBuildStage.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var roomId by remember { mutableLongStateOf(0L) }
    LaunchedEffect(projectId, project?.name) {
        val name = project?.name ?: "Project"
        roomId = viewModel.getOrCreateRoomId(projectId, name)
    }

    val messages by remember(roomId) {
        if (roomId == 0L) kotlinx.coroutines.flow.flowOf(emptyList())
        else viewModel.observeMessages(roomId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showMemoSheet by remember { mutableStateOf(false) }
    var showSnapshotSheet by remember { mutableStateOf(false) }
    var memoText by remember { mutableStateOf("") }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val activePlatform = platforms.firstOrNull { it.id == settings.activePlatformId }
        ?: platforms.firstOrNull { it.isDefault }
        ?: platforms.firstOrNull()
    val activeModel = settings.activeModelId.ifBlank { activePlatform?.clientType?.defaultModel ?: "No model" }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            project?.name ?: "Workspace",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                activeBuildStage != null -> "Building: ${activeBuildStage?.label}…"
                                project?.lastBuildSuccess == true -> "Build passed • $activeModel"
                                project?.lastBuildSuccess == false -> "Build errors • $activeModel"
                                else -> activeModel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                project?.lastBuildSuccess == true -> StatusSuccess
                                project?.lastBuildSuccess == false -> StatusError
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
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
                        onClick = onOpenFiles,
                        modifier = Modifier.testTag("workspace_files_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = stringResource(R.string.cd_open_files))
                    }
                    IconButton(
                        onClick = { viewModel.runBuild(projectId) },
                        modifier = Modifier.testTag("workspace_build_button")
                    ) {
                        if (activeBuildStage != null) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.cd_run_build), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More actions")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Paste & Build") },
                                leadingIcon = { Icon(Icons.Default.ContentPasteGo, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onOpenPasteBuild()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Build Diagnostics") },
                                leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onOpenDiagnostics()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Project Memo") },
                                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showMemoSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Snapshots (${snapshots.size})") },
                                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showSnapshotSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Export ZIP Bundle") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    val outcome = latestReport?.let { viewModel.parseOutcome(it) }
                                    shareExportedFile(context, outcome?.packagePath)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("AI Providers") },
                                onClick = {
                                    showMenu = false
                                    onOpenProviders()
                                }
                            )
                            if (roomId != 0L && messages.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Clear Chat") },
                                    onClick = {
                                        showMenu = false
                                        viewModel.clearChat(roomId)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    AnimatedVisibility(visible = liveAgent.isRunning) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp, start = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Step ${liveAgent.currentStep}/${liveAgent.maxSteps} • ${liveAgent.statusText}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = { Text("Describe a UI change or feature…") },
                            maxLines = 4,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_prompt_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (liveAgent.isRunning) {
                            FilledIconButton(
                                onClick = { viewModel.stopAgent() },
                                modifier = Modifier.testTag("chat_stop_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.cd_stop_agent))
                            }
                        } else {
                            FilledIconButton(
                                onClick = {
                                    val prompt = inputText
                                    inputText = ""
                                    viewModel.sendAgentPrompt(projectId, roomId, prompt)
                                },
                                enabled = inputText.isNotBlank() && roomId != 0L,
                                modifier = Modifier.testTag("chat_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.cd_send_message))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                if (messages.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Ready to build ${project?.name ?: "your app"}",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Ask the agent to edit layouts, add Java interactions, change theme colors, or run the build pipeline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        val suggestions = listOf(
                            "Add a reset button and toast message",
                            "Update colors.xml to an emerald theme",
                            "Explain how MainActivity.java works",
                            "Run the build pipeline and check errors"
                        )
                        suggestions.forEach { prompt ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        if (roomId != 0L) {
                                            viewModel.sendAgentPrompt(projectId, roomId, prompt)
                                        }
                                    }
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatMessageItem(
                                message = msg,
                                onUndoSnapshot = { snapId ->
                                    snapshots.firstOrNull { it.id == snapId }?.let {
                                        viewModel.restoreSnapshot(projectId, it, roomId)
                                    }
                                },
                                onOpenProviders = onOpenProviders
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMemoSheet) {
        LaunchedEffect(projectId) { memoText = viewModel.readIntent(projectId) }
        ModalBottomSheet(onDismissRequest = { showMemoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Project Memo (intent.md)", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = memoText,
                    onValueChange = { memoText = it },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        viewModel.saveIntent(projectId, memoText)
                        showMemoSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Memo")
                }
            }
        }
    }

    if (showSnapshotSheet) {
        ModalBottomSheet(onDismissRequest = { showSnapshotSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Snapshot History", style = MaterialTheme.typography.headlineSmall)
                if (snapshots.isEmpty()) {
                    Text(
                        "No snapshots recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    snapshots.forEach { snap ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${snap.fileCount} files • ${formatRelativeTime(snap.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.restoreSnapshot(projectId, snap, roomId)
                                        showSnapshotSheet = false
                                    }
                                ) {
                                    Text("Restore")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

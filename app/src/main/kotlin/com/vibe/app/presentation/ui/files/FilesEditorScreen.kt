package com.vibe.app.presentation.ui.files

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibe.app.R
import com.vibe.app.data.model.WorkspaceFileEntry
import com.vibe.app.feature.project.UiPatternCatalog
import com.vibe.app.presentation.common.formatBytes
import com.vibe.app.presentation.theme.JetBrainsMonoFontFamily
import com.vibe.app.presentation.ui.chat.XmlWireframePreview
import com.vibe.app.presentation.ui.main.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesEditorScreen(
    projectId: Long,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var files by remember { mutableStateOf<List<WorkspaceFileEntry>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("All") }
    var activeFile by remember { mutableStateOf<WorkspaceFileEntry?>(null) }
    var editorText by remember { mutableStateOf("") }
    var isDirty by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var showPatternsSheet by remember { mutableStateOf(false) }
    var showAddFileDialog by remember { mutableStateOf(false) }
    var newFilePath by remember { mutableStateOf("src/main/res/layout/custom_view.xml") }

    suspend fun refreshFiles() {
        files = viewModel.loadWorkspaceFiles(projectId)
    }

    LaunchedEffect(projectId) {
        refreshFiles()
    }

    val categories = remember(files) {
        listOf("All") + files.map { it.category }.distinct().sorted()
    }
    val visibleFiles = remember(files, selectedCategory) {
        if (selectedCategory == "All") files else files.filter { it.category == selectedCategory }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            activeFile?.name ?: "Project Files",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            activeFile?.relativePath ?: "${files.size} workspace files",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeFile != null) {
                            activeFile = null
                            showPreview = false
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (activeFile != null) {
                        if (activeFile!!.relativePath.contains("/layout/")) {
                            IconButton(
                                onClick = { showPatternsSheet = true },
                                modifier = Modifier.testTag("insert_pattern_button")
                            ) {
                                Icon(Icons.Default.Widgets, contentDescription = "Insert UI pattern")
                            }
                            IconButton(
                                onClick = { showPreview = !showPreview },
                                modifier = Modifier.testTag("toggle_xml_preview_button")
                            ) {
                                Icon(
                                    Icons.Default.Visibility,
                                    contentDescription = stringResource(R.string.cd_toggle_preview),
                                    tint = if (showPreview) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val target = activeFile ?: return@IconButton
                                scope.launch {
                                    viewModel.writeWorkspaceFile(projectId, target.relativePath, editorText)
                                    isDirty = false
                                    refreshFiles()
                                    snackbarHostState.showSnackbar("Saved ${target.name}")
                                }
                            },
                            modifier = Modifier.testTag("save_file_button")
                        ) {
                            Icon(
                                Icons.Default.Save,
                                contentDescription = stringResource(R.string.cd_save_file),
                                tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = {
                                val target = activeFile ?: return@IconButton
                                scope.launch {
                                    if (isDirty) {
                                        viewModel.writeWorkspaceFile(projectId, target.relativePath, editorText)
                                        isDirty = false
                                        refreshFiles()
                                    }
                                    viewModel.runBuild(projectId) { onOpenDiagnostics() }
                                }
                            }
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.cd_run_build), tint = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        IconButton(
                            onClick = { showAddFileDialog = true },
                            modifier = Modifier.testTag("add_file_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_file))
                        }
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
            if (activeFile == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categories) { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category) }
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(visibleFiles, key = { it.relativePath }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            editorText = viewModel.readWorkspaceFile(projectId, entry.relativePath)
                                            isDirty = false
                                            showPreview = false
                                            activeFile = entry
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Code,
                                        contentDescription = null,
                                        tint = if (entry.isXml) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            entry.relativePath,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        formatBytes(entry.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                viewModel.deleteWorkspaceFile(projectId, entry.relativePath)
                                                refreshFiles()
                                                snackbarHostState.showSnackbar("Deleted ${entry.name}")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete file",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 860.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    if (showPreview && activeFile!!.relativePath.contains("/layout/")) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(4.dp)
                        ) {
                            Text(
                                "Live XML Layout Wireframe",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            XmlWireframePreview(xmlContent = editorText)
                        }
                    } else {
                        OutlinedTextField(
                            value = editorText,
                            onValueChange = {
                                editorText = it
                                isDirty = true
                            },
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = 680.dp)
                                .testTag("code_editor_input")
                        )
                    }
                }
            }
        }
    }

    if (showPatternsSheet) {
        ModalBottomSheet(onDismissRequest = { showPatternsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Insert UI Pattern Block", style = MaterialTheme.typography.headlineSmall)
                UiPatternCatalog.patterns.forEach { pattern ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val insertIdx = editorText.lastIndexOf("</")
                                editorText = if (insertIdx > 0) {
                                    editorText.substring(0, insertIdx) + "\n" + pattern.xmlSnippet + "\n" + editorText.substring(insertIdx)
                                } else {
                                    editorText + "\n" + pattern.xmlSnippet
                                }
                                isDirty = true
                                showPatternsSheet = false
                            }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(pattern.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                pattern.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddFileDialog) {
        AlertDialog(
            onDismissRequest = { showAddFileDialog = false },
            title = { Text("Create Workspace File") },
            text = {
                OutlinedTextField(
                    value = newFilePath,
                    onValueChange = { newFilePath = it },
                    label = { Text("Relative path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val path = newFilePath.trim()
                        showAddFileDialog = false
                        if (path.isNotBlank()) {
                            scope.launch {
                                val starter = if (path.endsWith(".xml")) {
                                    """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical"
    android:padding="16dp">
</LinearLayout>"""
                                } else {
                                    "// New source file\n"
                                }
                                val entry = viewModel.writeWorkspaceFile(projectId, path, starter)
                                refreshFiles()
                                editorText = starter
                                activeFile = entry
                                isDirty = false
                            }
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFileDialog = false }) { Text("Cancel") }
            }
        )
    }
}

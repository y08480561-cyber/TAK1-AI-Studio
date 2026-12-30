package com.vibe.app.presentation.ui.setup

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibe.app.R
import com.vibe.app.data.model.ClientType
import com.vibe.app.presentation.ui.main.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    viewModel: MainViewModel,
    onFinished: () -> Unit
) {
    val platforms by viewModel.platforms.collectAsStateWithLifecycle()
    var step by remember { mutableIntStateOf(0) }
    var selectedType by remember { mutableStateOf(ClientType.GOOGLE) }
    var apiUrl by remember { mutableStateOf(selectedType.defaultBaseUrl) }
    var apiKey by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf(selectedType.defaultModel) }
    var showKey by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "TAK1 AI Studio Setup",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    if (step > 0) {
                        IconButton(onClick = { step-- }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                    }
                },
                actions = {
                    TextButton(
                        onClick = onFinished,
                        modifier = Modifier.testTag("setup_skip_button")
                    ) {
                        Text("Skip")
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 20.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(modifier = Modifier.height(20.dp))

                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.weight(1f),
                    label = "setup_step"
                ) { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (currentStep) {
                            0 -> {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                                    )
                                                )
                                            )
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Image(
                                            painter = painterResource(R.drawable.ic_vibe_launcher_art),
                                            contentDescription = stringResource(R.string.cd_app_logo),
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "TAK1 AI Studio",
                                            style = MaterialTheme.typography.headlineLarge
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Create, edit, snapshot, and validate native Java + XML Android projects right from your phone.",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                FeatureHighlightRow(
                                    icon = Icons.Default.Code,
                                    title = "Real Project Workspaces",
                                    subtitle = "Inspect and edit AndroidManifest.xml, Java sources, layouts, and resource values."
                                )
                                FeatureHighlightRow(
                                    icon = Icons.Default.Key,
                                    title = "Bring Your AI Provider",
                                    subtitle = "Connect OpenAI, Anthropic, Google Gemini, Qwen, or a local Ollama endpoint."
                                )
                                FeatureHighlightRow(
                                    icon = Icons.Default.RocketLaunch,
                                    title = "5-Stage Validation Pipeline",
                                    subtitle = "RESOURCE → COMPILE → DEX → PACKAGE → SIGN with SHA-256 export bundles."
                                )
                            }

                            1 -> {
                                Text("Choose AI Provider", style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    "Optional: pick an AI provider for chat-assisted editing. Offline Paste & Build works with no API key or network.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ClientType.entries.forEach { type ->
                                    val selected = selectedType == type
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedType = type
                                                apiUrl = type.defaultBaseUrl
                                                modelId = type.defaultModel
                                            }
                                            .testTag("setup_provider_${type.name.lowercase()}"),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = type.displayName.take(1),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(type.displayName, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    type.hint,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            2 -> {
                                Text("Configure ${selectedType.displayName}", style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    if (selectedType.requiresApiKey) {
                                        "Enter your API key to enable live coding agent turns, or leave blank and configure later in Settings."
                                    } else {
                                        "Point to your local or self-hosted OpenAI-compatible server."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedTextField(
                                    value = apiUrl,
                                    onValueChange = { apiUrl = it },
                                    label = { Text("Base API URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("setup_api_url_input")
                                )
                                OutlinedTextField(
                                    value = modelId,
                                    onValueChange = { modelId = it },
                                    label = { Text("Default Model ID") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("setup_model_input")
                                )
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text(if (selectedType.requiresApiKey) "API Key" else "API Key (optional)") },
                                    singleLine = true,
                                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showKey = !showKey }) {
                                            Icon(
                                                if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = if (showKey) "Hide API key" else "Show API key"
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("setup_api_key_input")
                                )
                                Text(
                                    "Suggested: ${selectedType.suggestedModels.joinToString(" • ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = { step-- },
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text("Back")
                        }
                    }
                    Button(
                        onClick = {
                            if (step < 2) {
                                step++
                            } else {
                                val existing = platforms.firstOrNull { it.clientType == selectedType }
                                viewModel.savePlatform(
                                    id = existing?.id ?: 0L,
                                    name = selectedType.displayName,
                                    clientType = selectedType,
                                    apiUrl = apiUrl.ifBlank { selectedType.defaultBaseUrl },
                                    apiKey = apiKey,
                                    enabled = true,
                                    isDefault = true,
                                    models = listOf(modelId.ifBlank { selectedType.defaultModel }) + selectedType.suggestedModels
                                )
                                onFinished()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("setup_next_button")
                    ) {
                        Text(if (step < 2) "Continue" else "Launch Studio")
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            if (step < 2) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.RocketLaunch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

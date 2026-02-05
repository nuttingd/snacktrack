package dev.nutting.snacktrack.ui.review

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.nutting.snacktrack.data.local.entity.EntrySource
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.preferences.ProviderType
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    viewModel: ReviewViewModel,
    capturesDir: File? = null,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.isSaved, state.isDeleted) {
        if (state.isSaved || state.isDeleted) {
            onNavigateBack()
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Entry") },
            text = { Text("Delete this entry and its captured image?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteEntry()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    val isExtracting = state.extractionState == "QUEUED" || state.extractionState == "EXTRACTING"

    val title = when {
        isExtracting -> "Extracting..."
        state.isEditMode -> "Edit Entry"
        state.source == EntrySource.MANUAL -> "Manual Entry"
        else -> "Review Scan"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go back")
                    }
                },
                actions = {
                    if (state.isEditMode && !isExtracting) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.semantics { contentDescription = "Delete entry" },
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (state.extractionState) {
            "QUEUED", "EXTRACTING" -> {
                ExtractionProgressContent(
                    state = state,
                    capturesDir = capturesDir,
                    onCancel = viewModel::cancelExtraction,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp),
                )
            }
            else -> {
                EditorContent(
                    state = state,
                    viewModel = viewModel,
                    capturesDir = capturesDir,
                    onDelete = { showDeleteDialog = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}

@Composable
private fun ExtractionProgressContent(
    state: ReviewUiState,
    capturesDir: File?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Captured image
        if (state.imagePath != null && capturesDir != null) {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(capturesDir, state.imagePath))
                    .size(1024)
                    .build(),
                contentDescription = "Captured nutrition label",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)),
            )
        } else {
            Spacer(modifier = Modifier.height(48.dp))
        }

        // Entry info card
        ExtractionInfoCard(state = state)

        CircularProgressIndicator(
            modifier = Modifier
                .size(64.dp)
                .semantics { contentDescription = "Processing" },
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (state.extractionState == "QUEUED") {
            Text(
                text = "Waiting in queue...",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // EXTRACTING
            val phaseText = when (state.inferencePhase) {
                "loading" -> "Loading model..."
                "processing_image", "encoding" -> "Processing image..."
                "generating" -> {
                    val tokPerSec = if (state.elapsedSeconds > 0) {
                        state.inferenceTokens.toDouble() / state.elapsedSeconds
                    } else 0.0
                    "Generating... %.1f tok/s".format(tokPerSec)
                }
                else -> "Extracting..."
            }
            Text(
                text = phaseText,
                style = MaterialTheme.typography.titleMedium,
            )

            Text(
                text = "%d:%02d".format(state.elapsedSeconds / 60, state.elapsedSeconds % 60),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Inference text buffer
        if (state.inferenceTextBuffer.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Text(
                    text = state.inferenceTextBuffer.takeLast(120),
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Device + model info
        if (state.deviceInfo.isNotEmpty()) {
            Text(
                text = state.deviceInfo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.perfInfo.isNotEmpty()) {
            Text(
                text = state.perfInfo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        TextButton(onClick = onCancel) {
            Text("Cancel")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ExtractionInfoCard(state: ReviewUiState) {
    val providerLabel = when (state.extractionProvider) {
        ProviderType.REMOTE.name -> "Remote Server"
        ProviderType.LOCAL.name -> "On-Device Model"
        else -> state.extractionProvider ?: "Unknown"
    }
    val mealLabel = state.meal.name.lowercase().replaceFirstChar { it.uppercase() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InfoRow(label = "Provider", value = providerLabel)
            if (!state.extractionModel.isNullOrEmpty()) {
                InfoRow(label = "Model", value = state.extractionModel)
            }
            if (state.entryDate != null) {
                InfoRow(label = "Date", value = state.entryDate)
            }
            InfoRow(label = "Meal", value = mealLabel)
            InfoRow(label = "OCR", value = if (state.ocrPreprocessed) "Enabled" else "Disabled")
            if (state.extractionProvider == ProviderType.LOCAL.name && state.gpuOffloadPercent != null) {
                InfoRow(label = "GPU Offload", value = "${state.gpuOffloadPercent}%")
            }
            if (state.captureResolution != null) {
                InfoRow(label = "Resolution", value = "${state.captureResolution}px")
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun EditorContent(
    state: ReviewUiState,
    viewModel: ReviewViewModel,
    capturesDir: File?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Captured image
        if (state.imagePath != null && capturesDir != null) {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(capturesDir, state.imagePath))
                    .size(1024)
                    .build(),
                contentDescription = "Captured nutrition label",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)),
            )
        }

        // Extraction metadata (read-only)
        if (state.extractionProvider != null) {
            ExtractionInfoCard(state = state)
        }

        // Error banner for FAILED entries
        if (state.extractionState == "FAILED" && state.extractionError != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = state.extractionError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        OutlinedTextField(
            value = state.productName,
            onValueChange = viewModel::updateProductName,
            label = { Text("Product Name") },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Product name" },
            isError = state.validationErrors.containsKey("productName"),
            supportingText = state.validationErrors["productName"]?.let { { Text(it) } },
            singleLine = true,
        )

        OutlinedTextField(
            value = state.servingSize,
            onValueChange = viewModel::updateServingSize,
            label = { Text("Serving Size") },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Serving size" },
            singleLine = true,
        )

        OutlinedTextField(
            value = if (state.servings == 1.0) "1" else state.servings.toString(),
            onValueChange = { viewModel.updateServings(it.toDoubleOrNull() ?: 1.0) },
            label = { Text("Number of Servings") },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Number of servings" },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
        )

        OutlinedTextField(
            value = state.calories,
            onValueChange = viewModel::updateCalories,
            label = { Text("Calories") },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Calories" },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = state.validationErrors.containsKey("calories"),
            supportingText = state.validationErrors["calories"]?.let { { Text(it) } },
            singleLine = true,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.protein,
                onValueChange = viewModel::updateProtein,
                label = { Text("Protein (g)") },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Protein grams" },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
            OutlinedTextField(
                value = state.carbs,
                onValueChange = viewModel::updateCarbs,
                label = { Text("Carbs (g)") },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Carbs grams" },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
            OutlinedTextField(
                value = state.fat,
                onValueChange = viewModel::updateFat,
                label = { Text("Fat (g)") },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Fat grams" },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
        }

        Text("Meal", style = MaterialTheme.typography.titleSmall)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Meal.entries.forEach { meal ->
                FilterChip(
                    selected = state.meal == meal,
                    onClick = { viewModel.selectMeal(meal) },
                    label = { Text(meal.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    modifier = Modifier.semantics {
                        contentDescription = "${meal.name.lowercase()} meal"
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = viewModel::save,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            enabled = state.isValid,
        ) {
            Text(if (state.isEditMode) "Update" else "Save")
        }

        // Reprocess button (for entries with images)
        if (state.isEditMode && state.imagePath != null) {
            ReprocessButton(
                currentProvider = state.extractionProvider,
                onProviderSelected = viewModel::reprocessEntry,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ReprocessButton(
    currentProvider: String?,
    onProviderSelected: (ProviderType) -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(
            onClick = { showMenu = true },
            modifier = Modifier.semantics { contentDescription = "Reprocess with provider selection" },
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reprocess")
        }
        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
        ) {
            ProviderType.entries.forEach { provider ->
                val providerLabel = when (provider) {
                    ProviderType.REMOTE -> "Remote Server"
                    ProviderType.LOCAL -> "On-Device Model"
                }
                val isCurrent = currentProvider == provider.name
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isCurrent) "$providerLabel (current)" else providerLabel,
                        )
                    },
                    onClick = {
                        showMenu = false
                        onProviderSelected(provider)
                    },
                )
            }
        }
    }
}

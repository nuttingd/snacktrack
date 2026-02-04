package dev.nutting.snacktrack.ui.dailysummary

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.nutting.snacktrack.data.local.entity.FoodItemWithProduct
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.preferences.ProviderType
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DailySummaryScreen(
    viewModel: DailySummaryViewModel,
    capturesDir: File,
    onNavigateToCapture: () -> Unit,
    onNavigateToManualEntry: () -> Unit,
    onNavigateToProducts: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToEntry: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val isToday = state.selectedDate == LocalDate.now()

    var viewingImageEntry by remember { mutableStateOf<FoodItemWithProduct?>(null) }
    var deletingItemId by remember { mutableStateOf<Long?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchReprocessMenu by remember { mutableStateOf(false) }

    // Image viewer dialog
    viewingImageEntry?.let { itemWithProduct ->
        val imagePath = itemWithProduct.product.nutritionImagePath
        if (imagePath != null) {
            ImageViewerDialog(
                imageFile = File(capturesDir, imagePath),
                onDismiss = { viewingImageEntry = null },
            )
        }
    }

    // Delete confirmation dialog (single item)
    deletingItemId?.let { itemId ->
        AlertDialog(
            onDismissRequest = { deletingItemId = null },
            title = { Text("Delete Entry") },
            text = { Text("Remove this entry from your daily log?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteItem(itemId)
                    deletingItemId = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItemId = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Batch delete confirmation dialog
    if (showBatchDeleteConfirm) {
        val count = state.selectedEntryIds.size
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("Delete $count entries?") },
            text = { Text("This will delete the selected entries and their captured images.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSelectedEntries()
                    showBatchDeleteConfirm = false
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            if (state.selectionMode) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = viewModel::clearSelection,
                            modifier = Modifier.semantics { contentDescription = "Clear selection" },
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    },
                    title = {
                        Text(
                            text = "${state.selectedEntryIds.size} selected",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    actions = {
                        TextButton(onClick = viewModel::selectAll) {
                            Text("Select All")
                        }
                        Box {
                            IconButton(
                                onClick = { showBatchReprocessMenu = true },
                                modifier = Modifier.semantics { contentDescription = "Reprocess selected entries" },
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showBatchReprocessMenu,
                                onDismissRequest = { showBatchReprocessMenu = false },
                            ) {
                                ProviderType.entries.forEach { provider ->
                                    val providerLabel = when (provider) {
                                        ProviderType.REMOTE -> "Remote Server"
                                        ProviderType.LOCAL -> "On-Device Model"
                                    }
                                    DropdownMenuItem(
                                        text = { Text(providerLabel) },
                                        onClick = {
                                            showBatchReprocessMenu = false
                                            viewModel.reprocessSelectedProducts(provider)
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showBatchDeleteConfirm = true },
                            modifier = Modifier.semantics { contentDescription = "Delete selected entries" },
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            IconButton(
                                onClick = viewModel::previousDay,
                                modifier = Modifier.semantics { contentDescription = "Previous day" },
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                            }
                            Text(
                                text = formatDate(state.selectedDate),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics {
                                    contentDescription = "Selected date: ${formatDate(state.selectedDate)}"
                                },
                            )
                            IconButton(
                                onClick = viewModel::nextDay,
                                enabled = !isToday,
                                modifier = Modifier.semantics { contentDescription = "Next day" },
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onNavigateToProducts,
                            modifier = Modifier.semantics { contentDescription = "Browse products" },
                        ) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                        }
                        IconButton(
                            onClick = onNavigateToSettings,
                            modifier = Modifier.semantics { contentDescription = "Settings" },
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null)
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!state.selectionMode) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SmallFloatingActionButton(
                        onClick = onNavigateToManualEntry,
                        modifier = Modifier.semantics { contentDescription = "Add manual entry" },
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                    }
                    FloatingActionButton(
                        onClick = onNavigateToCapture,
                        modifier = Modifier.semantics { contentDescription = "Scan nutrition label" },
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                    }
                }
            }
        },
    ) { padding ->
        if (state.isEmpty) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "No entries yet",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Scan your first label or add a manual entry",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                item {
                    TotalsCard(
                        calories = state.dailyTotals.totalCalories,
                        protein = state.dailyTotals.totalProtein,
                        carbs = state.dailyTotals.totalCarbs,
                        fat = state.dailyTotals.totalFat,
                        modifier = Modifier.padding(16.dp),
                    )
                }

                Meal.entries.forEach { meal ->
                    val items = state.entriesByMeal[meal]
                    if (!items.isNullOrEmpty()) {
                        item {
                            Text(
                                text = meal.displayName(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(items, key = { it.item.id }) { itemWithProduct ->
                            EntryRow(
                                itemWithProduct = itemWithProduct,
                                capturesDir = capturesDir,
                                isSelected = itemWithProduct.item.id in state.selectedEntryIds,
                                selectionMode = state.selectionMode,
                                onClick = { onNavigateToEntry(itemWithProduct.item.id) },
                                onLongClick = { viewModel.enterSelectionMode(itemWithProduct.item.id) },
                                onToggleSelect = { viewModel.toggleSelection(itemWithProduct.item.id) },
                                onRetry = { provider -> viewModel.retryProduct(itemWithProduct.product.id, provider) },
                                onViewImage = { viewingImageEntry = itemWithProduct },
                                onDelete = { deletingItemId = itemWithProduct.item.id },
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(140.dp)) }
            }
        }
    }
}

@Composable
private fun TotalsCard(
    calories: Int,
    protein: Double,
    carbs: Double,
    fat: Double,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "$calories cal",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { contentDescription = "$calories calories today" },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                MacroColumn("Protein", protein, "g")
                MacroColumn("Carbs", carbs, "g")
                MacroColumn("Fat", fat, "g")
            }
        }
    }
}

@Composable
private fun MacroColumn(label: String, value: Double, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "%.1f%s".format(value, unit),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    itemWithProduct: FoodItemWithProduct,
    capturesDir: File,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleSelect: () -> Unit = {},
    onRetry: (ProviderType) -> Unit = {},
    onViewImage: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    val product = itemWithProduct.product
    val item = itemWithProduct.item

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) {
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                onClick = {
                    if (selectionMode) onToggleSelect() else onClick()
                },
                onLongClick = {
                    if (!selectionMode) onLongClick()
                },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics {
                contentDescription = when (product.extractionState) {
                    "QUEUED" -> "Extraction queued"
                    "EXTRACTING" -> "Extracting nutrition data"
                    "FAILED" -> "Extraction failed: ${product.extractionError ?: "unknown error"}"
                    else -> "${product.productName}, ${(product.calories * item.servings).roundToInt()} calories"
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Selection checkbox
        if (selectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                modifier = Modifier.semantics { contentDescription = "Select entry" },
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        // Product image thumbnail (prefer product image, fall back to nutrition image)
        val thumbnailPath = product.productImagePath ?: product.nutritionImagePath
        if (thumbnailPath != null) {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(capturesDir, thumbnailPath))
                    .size(256)
                    .build(),
                contentDescription = "Product image, tap to view",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onViewImage() },
            )
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            when (product.extractionState) {
                "QUEUED" -> {
                    Text(
                        text = "Waiting...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                "EXTRACTING" -> {
                    Text(
                        text = "Extracting...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                "FAILED" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Failed",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        text = product.extractionError ?: "Extraction failed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                else -> {
                    // null (manual) or ENRICHED — show normal macros
                    Text(
                        text = product.productName,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "${(product.calories * item.servings).roundToInt()} cal · " +
                            "P %.1fg · C %.1fg · F %.1fg".format(
                                product.proteinGrams * item.servings,
                                product.carbsGrams * item.servings,
                                product.fatGrams * item.servings,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Action buttons / status indicators
        when (product.extractionState) {
            "QUEUED", "EXTRACTING" -> {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .semantics { contentDescription = "Processing" },
                    strokeWidth = 2.dp,
                )
            }
            "FAILED" -> {
                ProviderRetryButton(
                    currentProvider = product.extractionProvider,
                    onProviderSelected = onRetry,
                )
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .size(36.dp)
                .semantics { contentDescription = "Delete entry" },
        ) {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProviderRetryButton(
    currentProvider: String?,
    onProviderSelected: (ProviderType) -> Unit,
    label: String = "Retry",
) {
    var showMenu by remember { mutableStateOf(false) }

    Box {
        TextButton(
            onClick = { showMenu = true },
            modifier = Modifier.semantics { contentDescription = "$label with provider selection" },
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(label)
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

private fun Meal.displayName(): String = when (this) {
    Meal.BREAKFAST -> "Breakfast"
    Meal.LUNCH -> "Lunch"
    Meal.DINNER -> "Dinner"
    Meal.SNACK -> "Snack"
}

@Composable
private fun ImageViewerDialog(
    imageFile: File,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        text = {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageFile)
                    .size(1024)
                    .build(),
                contentDescription = "Captured nutrition label",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

private fun formatDate(date: LocalDate): String {
    return if (date == LocalDate.now()) {
        "Today"
    } else {
        date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
}

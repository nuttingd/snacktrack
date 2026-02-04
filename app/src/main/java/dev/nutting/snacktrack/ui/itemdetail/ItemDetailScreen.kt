package dev.nutting.snacktrack.ui.itemdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.nutting.snacktrack.data.local.entity.Meal
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(
    viewModel: ItemDetailViewModel,
    capturesDir: File? = null,
    onNavigateBack: () -> Unit,
    onNavigateToProduct: (Long) -> Unit,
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
            text = { Text("Remove this entry from your log? The product will not be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.deleteItem()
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Entry") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go back")
                    }
                },
                actions = {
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
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Product image (read-only)
            val imagePath = state.productImagePath ?: state.nutritionImagePath
            if (imagePath != null && capturesDir != null) {
                val context = LocalContext.current
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(File(capturesDir, imagePath))
                        .size(512)
                        .build(),
                    contentDescription = "Product image",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                )
            }

            // Product info card (read-only)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(state.productName, style = MaterialTheme.typography.titleMedium)
                    if (state.servingSize != null) {
                        Text("Serving: ${state.servingSize}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${state.calories} cal", style = MaterialTheme.typography.bodyMedium)
                        Text("P: ${"%.1f".format(state.proteinGrams)}g", style = MaterialTheme.typography.bodyMedium)
                        Text("C: ${"%.1f".format(state.carbsGrams)}g", style = MaterialTheme.typography.bodyMedium)
                        Text("F: ${"%.1f".format(state.fatGrams)}g", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // View Product button
            if (state.productId != null) {
                TextButton(
                    onClick = { onNavigateToProduct(state.productId!!) },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("View Product")
                }
            }

            // Date (read-only display)
            if (state.date.isNotEmpty()) {
                Text("Date: ${state.date}", style = MaterialTheme.typography.bodyMedium)
            }

            // Meal selection (editable)
            Text("Meal", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Meal.entries.forEach { meal ->
                    FilterChip(
                        selected = state.meal == meal,
                        onClick = { viewModel.updateMeal(meal) },
                        label = { Text(meal.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        modifier = Modifier.semantics {
                            contentDescription = "${meal.name.lowercase()} meal"
                        },
                    )
                }
            }

            // Servings (editable)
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

            // Adjusted macros display
            val adjustedCals = (state.calories * state.servings).toInt()
            val adjustedProtein = state.proteinGrams * state.servings
            val adjustedCarbs = state.carbsGrams * state.servings
            val adjustedFat = state.fatGrams * state.servings

            if (state.servings != 1.0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Adjusted totals (${"%.1f".format(state.servings)} servings)", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("$adjustedCals cal", style = MaterialTheme.typography.bodyMedium)
                            Text("P: ${"%.1f".format(adjustedProtein)}g", style = MaterialTheme.typography.bodyMedium)
                            Text("C: ${"%.1f".format(adjustedCarbs)}g", style = MaterialTheme.typography.bodyMedium)
                            Text("F: ${"%.1f".format(adjustedFat)}g", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = viewModel::save,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Save")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

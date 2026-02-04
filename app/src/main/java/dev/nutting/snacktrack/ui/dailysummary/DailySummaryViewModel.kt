package dev.nutting.snacktrack.ui.dailysummary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import dev.nutting.snacktrack.data.local.dao.DailyTotals
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.FoodItemWithProduct
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.model.LocalModelStore
import dev.nutting.snacktrack.data.preferences.ProviderType
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import dev.nutting.snacktrack.domain.ExtractionProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class DailySummaryUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val dailyTotals: DailyTotals = DailyTotals(0, 0.0, 0.0, 0.0),
    val entriesByMeal: Map<Meal, List<FoodItemWithProduct>> = emptyMap(),
    val isEmpty: Boolean = true,
    val selectedEntryIds: Set<Long> = emptySet(),
    val selectionMode: Boolean = false,
)

class DailySummaryViewModel(
    private val foodItemDao: FoodItemDao,
    private val productDao: ProductDao,
    private val extractionProcessor: ExtractionProcessor,
    private val capturesDir: File,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val localModelStore: LocalModelStore,
) : ViewModel() {

    companion object {
        private val DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE
    }

    private val _uiState = MutableStateFlow(DailySummaryUiState())
    val uiState: StateFlow<DailySummaryUiState> = _uiState.asStateFlow()

    init {
        observeDate()
    }

    private fun observeDate() {
        viewModelScope.launch {
            val dateString = _uiState.value.selectedDate.format(DATE_FORMAT)
            combine(
                foodItemDao.getItemsWithProductByDate(dateString),
                foodItemDao.getDailyTotals(dateString),
            ) { items, totals ->
                val grouped = items
                    .groupBy { itemWithProduct ->
                        try {
                            Meal.valueOf(itemWithProduct.item.meal)
                        } catch (_: IllegalArgumentException) {
                            Meal.SNACK
                        }
                    }
                    .toSortedMap()

                val current = _uiState.value
                DailySummaryUiState(
                    selectedDate = current.selectedDate,
                    dailyTotals = totals,
                    entriesByMeal = grouped,
                    isEmpty = items.isEmpty(),
                    selectedEntryIds = current.selectedEntryIds,
                    selectionMode = current.selectionMode,
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun navigateToDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date, selectionMode = false, selectedEntryIds = emptySet()) }
        observeDate()
    }

    fun previousDay() {
        navigateToDate(_uiState.value.selectedDate.minusDays(1))
    }

    fun nextDay() {
        val tomorrow = _uiState.value.selectedDate.plusDays(1)
        if (!tomorrow.isAfter(LocalDate.now())) {
            navigateToDate(tomorrow)
        }
    }

    fun retryProduct(productId: Long, provider: ProviderType) {
        viewModelScope.launch {
            val modelName = resolveCurrentModelName(provider)
            productDao.requeueProduct(productId, provider.name, modelName, System.currentTimeMillis())
        }
    }

    private suspend fun resolveCurrentModelName(provider: ProviderType): String? {
        val config = serverConfigDataStore.config.first()
        return when (provider) {
            ProviderType.REMOTE -> config.model.ifEmpty { null }
            ProviderType.LOCAL -> config.activeLocalModelId?.let { id ->
                localModelStore.getById(id)?.name
            }
        }
    }

    fun enterSelectionMode(itemId: Long) {
        _uiState.update { it.copy(selectionMode = true, selectedEntryIds = setOf(itemId)) }
    }

    fun toggleSelection(itemId: Long) {
        _uiState.update { state ->
            val newSet = if (itemId in state.selectedEntryIds) {
                state.selectedEntryIds - itemId
            } else {
                state.selectedEntryIds + itemId
            }
            if (newSet.isEmpty()) {
                state.copy(selectionMode = false, selectedEntryIds = emptySet())
            } else {
                state.copy(selectedEntryIds = newSet)
            }
        }
    }

    fun selectAll() {
        _uiState.update { state ->
            val allIds = state.entriesByMeal.values.flatten().map { it.item.id }.toSet()
            state.copy(selectedEntryIds = allIds)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectionMode = false, selectedEntryIds = emptySet()) }
    }

    fun deleteSelectedEntries() {
        viewModelScope.launch {
            val ids = _uiState.value.selectedEntryIds.toList()
            for (id in ids) {
                foodItemDao.deleteItem(id)
            }
            _uiState.update { it.copy(selectionMode = false, selectedEntryIds = emptySet()) }
        }
    }

    fun reprocessSelectedProducts(provider: ProviderType) {
        viewModelScope.launch {
            val modelName = resolveCurrentModelName(provider)
            // Collect unique product IDs from selected items
            val productIds = _uiState.value.entriesByMeal.values.flatten()
                .filter { it.item.id in _uiState.value.selectedEntryIds }
                .map { it.product.id }
                .distinct()
            for (productId in productIds) {
                productDao.requeueProduct(productId, provider.name, modelName, System.currentTimeMillis())
            }
            _uiState.update { it.copy(selectionMode = false, selectedEntryIds = emptySet()) }
        }
    }

    fun deleteItem(itemId: Long) {
        viewModelScope.launch {
            foodItemDao.deleteItem(itemId)
        }
    }

    fun deleteProduct(productId: Long) {
        viewModelScope.launch {
            extractionProcessor.cancelProduct(productId)
            val product = productDao.getProductById(productId) ?: return@launch
            if (product.nutritionImagePath != null) {
                val imageFile = File(capturesDir, product.nutritionImagePath)
                if (imageFile.exists()) {
                    imageFile.delete()
                    Log.d("DailySummaryVM", "Deleted nutrition image: ${product.nutritionImagePath}")
                }
            }
            if (product.productImagePath != null) {
                val productFile = File(capturesDir, product.productImagePath)
                if (productFile.exists()) {
                    productFile.delete()
                    Log.d("DailySummaryVM", "Deleted product image: ${product.productImagePath}")
                }
            }
            productDao.deleteProduct(productId)
        }
    }
}

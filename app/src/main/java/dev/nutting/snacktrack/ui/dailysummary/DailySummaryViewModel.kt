package dev.nutting.snacktrack.ui.dailysummary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import dev.nutting.snacktrack.data.local.dao.DailyTotals
import dev.nutting.snacktrack.data.local.dao.FoodEntryDao
import dev.nutting.snacktrack.data.local.entity.FoodEntryEntity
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
    val entriesByMeal: Map<Meal, List<FoodEntryEntity>> = emptyMap(),
    val isEmpty: Boolean = true,
    val selectedEntryIds: Set<Long> = emptySet(),
    val selectionMode: Boolean = false,
)

class DailySummaryViewModel(
    private val foodEntryDao: FoodEntryDao,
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
                foodEntryDao.getEntriesByDate(dateString),
                foodEntryDao.getDailyTotals(dateString),
            ) { entries, totals ->
                val grouped = entries
                    .groupBy { entry ->
                        try {
                            Meal.valueOf(entry.meal)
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
                    isEmpty = entries.isEmpty(),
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

    fun retryEntry(entryId: Long, provider: ProviderType) {
        viewModelScope.launch {
            val modelName = resolveCurrentModelName(provider)
            foodEntryDao.requeueEntry(entryId, provider.name, modelName, System.currentTimeMillis())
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

    fun enterSelectionMode(entryId: Long) {
        _uiState.update { it.copy(selectionMode = true, selectedEntryIds = setOf(entryId)) }
    }

    fun toggleSelection(entryId: Long) {
        _uiState.update { state ->
            val newSet = if (entryId in state.selectedEntryIds) {
                state.selectedEntryIds - entryId
            } else {
                state.selectedEntryIds + entryId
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
            val allIds = state.entriesByMeal.values.flatten().map { it.id }.toSet()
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
                val entry = foodEntryDao.getEntryById(id) ?: continue
                extractionProcessor.cancelEntry(id)
                if (entry.imagePath != null) {
                    val imageFile = File(capturesDir, entry.imagePath)
                    if (imageFile.exists()) {
                        imageFile.delete()
                        Log.d("DailySummaryVM", "Deleted image: ${entry.imagePath}")
                    }
                }
                foodEntryDao.deleteEntry(id)
            }
            _uiState.update { it.copy(selectionMode = false, selectedEntryIds = emptySet()) }
        }
    }

    fun reprocessSelectedEntries(provider: ProviderType) {
        viewModelScope.launch {
            val modelName = resolveCurrentModelName(provider)
            val ids = _uiState.value.selectedEntryIds.toList()
            for (id in ids) {
                foodEntryDao.requeueEntry(id, provider.name, modelName, System.currentTimeMillis())
            }
            _uiState.update { it.copy(selectionMode = false, selectedEntryIds = emptySet()) }
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            val entry = foodEntryDao.getEntryById(entryId) ?: return@launch
            // Cancel if this entry is being processed (any state — handles race conditions)
            extractionProcessor.cancelEntry(entryId)
            if (entry.imagePath != null) {
                val imageFile = File(capturesDir, entry.imagePath)
                if (imageFile.exists()) {
                    imageFile.delete()
                    Log.d("DailySummaryVM", "Deleted image: ${entry.imagePath}")
                }
            }
            foodEntryDao.deleteEntry(entryId)
        }
    }
}

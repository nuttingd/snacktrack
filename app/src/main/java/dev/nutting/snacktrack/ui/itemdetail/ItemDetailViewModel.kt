package dev.nutting.snacktrack.ui.itemdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.FoodItemDao
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.Meal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ItemDetailUiState(
    val itemId: Long? = null,
    val productId: Long? = null,
    val productName: String = "",
    val servingSize: String? = null,
    val calories: Int = 0,
    val proteinGrams: Double = 0.0,
    val carbsGrams: Double = 0.0,
    val fatGrams: Double = 0.0,
    val productImagePath: String? = null,
    val nutritionImagePath: String? = null,
    val extractionState: String? = null,
    val date: String = "",
    val meal: Meal = Meal.BREAKFAST,
    val servings: Double = 1.0,
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
)

class ItemDetailViewModel(
    private val foodItemDao: FoodItemDao,
    private val productDao: ProductDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ItemDetailUiState())
    val uiState: StateFlow<ItemDetailUiState> = _uiState.asStateFlow()

    fun loadItem(itemId: Long) {
        viewModelScope.launch {
            val item = foodItemDao.getItemById(itemId) ?: return@launch
            val meal = try { Meal.valueOf(item.meal) } catch (_: Exception) { Meal.SNACK }
            _uiState.update {
                it.copy(
                    itemId = item.id,
                    productId = item.productId,
                    date = item.date,
                    meal = meal,
                    servings = item.servings,
                )
            }
            productDao.getProductByIdFlow(item.productId).filterNotNull().collect { product ->
                _uiState.update {
                    it.copy(
                        productName = product.productName,
                        servingSize = product.servingSize,
                        calories = product.calories,
                        proteinGrams = product.proteinGrams,
                        carbsGrams = product.carbsGrams,
                        fatGrams = product.fatGrams,
                        productImagePath = product.productImagePath,
                        nutritionImagePath = product.nutritionImagePath,
                        extractionState = product.extractionState,
                    )
                }
            }
        }
    }

    fun updateMeal(meal: Meal) {
        _uiState.update { it.copy(meal = meal) }
    }

    fun updateServings(servings: Double) {
        _uiState.update { it.copy(servings = servings) }
    }

    fun save() {
        val state = _uiState.value
        val itemId = state.itemId ?: return

        viewModelScope.launch {
            val item = foodItemDao.getItemById(itemId) ?: return@launch
            foodItemDao.updateItem(
                item.copy(
                    meal = state.meal.name,
                    servings = state.servings,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            _uiState.update { it.copy(isSaved = true) }
        }
    }

    fun deleteItem() {
        val itemId = _uiState.value.itemId ?: return
        viewModelScope.launch {
            foodItemDao.deleteItem(itemId)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }
}

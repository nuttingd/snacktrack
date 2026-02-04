package dev.nutting.snacktrack.ui.productpicker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nutting.snacktrack.data.local.dao.ProductDao
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProductPickerUiState(
    val query: String = "",
    val products: List<ProductEntity> = emptyList(),
)

class ProductPickerViewModel(
    private val productDao: ProductDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProductPickerUiState())
    val uiState: StateFlow<ProductPickerUiState> = _uiState.asStateFlow()

    init {
        observeProducts()
    }

    private fun observeProducts() {
        viewModelScope.launch {
            productDao.getAllProducts().collect { products ->
                val query = _uiState.value.query
                _uiState.update {
                    it.copy(products = if (query.isBlank()) products else products.filter { p ->
                        p.productName.contains(query, ignoreCase = true)
                    })
                }
            }
        }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        viewModelScope.launch {
            if (query.isBlank()) {
                productDao.getAllProducts().collect { products ->
                    _uiState.update { it.copy(products = products) }
                }
            } else {
                productDao.searchProducts(query).collect { products ->
                    _uiState.update { it.copy(products = products) }
                }
            }
        }
    }
}

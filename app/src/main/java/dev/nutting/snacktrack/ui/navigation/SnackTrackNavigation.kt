package dev.nutting.snacktrack.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.StateFlow
import dev.nutting.snacktrack.SnackTrackApp
import dev.nutting.snacktrack.ui.capture.CaptureScreen
import dev.nutting.snacktrack.ui.capture.CaptureViewModel
import dev.nutting.snacktrack.ui.dailysummary.DailySummaryScreen
import dev.nutting.snacktrack.ui.dailysummary.DailySummaryViewModel
import dev.nutting.snacktrack.ui.itemdetail.ItemDetailScreen
import dev.nutting.snacktrack.ui.itemdetail.ItemDetailViewModel
import dev.nutting.snacktrack.ui.product.ProductScreen
import dev.nutting.snacktrack.ui.product.ProductViewModel
import dev.nutting.snacktrack.ui.productpicker.ProductPickerScreen
import dev.nutting.snacktrack.ui.productpicker.ProductPickerViewModel
import dev.nutting.snacktrack.ui.review.ReviewScreen
import dev.nutting.snacktrack.ui.review.ReviewViewModel
import dev.nutting.snacktrack.ui.modelmanagement.ModelManagementScreen
import dev.nutting.snacktrack.ui.modelmanagement.ModelManagementViewModel
import dev.nutting.snacktrack.ui.settings.SettingsScreen
import dev.nutting.snacktrack.ui.settings.SettingsViewModel


object Routes {
    const val DAILY_SUMMARY = "daily_summary"
    const val CAPTURE = "capture"
    const val ITEM_DETAIL = "item/{itemId}"
    const val PRODUCT = "product/{productId}"
    const val PRODUCT_BROWSE = "product_browse"
    const val PRODUCT_PICKER = "product_picker"
    const val PRODUCT_CREATE = "product_create"
    const val MANUAL_ITEM = "manual_item/{productId}"
    const val REVIEW = "review/{source}"
    const val EDIT_ENTRY = "edit/{entryId}"
    const val SETTINGS = "settings"
    const val MODEL_MANAGEMENT = "model_management"
}

@Composable
fun SnackTrackNavigation(
    navController: NavHostController = rememberNavController(),
    navigateTo: StateFlow<String?>? = null,
    onNavigated: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val app = context.applicationContext as SnackTrackApp
    val container = app.container

    if (navigateTo != null) {
        LaunchedEffect(navigateTo) {
            navigateTo.collect { route ->
                if (route != null) {
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                    onNavigated?.invoke()
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.DAILY_SUMMARY,
    ) {
        composable(Routes.DAILY_SUMMARY) {
            val viewModel = remember {
                DailySummaryViewModel(
                    foodItemDao = container.foodItemDao,
                    productDao = container.productDao,
                    extractionProcessor = container.extractionProcessor,
                    capturesDir = container.capturesDir,
                    serverConfigDataStore = container.serverConfigDataStore,
                    localModelStore = container.localModelStore,
                )
            }
            DailySummaryScreen(
                viewModel = viewModel,
                capturesDir = container.capturesDir,
                onNavigateToCapture = { navController.navigate("capture") },
                onNavigateToManualEntry = { navController.navigate("product_picker") },
                onNavigateToProducts = { navController.navigate(Routes.PRODUCT_BROWSE) },
                onNavigateToSettings = { navController.navigate("settings") },
                onNavigateToEntry = { itemId -> navController.navigate("item/$itemId") },
            )
        }

        composable("capture") {
            val viewModel = remember {
                CaptureViewModel(
                    productDao = container.productDao,
                    foodItemDao = container.foodItemDao,
                    capturesDir = container.capturesDir,
                    serverConfigDataStore = container.serverConfigDataStore,
                    localModelStore = container.localModelStore,
                )
            }
            CaptureScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable("item/{itemId}") { backStackEntry ->
            val itemId = backStackEntry.arguments?.getString("itemId")?.toLongOrNull() ?: return@composable
            val viewModel = remember {
                ItemDetailViewModel(
                    foodItemDao = container.foodItemDao,
                    productDao = container.productDao,
                ).also { it.loadItem(itemId) }
            }
            ItemDetailScreen(
                viewModel = viewModel,
                capturesDir = container.capturesDir,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToProduct = { productId -> navController.navigate("product/$productId") },
            )
        }

        composable("product/{productId}") { backStackEntry ->
            val productId = backStackEntry.arguments?.getString("productId")?.toLongOrNull() ?: return@composable
            val viewModel = remember {
                ProductViewModel(
                    productDao = container.productDao,
                    localInferenceProvider = container.localInferenceProvider,
                    extractionProcessor = container.extractionProcessor,
                    capturesDir = container.capturesDir,
                    serverConfigDataStore = container.serverConfigDataStore,
                    localModelStore = container.localModelStore,
                ).also { it.loadProduct(productId) }
            }
            ProductScreen(
                viewModel = viewModel,
                capturesDir = container.capturesDir,
                onNavigateBack = { navController.popBackStack() },
                onLogProduct = { navController.navigate("manual_item/$productId") },
            )
        }

        composable(Routes.PRODUCT_BROWSE) {
            val viewModel = remember {
                ProductPickerViewModel(productDao = container.productDao)
            }
            ProductPickerScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onProductSelected = { productId ->
                    navController.navigate("product/$productId")
                },
                onCreateNewProduct = {
                    navController.navigate("product_create")
                },
            )
        }

        composable("product_picker") {
            val viewModel = remember {
                ProductPickerViewModel(productDao = container.productDao)
            }
            ProductPickerScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onProductSelected = { productId ->
                    navController.navigate("manual_item/$productId")
                },
                onCreateNewProduct = {
                    navController.navigate("product_create")
                },
            )
        }

        composable("product_create") {
            val viewModel = remember {
                ProductViewModel(
                    productDao = container.productDao,
                    capturesDir = container.capturesDir,
                ).also { it.setupCreateMode() }
            }
            ProductScreen(
                viewModel = viewModel,
                capturesDir = container.capturesDir,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable("manual_item/{productId}") { backStackEntry ->
            val productId = backStackEntry.arguments?.getString("productId")?.toLongOrNull() ?: return@composable
            val viewModel = remember {
                ReviewViewModel(
                    productDao = container.productDao,
                    foodItemDao = container.foodItemDao,
                ).also { vm ->
                    vm.setupManualEntry()
                    // Pre-fill from the selected product
                    vm.prefillFromProductId(productId)
                }
            }
            ReviewScreen(
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack(Routes.DAILY_SUMMARY, inclusive = false)
                },
            )
        }

        // Legacy edit route — redirects to item detail
        composable("edit/{entryId}") { backStackEntry ->
            val entryId = backStackEntry.arguments?.getString("entryId")?.toLongOrNull() ?: return@composable
            val viewModel = remember {
                ReviewViewModel(
                    productDao = container.productDao,
                    foodItemDao = container.foodItemDao,
                    localInferenceProvider = container.localInferenceProvider,
                    extractionProcessor = container.extractionProcessor,
                    capturesDir = container.capturesDir,
                    serverConfigDataStore = container.serverConfigDataStore,
                    localModelStore = container.localModelStore,
                ).also { it.loadEntry(entryId) }
            }
            ReviewScreen(
                viewModel = viewModel,
                capturesDir = container.capturesDir,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        // Legacy manual entry route
        composable("review/{source}") {
            val viewModel = remember {
                ReviewViewModel(
                    productDao = container.productDao,
                    foodItemDao = container.foodItemDao,
                ).also { vm ->
                    vm.setupManualEntry()
                }
            }
            ReviewScreen(
                viewModel = viewModel,
                onNavigateBack = {
                    navController.popBackStack(Routes.DAILY_SUMMARY, inclusive = false)
                },
            )
        }

        composable("settings") {
            val viewModel = remember {
                SettingsViewModel(
                    serverConfigDataStore = container.serverConfigDataStore,
                    encryptedDataStore = container.encryptedDataStore,
                    llmApiClient = container.llmApiClient,
                )
            }
            SettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToModelManagement = {
                    navController.navigate(Routes.MODEL_MANAGEMENT)
                },
            )
        }

        composable(Routes.MODEL_MANAGEMENT) {
            val viewModel = remember {
                ModelManagementViewModel(
                    localModelStore = container.localModelStore,
                    serverConfigDataStore = container.serverConfigDataStore,
                    modelsDir = container.modelsDir,
                    appContext = app,
                )
            }
            ModelManagementScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}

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
import dev.nutting.snacktrack.ui.review.ReviewScreen
import dev.nutting.snacktrack.ui.review.ReviewViewModel
import dev.nutting.snacktrack.ui.modelmanagement.ModelManagementScreen
import dev.nutting.snacktrack.ui.modelmanagement.ModelManagementViewModel
import dev.nutting.snacktrack.ui.settings.SettingsScreen
import dev.nutting.snacktrack.ui.settings.SettingsViewModel


object Routes {
    const val DAILY_SUMMARY = "daily_summary"
    const val CAPTURE = "capture"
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
                    foodEntryDao = container.foodEntryDao,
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
                onNavigateToManualEntry = { navController.navigate("review/MANUAL") },
                onNavigateToSettings = { navController.navigate("settings") },
                onNavigateToEntry = { entryId -> navController.navigate("edit/$entryId") },
            )
        }

        composable("capture") {
            val viewModel = remember {
                CaptureViewModel(
                    foodEntryDao = container.foodEntryDao,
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

        composable("review/{source}") {
            val viewModel = remember {
                ReviewViewModel(container.foodEntryDao).also { vm ->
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

        composable("edit/{entryId}") { backStackEntry ->
            val entryId = backStackEntry.arguments?.getString("entryId")?.toLongOrNull() ?: return@composable
            val viewModel = remember {
                ReviewViewModel(
                    foodEntryDao = container.foodEntryDao,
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

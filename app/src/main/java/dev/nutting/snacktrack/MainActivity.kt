package dev.nutting.snacktrack

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.nutting.snacktrack.ui.navigation.SnackTrackNavigation
import dev.nutting.snacktrack.ui.theme.SnackTrackTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_NAVIGATE_TO = "navigate_to"
    }

    private val _navigateTo = MutableStateFlow<String?>(null)
    val navigateTo: StateFlow<String?> = _navigateTo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleNavigateIntent(intent)
        }

        setContent {
            SnackTrackTheme {
                SnackTrackNavigation(navigateTo = navigateTo, onNavigated = { _navigateTo.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNavigateIntent(intent)
    }

    private fun handleNavigateIntent(intent: Intent) {
        intent.getStringExtra(EXTRA_NAVIGATE_TO)?.let { route ->
            _navigateTo.value = route
        }
    }
}

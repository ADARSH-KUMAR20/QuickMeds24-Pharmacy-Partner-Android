package com.quickmeds24.pharmacy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.quickmeds24.pharmacy.ui.screens.MainScreen
import com.quickmeds24.pharmacy.ui.screens.NavigationTab
import com.quickmeds24.pharmacy.ui.theme.QuickMeds24Theme

class MainActivity : ComponentActivity() {

    private val initialTabState = mutableStateOf(NavigationTab.DASHBOARD)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            val currentTab by initialTabState
            QuickMeds24Theme {
                MainScreen(initialTab = currentTab)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getStringExtra("EXTRA_NAVIGATE_TAB") == "ORDERS") {
            initialTabState.value = NavigationTab.ORDERS
        }
    }
}

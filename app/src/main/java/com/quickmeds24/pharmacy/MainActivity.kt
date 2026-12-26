package com.quickmeds24.pharmacy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import com.quickmeds24.pharmacy.ui.screens.MainScreen
import com.quickmeds24.pharmacy.ui.screens.NavigationTab
import com.quickmeds24.pharmacy.ui.screens.PartnerAuthScreen
import com.quickmeds24.pharmacy.ui.theme.QuickMeds24Theme
import com.quickmeds24.pharmacy.util.FcmTokenSync
import com.quickmeds24.pharmacy.util.OrderAlertManager

class MainActivity : ComponentActivity() {

    private val initialTabState = mutableStateOf(NavigationTab.DASHBOARD)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PartnerTokenManager.init(this)
        OrderAlertManager.initChannel(this)
        FcmTokenSync.syncIfLoggedIn(this)
        handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            val currentTab by initialTabState
            var isLoggedIn by remember { mutableStateOf(PartnerTokenManager.hasSession()) }
            QuickMeds24Theme {
                if (isLoggedIn) {
                    // Restored FULL original UI: Dashboard, Live Orders, Profile & UPI,
                    // UberIncomingOrderOverlay, and OrderAlertManager notifications/siren!
                    MainScreen(
                        initialTab = currentTab,
                        onLogout = { isLoggedIn = false }
                    )
                } else {
                    PartnerAuthScreen(onAuthenticated = {
                        isLoggedIn = true
                        FcmTokenSync.syncIfLoggedIn(this@MainActivity)
                    })
                }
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

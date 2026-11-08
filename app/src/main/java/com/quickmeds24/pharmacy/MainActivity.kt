package com.quickmeds24.pharmacy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.quickmeds24.pharmacy.ui.screens.MainScreen
import com.quickmeds24.pharmacy.ui.theme.QuickMeds24Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            QuickMeds24Theme {
                MainScreen()
            }
        }
    }
}


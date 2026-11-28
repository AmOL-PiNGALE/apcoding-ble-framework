package com.apcoding.ble.explorer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.apcoding.ble.explorer.ui.screen.HomeScreen
import com.apcoding.ble.explorer.ui.theme.APCodingBLETheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            APCodingBLETheme {
                HomeScreen(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

package com.partfinder.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.partfinder.app.ui.navigation.PartFinderApp
import com.partfinder.app.ui.theme.PartFinderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PartFinderApplication).container
        setContent {
            PartFinderTheme {
                PartFinderApp(container = container)
            }
        }
    }
}

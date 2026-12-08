package com.studyrescue.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.studyrescue.app.ui.StudyRescueApp

private val Colors = lightColorScheme(
    primary = Color(0xFF145C54),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE9E2),
    secondaryContainer = Color(0xFFFFE2A8),
    background = Color(0xFFF7FAF9),
    surface = Color(0xFFF7FAF9)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Colors) { StudyRescueApp() }
            }
        }
    }
}

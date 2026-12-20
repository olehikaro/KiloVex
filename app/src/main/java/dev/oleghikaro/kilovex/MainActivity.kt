package dev.oleghikaro.kilovex

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.oleghikaro.kilovex.ui.MainScreen
import dev.oleghikaro.kilovex.ui.theme.KiloVexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )
        val graph = (application as KiloVexApp).graph
        setContent {
            KiloVexTheme {
                MainScreen(graph = graph)
            }
        }
    }
}

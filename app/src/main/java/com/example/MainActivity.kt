package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.AutoEditToolScreen
import com.example.ui.theme.AutoEditToolTheme
import com.example.viewmodel.Layer1ViewModel
import com.example.viewmodel.VideoEditorViewModel

class MainActivity : ComponentActivity() {

    private val layer1ViewModel: Layer1ViewModel by viewModels()
    private val videoEditorViewModel: VideoEditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            AutoEditToolTheme {
                AutoEditToolScreen(
                    layer1ViewModel = layer1ViewModel,
                    editorViewModel = videoEditorViewModel,
                )
            }
        }
    }
}

package com.lunara.tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.lunara.tracker.ui.LunaraApp
import com.lunara.tracker.ui.theme.LunaraTheme
import com.lunara.tracker.viewmodel.TrackerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: TrackerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LunaraTheme {
                LunaraApp(viewModel = viewModel)
            }
        }
    }
}

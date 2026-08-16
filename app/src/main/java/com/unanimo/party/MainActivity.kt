package com.unanimo.party

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unanimo.party.ui.GameViewModel
import com.unanimo.party.ui.UnanimoApp
import com.unanimo.party.ui.UnanimoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            UnanimoTheme {
                val vm: GameViewModel = viewModel()
                UnanimoApp(vm)
            }
        }
    }
}

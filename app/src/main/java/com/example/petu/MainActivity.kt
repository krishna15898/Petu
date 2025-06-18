package com.example.petu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.petu.ui.navigation.AppNavHost
import com.example.petu.ui.theme.PetuTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint // <-- ADD THIS ANNOTATION
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PetuTheme {
                AppNavHost()
            }
        }
    }
}
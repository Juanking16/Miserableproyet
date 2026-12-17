package com.miiptv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = AppState(Prefs(applicationContext))
        setContent {
            MiIptvTheme {
                App(state)
            }
        }
    }
}

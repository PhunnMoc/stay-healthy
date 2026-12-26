package com.stayhealthy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.stayhealthy.app.ui.StayHealthyApp
import com.stayhealthy.app.ui.theme.StayHealthyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StayHealthyTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StayHealthyApp()
                }
            }
        }
    }
}

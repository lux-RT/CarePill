package com.carepill.family.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.carepill.family.ui.theme.CarePillTheme

class TestMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CarePillTheme {
                CarePillApp(
                    container = (application as CarePillApplication).container,
                    startDestination = Destination.Home.route,
                )
            }
        }
    }
}

package com.carepill.family.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.carepill.family.ui.theme.CarePillTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CarePillTheme {
                CarePillApp((application as CarePillApplication).container)
            }
        }
    }
}

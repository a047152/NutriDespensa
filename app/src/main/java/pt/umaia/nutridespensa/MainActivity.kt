package pt.umaia.nutridespensa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import pt.umaia.nutridespensa.ui.AppViewModel
import pt.umaia.nutridespensa.ui.NutriApp
import pt.umaia.nutridespensa.ui.theme.NutriDespensaTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NutriDespensaTheme {
                NutriApp(vm)
            }
        }
    }
}


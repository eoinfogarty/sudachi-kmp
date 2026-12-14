package ie.redstar.sudachi.playground

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ie.redstar.sudachi.playground.sudachi.createAndroidAnalyzerFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val factory = createAndroidAnalyzerFactory(applicationContext)
        setContent {
            PlaygroundApp(factory = factory)
        }
    }
}

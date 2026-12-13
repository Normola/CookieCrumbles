package uk.co.undergroundbunker.cookiecrumbles

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    private lateinit var alerts: AndroidAlertOutput

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The phone sits on the counter while you cook: don't let the screen sleep.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        alerts = AndroidAlertOutput(this)
        setContent { App(alerts) }
    }

    override fun onDestroy() {
        alerts.shutdown()
        super.onDestroy()
    }
}

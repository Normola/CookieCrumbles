package uk.co.undergroundbunker.cookiecrumbles

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import uk.co.undergroundbunker.cookiecrumbles.recipes.ServerConfig

class MainActivity : ComponentActivity() {
    private lateinit var alerts: AndroidAlertOutput

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The phone sits on the counter while you cook: don't let the screen sleep.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        alerts = AndroidAlertOutput(this)
        // Both come from local.properties at build time (see androidApp/build.gradle.kts).
        val server = BuildConfig.SERVER_URL.takeIf { it.isNotBlank() }
            ?.let { ServerConfig(it, BuildConfig.APP_KEY.takeIf { key -> key.isNotBlank() }) }
        setContent { App(alerts, server, storageDir = filesDir.path) }
    }

    override fun onDestroy() {
        alerts.shutdown()
        super.onDestroy()
    }
}

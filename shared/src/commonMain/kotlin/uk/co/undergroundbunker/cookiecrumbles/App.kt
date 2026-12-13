package uk.co.undergroundbunker.cookiecrumbles

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import uk.co.undergroundbunker.cookiecrumbles.plan.SampleMeals
import uk.co.undergroundbunker.cookiecrumbles.ui.AlertOutput
import uk.co.undergroundbunker.cookiecrumbles.ui.CookieColors
import uk.co.undergroundbunker.cookiecrumbles.ui.CookingScreen
import uk.co.undergroundbunker.cookiecrumbles.ui.CookingState

/** Entry point shared by Android and iOS. [alertOutput] plays sounds, speech and vibration on the platform. */
@Composable
fun App(alertOutput: AlertOutput = AlertOutput.None) {
    val state = remember { CookingState(SampleMeals.fryUp, alertOutput) }
    LaunchedEffect(state) {
        while (true) withFrameNanos { state.onFrame() }
    }
    MaterialTheme(colorScheme = CookieColors) {
        CookingScreen(state)
    }
}

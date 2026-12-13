package uk.co.undergroundbunker.cookiecrumbles

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import uk.co.undergroundbunker.cookiecrumbles.recipes.RecipeClient
import uk.co.undergroundbunker.cookiecrumbles.recipes.RecipeShelf
import uk.co.undergroundbunker.cookiecrumbles.recipes.ServerConfig
import uk.co.undergroundbunker.cookiecrumbles.ui.AlertOutput
import uk.co.undergroundbunker.cookiecrumbles.ui.CookieColors
import uk.co.undergroundbunker.cookiecrumbles.ui.CookingScreen
import uk.co.undergroundbunker.cookiecrumbles.ui.CookingState
import uk.co.undergroundbunker.cookiecrumbles.ui.RecipesScreen
import uk.co.undergroundbunker.cookiecrumbles.ui.RecipesState

/**
 * Entry point shared by Android and iOS. [alertOutput] plays sounds, speech and vibration on the platform.
 * [server] is where recipes come from (null: none set up). [storageDir] is where recipes are saved for offline use
 * (null: kept in memory only).
 */
@Composable
fun App(alertOutput: AlertOutput = AlertOutput.None, server: ServerConfig? = null, storageDir: String? = null) {
    val scope = rememberCoroutineScope()
    val client = remember(server) { server?.let(::RecipeClient) }
    DisposableEffect(client) { onDispose { client?.close() } }
    val recipes = remember(client) { RecipesState(client, RecipeShelf(storageDir), scope) }
    var cooking by remember { mutableStateOf<CookingState?>(null) }

    MaterialTheme(colorScheme = CookieColors) {
        val current = cooking
        if (current == null) {
            RecipesScreen(recipes, onCook = { meal -> cooking = CookingState(meal, alertOutput, onLeave = { cooking = null }) })
        } else {
            LaunchedEffect(current) {
                while (true) withFrameNanos { current.onFrame() }
            }
            CookingScreen(current)
        }
    }
}

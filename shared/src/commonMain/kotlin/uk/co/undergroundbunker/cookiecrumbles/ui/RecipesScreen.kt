package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.co.undergroundbunker.cookiecrumbles.plan.Meal
import uk.co.undergroundbunker.cookiecrumbles.plan.SampleMeals

/** Pick something to cook. Recipes are added on the server's management page. [onCook] opens the cooking screen. */
@Composable
fun RecipesScreen(state: RecipesState, onCook: (Meal) -> Unit) {
    // Each time this screen shows (first launch, or back from cooking), pick up recipes added on the server.
    LaunchedEffect(Unit) { state.refresh() }
    Box(Modifier.fillMaxSize().background(Iron).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text("CookieCrumbles", color = Yolk, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Text("What are we cooking?", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
            }
            state.message?.let { msg ->
                item {
                    Row(
                        Modifier.fillMaxWidth().background(Iron2, RoundedCornerShape(12.dp)).clickable { state.dismissMessage() }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(msg, color = Cream, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text("✕", color = Muted, fontSize = 16.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recipes", color = Cream, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (state.loadingLibrary) CircularProgressIndicator(Modifier.size(20.dp), color = Muted, strokeWidth = 2.dp)
                    else if (state.serverConfigured) SmallButton("Refresh") { state.refresh() }
                }
                val note = when {
                    !state.serverConfigured -> "No recipe server set up, so only saved recipes are listed. Set cookiecrumbles.serverUrl in local.properties."
                    state.libraryProblem != null -> "${state.libraryProblem} Showing recipes saved on this phone."
                    state.library?.isEmpty() == true -> "No recipes on the server yet."
                    else -> null
                }
                note?.let { Text(it, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)) }
            }
            items(state.rows, key = { it.id }) { (val id, val name, val subtitle, val saved) ->
                RecipeRow(
                    name = name,
                    subtitle = if (state.opening == id) "Getting the latest copy…" else subtitle,
                    trailing = if (saved) "Saved" else null,
                    onRemove = if (saved) ({ state.remove(id) }) else null,
                    onClick = { state.open(id, onCook) },
                )
            }
            item {
                RecipeRow(
                    name = SampleMeals.fryUp.name,
                    subtitle = "Sample meal, built in",
                    trailing = null,
                    onRemove = null,
                    onClick = { if (!state.busy) onCook(SampleMeals.fryUp) },
                )
            }
        }
    }
}

@Composable
private fun RecipeRow(name: String, subtitle: String, trailing: String?, onRemove: (() -> Unit)?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).background(Iron2, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = Cream, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.let { Text(it, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp)) }
        if (onRemove != null) {
            // Big enough to hit with a floury finger; removes only the phone's copy.
            Box(Modifier.size(48.dp).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
                Text("✕", color = Muted, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun SmallButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).background(Iron2, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import uk.co.undergroundbunker.cookiecrumbles.plan.Meal
import uk.co.undergroundbunker.cookiecrumbles.recipes.Recipe
import uk.co.undergroundbunker.cookiecrumbles.recipes.RecipeClient
import uk.co.undergroundbunker.cookiecrumbles.recipes.RecipeError
import uk.co.undergroundbunker.cookiecrumbles.recipes.RecipeShelf
import uk.co.undergroundbunker.cookiecrumbles.recipes.RecipeSummary
import uk.co.undergroundbunker.cookiecrumbles.recipes.hostOf
import uk.co.undergroundbunker.cookiecrumbles.recipes.toMeal

/**
 * The recipe picker: the server's library merged with recipes saved on the phone. Recipes are added on the server's
 * management page, not here. [client] is null when no server is set up; saved recipes still work.
 */
class RecipesState(
    private val client: RecipeClient?,
    private val shelf: RecipeShelf,
    private val scope: CoroutineScope,
) {
    data class Row(val id: String, val name: String, val subtitle: String, val saved: Boolean)

    var saved by mutableStateOf(load())
        private set
    var library by mutableStateOf<List<RecipeSummary>?>(null)
        private set
    var loadingLibrary by mutableStateOf(false)
        private set
    /** Why the library couldn't be loaded; saved recipes are still listed. */
    var libraryProblem by mutableStateOf<String?>(null)
        private set
    /** The recipe being fetched before cooking. */
    var opening by mutableStateOf<String?>(null)
        private set
    /** Last error or notice to show the cook. */
    var message by mutableStateOf<String?>(null)
        private set

    val serverConfigured: Boolean get() = client != null
    val busy: Boolean get() = opening != null

    /** The library, newest first, then anything only saved on this phone. */
    val rows: List<Row>
        get() {
            val savedIds = saved.map { it.id }.toSet()
            val fromServer = library.orEmpty().map { (val id, val name, val sourceUrl) ->
                Row(id, name, hostOf(sourceUrl) ?: "written by hand", saved = id in savedIds)
            }
            val serverIds = fromServer.map { it.id }.toSet()
            val onlyHere = saved.filter { it.id !in serverIds }.map { (val id, val name, val source) ->
                val where = hostOf(source?.url) ?: "written by hand"
                Row(id, name, if (library != null) "$where · only on this phone" else where, saved = true)
            }
            return fromServer + onlyHere
        }

    fun refresh() {
        val c = client ?: return
        if (loadingLibrary) return
        loadingLibrary = true
        scope.launch {
            try {
                library = c.library()
                libraryProblem = null
            } catch (e: RecipeError) {
                libraryProblem = e.message
            } finally {
                loadingLibrary = false
            }
        }
    }

    /** Get the latest copy from the server (it may have been fixed on the management page), else use the saved one. */
    fun open(id: String, onCook: (Meal) -> Unit) {
        if (busy) return
        val local = saved.firstOrNull { it.id == id }
        val c = client
        if (c == null) {
            local?.let { onCook(it.toMeal()) }
            return
        }
        opening = id
        message = null
        scope.launch {
            try {
                val recipe = c.recipe(id)
                keep(recipe)
                onCook(recipe.toMeal())
            } catch (e: RecipeError) {
                if (local != null) {
                    message = "Couldn't get the latest copy, so this is the one saved on the phone."
                    onCook(local.toMeal())
                } else {
                    message = e.message
                }
            } finally {
                opening = null
            }
        }
    }

    /** Forget the phone's copy. It stays on the server. */
    fun remove(id: String) {
        try {
            shelf.remove(id)
        } catch (e: Exception) {
            message = "Couldn't remove it from the phone."
        }
        saved = load()
    }

    fun dismissMessage() {
        message = null
    }

    private fun keep(recipe: Recipe) {
        try {
            shelf.save(recipe)
        } catch (e: Exception) {
            // Cooking still works; it just won't be there offline.
        }
        saved = load()
    }

    private fun load(): List<Recipe> = try { shelf.all() } catch (e: Exception) { emptyList() }
}

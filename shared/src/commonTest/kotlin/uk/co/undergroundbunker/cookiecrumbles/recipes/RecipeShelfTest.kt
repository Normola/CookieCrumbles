package uk.co.undergroundbunker.cookiecrumbles.recipes

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.writeString
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeShelfTest {
    private val recipe = RecipeJson.decodeFromString<Recipe>(EXAMPLE)
    private val dir = Path(SystemTemporaryDirectory, "shelf-test-${Random.nextLong().toULong()}").toString()

    @Test
    fun keepsRecipesBetweenRuns() {
        RecipeShelf(dir).save(recipe)
        val later = RecipeShelf(dir) // as if the app restarted
        assertEquals(listOf(recipe), later.all())
        assertEquals(recipe, later.get(recipe.id))
    }

    @Test
    fun savingAgainReplacesTheCopy() {
        val shelf = RecipeShelf(dir)
        shelf.save(recipe)
        shelf.save(recipe.copy(name = "Better eggs"))
        assertEquals(listOf("Better eggs"), shelf.all().map { it.name })
    }

    @Test
    fun removes() {
        val shelf = RecipeShelf(dir)
        shelf.save(recipe)
        shelf.remove(recipe.id)
        shelf.remove("never-saved")
        assertNull(shelf.get(recipe.id))
    }

    @Test
    fun skipsFilesItCantRead() {
        val shelf = RecipeShelf(dir)
        shelf.save(recipe)
        SystemFileSystem.sink(Path(dir, "recipes", "broken.json")).buffered().use { it.writeString("{not json") }
        assertEquals(listOf(recipe.id), shelf.all().map { it.id })
    }

    @Test
    fun withoutAFolderItKeepsThemInMemory() {
        val shelf = RecipeShelf(null)
        shelf.save(recipe)
        assertEquals(listOf(recipe), shelf.all())
        assertTrue(RecipeShelf(null).all().isEmpty())
    }
}

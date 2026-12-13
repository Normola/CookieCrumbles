package uk.co.undergroundbunker.cookiecrumbles.recipes

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString

/**
 * Recipes kept on the phone, one JSON file each, so they can be cooked without the server. With no [dir] (e.g. on a
 * platform that doesn't pass one yet) they're kept in memory for this run only.
 */
class RecipeShelf(dir: String?) {
    private val dir = dir?.let { Path(it, "recipes") }
    private val memory = mutableMapOf<String, Recipe>()

    init {
        this.dir?.let { SystemFileSystem.createDirectories(it) }
    }

    /** Every saved recipe, by name. Files that can't be read (an older or broken copy) are skipped. */
    fun all(): List<Recipe> {
        val d = dir ?: return memory.values.sortedBy { it.name.lowercase() }
        return SystemFileSystem.list(d)
            .filter { it.name.endsWith(".json") }
            .mapNotNull { path ->
                try {
                    RecipeJson.decodeFromString<Recipe>(SystemFileSystem.source(path).buffered().use { it.readString() })
                        .takeIf { it.formatVersion == FORMAT_VERSION }
                } catch (e: Exception) {
                    null
                }
            }
            .sortedBy { it.name.lowercase() }
    }

    fun get(id: String): Recipe? = all().firstOrNull { it.id == id }

    fun save(recipe: Recipe) {
        val d = dir ?: run { memory[recipe.id] = recipe; return }
        // Write then move, so a crash mid-write never leaves half a recipe.
        val tmp = Path(d, fileName(recipe.id) + ".tmp")
        SystemFileSystem.sink(tmp).buffered().use { it.writeString(RecipeJson.encodeToString(Recipe.serializer(), recipe)) }
        SystemFileSystem.atomicMove(tmp, Path(d, fileName(recipe.id)))
    }

    fun remove(id: String) {
        val d = dir ?: run { memory.remove(id); return }
        SystemFileSystem.delete(Path(d, fileName(id)), mustExist = false)
    }

    private fun fileName(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json"
}

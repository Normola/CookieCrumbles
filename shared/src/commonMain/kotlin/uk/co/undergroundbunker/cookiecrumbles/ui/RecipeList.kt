package uk.co.undergroundbunker.cookiecrumbles.ui

/** One recipe in the picker. */
data class RecipeRow(
    val id: String,
    val name: String,
    val subtitle: String,
    val saved: Boolean,
    val categories: List<String> = emptyList(),
    val searchTerms: List<String> = emptyList(),
    /** Unix seconds; 0 when unknown. */
    val updatedAt: Double = 0.0,
)

data class RecipeGroup(val name: String, val rows: List<RecipeRow>)

enum class RecipeSort(val label: String) { AZ("A–Z"), NEWEST("Newest") }

/** Where recipes without a category go. Always listed last. */
const val UNSORTED = "Unsorted"

/** The categories the server's parser uses, in the order of a meal. Others follow alphabetically. */
private val MEAL_ORDER = listOf("Breakfast", "Starter", "Soup", "Salad", "Main", "Side", "Dessert", "Baking", "Snack", "Sauce", "Drink")

private fun groupsOf(row: RecipeRow): List<String> =
    row.categories.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.ifEmpty { listOf(UNSORTED) }

private fun groupOrder(names: Collection<String>): List<String> {
    val known = MEAL_ORDER.filter { m -> names.any { it.equals(m, ignoreCase = true) } }
        .map { m -> names.first { it.equals(m, ignoreCase = true) } }
    val others = names.filter { n -> known.none { it.equals(n, ignoreCase = true) } && n != UNSORTED }.sortedBy { it.lowercase() }
    return known + others + listOfNotNull(UNSORTED.takeIf { it in names })
}

/** The chips to offer: every category the recipes have, Unsorted last. */
fun categoriesOf(rows: List<RecipeRow>): List<String> =
    groupOrder(rows.flatMap(::groupsOf).distinctBy { it.lowercase() })

/** True when every word of [query] appears in the name, categories, search terms or subtitle. */
fun matches(row: RecipeRow, query: String): Boolean {
    val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val haystack = (listOf(row.name, row.subtitle) + row.categories + row.searchTerms).joinToString(" ").lowercase()
    return words.all { it in haystack }
}

/**
 * Filter, sort and group the picker. A recipe with several categories appears in each group. [category] null shows
 * every group; otherwise only that one (matched ignoring case).
 */
fun arrange(rows: List<RecipeRow>, query: String = "", category: String? = null, sort: RecipeSort = RecipeSort.AZ): List<RecipeGroup> {
    val sorted = rows.filter { matches(it, query) }.let { found ->
        when (sort) {
            RecipeSort.AZ -> found.sortedBy { it.name.lowercase() }
            RecipeSort.NEWEST -> found.sortedWith(compareByDescending<RecipeRow> { it.updatedAt }.thenBy { it.name.lowercase() })
        }
    }
    val byGroup = LinkedHashMap<String, MutableList<RecipeRow>>()
    for (row in sorted) {
        for (g in groupsOf(row)) {
            val key = byGroup.keys.firstOrNull { it.equals(g, ignoreCase = true) } ?: g
            byGroup.getOrPut(key) { mutableListOf() } += row
        }
    }
    return groupOrder(byGroup.keys)
        .filter { category == null || it.equals(category, ignoreCase = true) }
        .map { RecipeGroup(it, byGroup.getValue(it)) }
}

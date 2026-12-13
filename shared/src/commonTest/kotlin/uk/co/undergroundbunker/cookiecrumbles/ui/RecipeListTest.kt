package uk.co.undergroundbunker.cookiecrumbles.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecipeListTest {
    private fun row(id: String, name: String, vararg categories: String, terms: List<String> = emptyList(), updatedAt: Double = 0.0) =
        RecipeRow(id, name, "bbc.co.uk", saved = false, categories = categories.toList(), searchTerms = terms, updatedAt = updatedAt)

    private val lamb = row("lamb", "Braised lamb", "Main", terms = listOf("ginger", "soy", "slow cook"), updatedAt = 30.0)
    private val chips = row("chips", "Oven chips", "Side", "Snack", updatedAt = 10.0)
    private val crumble = row("crumble", "Apple crumble", "dessert", updatedAt = 20.0)
    private val mystery = row("mystery", "Granny's stew")
    private val tagine = row("tagine", "Chicken tagine", "Moroccan night")
    private val all = listOf(lamb, chips, crumble, mystery, tagine)

    private fun names(groups: List<RecipeGroup>) = groups.map { (val name, val rows) -> name to rows.map { it.id } }

    @Test
    fun groupsFollowTheMealThenOthersThenUnsortedLast() {
        assertEquals(
            listOf(
                "Main" to listOf("lamb"),
                "Side" to listOf("chips"),
                "dessert" to listOf("crumble"),
                "Snack" to listOf("chips"),
                "Moroccan night" to listOf("tagine"),
                UNSORTED to listOf("mystery"),
            ),
            names(arrange(all)),
        )
        assertEquals(listOf("Main", "Side", "dessert", "Snack", "Moroccan night", UNSORTED), categoriesOf(all))
    }

    @Test
    fun aCategoryChipShowsOnlyThatGroupIgnoringCase() {
        assertEquals(listOf("dessert" to listOf("crumble")), names(arrange(all, category = "Dessert")))
        assertEquals(listOf(UNSORTED to listOf("mystery")), names(arrange(all, category = UNSORTED)))
    }

    @Test
    fun searchNeedsEveryWordSomewhere() {
        assertEquals(listOf("lamb"), arrange(all, query = "Ginger  lamb").flatMap { it.rows }.map { it.id })
        assertEquals(listOf("chips", "chips"), arrange(all, query = "chips").flatMap { it.rows }.map { it.id })
        assertTrue(arrange(all, query = "ginger chips").isEmpty())
        assertEquals(listOf("crumble"), arrange(all, query = "DESSERT").flatMap { it.rows }.map { it.id })
        assertEquals(all.size, arrange(all, query = "bbc").flatMap { it.rows }.distinct().size)
    }

    @Test
    fun newestFirstWithinEachGroup() {
        val a = row("a", "A", "Main", updatedAt = 1.0)
        val b = row("b", "B", "Main", updatedAt = 5.0)
        val c = row("c", "C", "Main", updatedAt = 3.0)
        assertEquals(listOf("a", "b", "c"), arrange(listOf(c, b, a)).single().rows.map { it.id })
        assertEquals(listOf("b", "c", "a"), arrange(listOf(c, b, a), sort = RecipeSort.NEWEST).single().rows.map { it.id })
    }
}

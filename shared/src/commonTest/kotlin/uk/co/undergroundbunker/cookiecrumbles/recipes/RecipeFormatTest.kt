package uk.co.undergroundbunker.cookiecrumbles.recipes

import uk.co.undergroundbunker.cookiecrumbles.plan.CookingSession
import uk.co.undergroundbunker.cookiecrumbles.plan.Prep
import uk.co.undergroundbunker.cookiecrumbles.plan.StepKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The example from the server's docs/recipe-format.md, plus a field this app doesn't know yet. */
const val EXAMPLE = """
{
  "formatVersion": 1,
  "id": "6f1c0e8a-2d4b-4f7e-9a51-0c3b8d2e7f10",
  "name": "Eggs on toast",
  "serves": 2,
  "source": { "url": "https://www.example.com/eggs", "title": "Eggs on toast" },
  "stations": ["Pan", "Toaster", "Counter"],
  "somethingNew": true,
  "dishes": [
    {
      "id": "scrambled-eggs",
      "name": "Scrambled eggs",
      "color": "#D9614A",
      "steps": [
        {
          "id": "scrambled-eggs-1",
          "title": "Melt butter",
          "how": "Melt a knob of butter on medium-low",
          "station": "Pan",
          "durationSec": 60,
          "kind": "fixed",
          "prep": { "text": "Whisk 4 eggs with a splash of milk", "leadSec": 120 },
          "handsOnSec": 15,
          "leewaySec": 30
        },
        {
          "id": "scrambled-eggs-2",
          "title": "Stir",
          "how": "Pour in the eggs and stir slowly",
          "station": "Pan",
          "durationSec": 120,
          "kind": "until_ready",
          "cue": "until just set",
          "handsOnSec": 20,
          "leewaySec": 0
        }
      ]
    },
    {
      "id": "toast",
      "name": "Toast",
      "color": "not a colour",
      "steps": [
        { "id": "toast-1", "title": "Keep warm", "how": "Keep it warm", "station": "Toaster", "durationSec": 60, "kind": "can_wait" }
      ]
    }
  ],
  "ingredients": [
    { "name": "Eggs", "quantity": "4", "dishId": "scrambled-eggs" },
    { "name": "Butter", "note": "unsalted" }
  ]
}
"""

class RecipeFormatTest {
    private val recipe = RecipeJson.decodeFromString<Recipe>(EXAMPLE)

    @Test
    fun readsTheServersFormat() {
        assertEquals("Eggs on toast", recipe.name)
        assertEquals(2, recipe.serves)
        assertEquals("unsalted", recipe.ingredients[1].note)
        assertNull(recipe.ingredients[1].quantity)
    }

    @Test
    fun becomesAMealTheCookingScreenCanRun() {
        val meal = recipe.toMeal()
        assertEquals(listOf("Pan", "Toaster", "Counter"), meal.stations)
        (val color, val steps) = meal.dishes[0] // the eggs
        assertEquals(0xFFD9614A, color)
        assertEquals(Prep("Whisk 4 eggs with a splash of milk", 120), steps[0].prep)
        assertEquals(StepKind.UNTIL_READY, steps[1].kind)
        assertEquals("until just set", steps[1].cue)
        assertEquals(15, steps[0].handsOnSec)
        (val kind, val handsOnSec) = meal.dishes[1].steps[0] // the toast
        assertEquals(StepKind.CAN_WAIT, kind)
        assertEquals(20, handsOnSec) // default when left out
        assertEquals(0xFF9AA5B1, meal.dishes[1].color) // unreadable colour falls back to grey
        // And the planner accepts it.
        val session = CookingSession(meal)
        assertTrue(session.serveAtSec > 0)
    }

    @Test
    fun savesAndReadsBackTheSame() {
        val again = RecipeJson.decodeFromString<Recipe>(RecipeJson.encodeToString(Recipe.serializer(), recipe))
        assertEquals(recipe, again)
    }

    @Test
    fun hostsForTheList() {
        assertEquals("example.com", hostOf("https://www.example.com/eggs"))
        assertEquals("localhost", hostOf("http://localhost:8080/x"))
        assertNull(hostOf(null))
    }
}

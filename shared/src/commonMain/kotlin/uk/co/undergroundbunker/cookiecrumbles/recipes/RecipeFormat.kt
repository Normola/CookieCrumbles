package uk.co.undergroundbunker.cookiecrumbles.recipes

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uk.co.undergroundbunker.cookiecrumbles.plan.Dish
import uk.co.undergroundbunker.cookiecrumbles.plan.Meal
import uk.co.undergroundbunker.cookiecrumbles.plan.Prep
import uk.co.undergroundbunker.cookiecrumbles.plan.Step
import uk.co.undergroundbunker.cookiecrumbles.plan.StepKind

/**
 * The recipe JSON the server sends, format version 1. The contract is docs/recipe-format.md in the (private) server
 * repo; these classes mirror it. Fields the app doesn't know are ignored, so the server can add optional ones.
 */
const val FORMAT_VERSION = 1

val RecipeJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false // optional fields are left out, as the server does
}

@Serializable
data class Recipe(
    val formatVersion: Int,
    val id: String,
    val name: String,
    val serves: Int? = null,
    val source: Source? = null,
    val stations: List<String>,
    val dishes: List<RecipeDish>,
    val ingredients: List<Ingredient> = emptyList(),
    /** Empty means unsorted. */
    val categories: List<String> = emptyList(),
    val searchTerms: List<String> = emptyList(),
)

@Serializable
data class Source(val url: String? = null, val title: String? = null)

@Serializable
data class RecipeDish(
    val id: String,
    val name: String,
    /** `#RRGGBB`. */
    val color: String,
    val steps: List<RecipeStep>,
)

@Serializable
data class RecipeStep(
    val id: String,
    val title: String,
    val how: String,
    val station: String,
    val durationSec: Int,
    val kind: Kind = Kind.FIXED,
    val cue: String? = null,
    val prep: RecipePrep? = null,
    val handsOnSec: Int = 20,
    val leewaySec: Int = 0,
)

@Serializable
enum class Kind {
    @SerialName("fixed") FIXED,
    @SerialName("until_ready") UNTIL_READY,
    @SerialName("can_wait") CAN_WAIT,
}

@Serializable
data class RecipePrep(val text: String, val leadSec: Int)

@Serializable
data class Ingredient(
    val name: String,
    val quantity: String? = null,
    val dishId: String? = null,
    val note: String? = null,
)

/** One line of the server's library, from `GET /v1/recipes`. */
@Serializable
data class RecipeSummary(
    val id: String,
    val name: String,
    val sourceUrl: String? = null,
    /** Unix seconds. */
    val updatedAt: Double = 0.0,
    val categories: List<String> = emptyList(),
    val searchTerms: List<String> = emptyList(),
)

/** The plan the cooking screen runs. */
fun Recipe.toMeal(): Meal = Meal(name = name, stations = stations, dishes = dishes.map(RecipeDish::toDish))

private fun RecipeDish.toDish() = Dish(id = id, name = name, color = parseColor(color), steps = steps.map(RecipeStep::toStep))

private fun RecipeStep.toStep() = Step(
    id = id,
    title = title,
    how = how,
    station = station,
    durationSec = durationSec,
    kind = when (kind) {
        Kind.FIXED -> StepKind.FIXED
        Kind.UNTIL_READY -> StepKind.UNTIL_READY
        Kind.CAN_WAIT -> StepKind.CAN_WAIT
    },
    cue = cue,
    prep = prep?.toPrep(),
    handsOnSec = handsOnSec,
    leewaySec = leewaySec,
)

private fun RecipePrep.toPrep() = Prep(text, leadSec)

/** `#RRGGBB` to opaque ARGB; a soft grey if the server ever sends something else. */
internal fun parseColor(hex: String): Long {
    val digits = hex.removePrefix("#")
    val rgb = if (digits.length == 6) digits.toLongOrNull(16) else null
    return 0xFF000000L or (rgb ?: 0x9AA5B1L)
}

/** The host a recipe came from, for list subtitles: "www.bbc.co.uk" becomes "bbc.co.uk". */
fun hostOf(url: String?): String? =
    url?.substringAfter("://", "")?.substringBefore('/')?.substringBefore(':')?.removePrefix("www.")?.takeIf { it.isNotEmpty() }

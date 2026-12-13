package uk.co.undergroundbunker.cookiecrumbles.plan

/** How a step's duration behaves when the plan changes. */
enum class StepKind {
    /** Takes exactly its duration (e.g. "fry side 1 for 4 min"). */
    FIXED,

    /** Duration is an estimate; the step lasts until the cook taps Done (e.g. "toast until golden"). */
    UNTIL_READY,

    /** Can stretch or shrink to fill time (e.g. "keep warm", "keep on low"). Its duration is only the default. */
    CAN_WAIT,
}

/** Something to get ready before a step, and how long before the step it takes. */
data class Prep(val text: String, val leadSec: Int)

data class Step(
    val id: String,
    val title: String,
    /** The instruction shown and spoken when the step starts. */
    val how: String,
    val station: String,
    val durationSec: Int,
    val kind: StepKind = StepKind.FIXED,
    /** For UNTIL_READY steps: what "ready" looks like, e.g. "until golden". */
    val cue: String? = null,
    val prep: Prep? = null,
    /** How long starting this step keeps the cook's hands busy (laying rashers, pouring eggs). */
    val handsOnSec: Int = 20,
    /**
     * How long this step can safely run over: the grill can preheat longer, scrambled eggs can't wait.
     * For a dish's last step, how long the finished food can sit. Ignored for CAN_WAIT steps, which always can.
     */
    val leewaySec: Int = 0,
)

data class Dish(
    val id: String,
    val name: String,
    /** ARGB colour used for this dish's blocks. */
    val color: Long,
    val steps: List<Step>,
) {
    val totalSec: Int get() = steps.sumOf { it.durationSec }
}

data class Meal(
    val name: String,
    val dishes: List<Dish>,
    /** Display order of station lanes. */
    val stations: List<String>,
) {
    val steps: List<Step> get() = dishes.flatMap { it.steps }
}

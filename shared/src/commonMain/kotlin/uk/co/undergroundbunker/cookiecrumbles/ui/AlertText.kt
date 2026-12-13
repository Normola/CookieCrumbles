package uk.co.undergroundbunker.cookiecrumbles.ui

import uk.co.undergroundbunker.cookiecrumbles.plan.Alert
import uk.co.undergroundbunker.cookiecrumbles.plan.AlertKind
import uk.co.undergroundbunker.cookiecrumbles.plan.StepKind
import kotlin.math.abs
import kotlin.math.roundToInt

/** The words for one alert: shown on the full-screen flash and spoken aloud. */
data class AlertText(val small: String, val big: String, val sub: String, val speech: String?)

/** Where alerts go besides the screen: sound, speech, vibration. Implemented per platform. */
interface AlertOutput {
    fun deliver(alert: Alert, text: AlertText)

    object None : AlertOutput {
        override fun deliver(alert: Alert, text: AlertText) {}
    }
}

/** m:ss, with a minus sign for negative times. */
fun fmt(sec: Double): String {
    val s = abs(sec).roundToInt()
    return (if (sec < 0) "−" else "") + "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** A duration as it would be said aloud. */
fun spoken(sec: Double): String {
    val t = sec.roundToInt()
    return when {
        t >= 90 -> "${(t / 60.0).roundToInt()} minutes"
        t >= 60 -> "about a minute"
        else -> "$t seconds"
    }
}

private fun String.withoutUntil() = removePrefix("until ")

fun alertText(a: Alert): AlertText {
    val dish = a.dish?.name.orEmpty()
    val step = a.step
    val prep = step?.prep?.text.orEmpty()
    return when (a.kind) {
        AlertKind.PREP -> AlertText(
            "Get ready · $dish", prep,
            "Needed in ${fmt(a.leadSec)} for: ${step?.title?.lowercase()}",
            "$dish. In ${spoken(a.leadSec)}, you will need: $prep.",
        )
        AlertKind.NEXT -> AlertText(
            "Next up · $dish", step?.how.orEmpty(),
            "In ${fmt(a.leadSec)}" + if (a.prepMissing) ". Not ready yet: $prep" else "",
            "Coming up, $dish: ${step?.how}." + if (a.prepMissing) " Is this ready? $prep." else "",
        )
        AlertKind.NOW -> AlertText(
            "Now · $dish", step?.how.orEmpty(),
            if (step?.kind == StepKind.UNTIL_READY) "Cook ${step.cue}, then tap Done." else "${fmt(step?.durationSec?.toDouble() ?: 0.0)} on the timer",
            "Now. $dish. ${step?.how}.",
        )
        AlertKind.HOLD -> AlertText(
            "Check · $dish", "Is it ${step?.cue?.withoutUntil()}?",
            "Dishes that haven't started yet wait for you.",
            "Check the ${dish.lowercase()}. Tap done when ${step?.cue?.withoutUntil()}.",
        )
        AlertKind.WAIT -> AlertText(
            "Waiting on you · $dish", prep,
            "$dish can't start until this is done. Dishes that haven't started wait too.",
            "$dish is waiting for: $prep. Tick it when it's ready.",
        )
        AlertKind.SERVE -> AlertText("All done", "Plate up!", "Everything is ready.", "Everything is ready. Plate up!")
        AlertKind.REPLAN -> AlertText(
            "New plan",
            when {
                a.servedEarlierBySec > 0 -> "Serving ${fmt(a.servedEarlierBySec)} earlier"
                a.servedLaterBySec > 0 -> "Serving ${fmt(a.servedLaterBySec)} later"
                else -> "Serve time unchanged"
            },
            a.bottleneck?.let { "${it.name} sets the serve time" }.orEmpty(),
            when {
                a.servedEarlierBySec > 0 -> "New plan. Serving ${spoken(a.servedEarlierBySec)} earlier."
                a.servedLaterBySec > 0 -> "New plan. Serving ${spoken(a.servedLaterBySec)} later."
                else -> null
            },
        )
    }
}

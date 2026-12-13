package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import uk.co.undergroundbunker.cookiecrumbles.plan.Alert
import uk.co.undergroundbunker.cookiecrumbles.plan.AlertKind
import uk.co.undergroundbunker.cookiecrumbles.plan.CookingSession
import uk.co.undergroundbunker.cookiecrumbles.plan.Meal
import uk.co.undergroundbunker.cookiecrumbles.plan.PlannedStep
import uk.co.undergroundbunker.cookiecrumbles.plan.StepStatus
import kotlin.time.TimeSource

/**
 * UI-side wrapper around a [CookingSession]: owns the clock and the alert overlay.
 * [onLeave] goes back to the recipe list; offered before the clock starts and once the meal is served.
 */
class CookingState(val meal: Meal, private val output: AlertOutput, val onLeave: (() -> Unit)? = null) {
    val session = CookingSession(meal)

    /**
     * Cooking-clock seconds. Runs at [speed]× real time while [running].
     * Snapshot state, so every countdown that reads it redraws as it changes.
     */
    var clock by mutableDoubleStateOf(0.0)
        private set

    /** Bumped every frame; read it to redraw with the clock. */
    var frame by mutableLongStateOf(0L)
        private set
    var running by mutableStateOf(false)
        private set

    /** Test control: how many cooking seconds pass per real second. */
    var speed by mutableStateOf(1)
        private set
    var overlay by mutableStateOf<Alert?>(null)
        private set
    var sheetOpen by mutableStateOf(true)

    /** The cooking step whose Done now / +time panel is open. */
    var selected by mutableStateOf<String?>(null)
        private set

    /** Block positions from the last timeline draw, for tap hit-testing. Not observable. */
    internal val hitRects = mutableListOf<Pair<Rect, String>>()

    private var last: TimeSource.Monotonic.ValueTimeMark? = null
    private var skip = 0.0

    val plan: List<PlannedStep> get() = session.snapshot()

    fun onFrame() {
        val mark = TimeSource.Monotonic.markNow()
        val dt = last?.let { (mark - it).inWholeMilliseconds / 1000.0 } ?: 0.0
        last = mark
        if (running) clock += dt * speed
        clock += skip
        skip = 0.0
        session.tick(clock).forEach(::deliver)
        if (session.served) running = false
        frame++
    }

    private fun deliver(a: Alert) {
        val text = alertText(a)
        output.deliver(a, text)
        if (a.kind != AlertKind.REPLAN || a.servedEarlierBySec > 0 || a.servedLaterBySec > 0) overlay = a
    }

    // ---- actions ----

    fun start() {
        if (session.started) return
        session.begin()
        running = true
        sheetOpen = false
    }

    fun togglePause() {
        if (session.started && !session.served) running = !running
    }

    fun cycleSpeed() {
        speed = when (speed) { 1 -> 10; 10 -> 30; 30 -> 60; else -> 1 }
    }

    fun skipMinute() {
        if (session.started && !session.served) skip += 60
    }

    fun togglePrep(stepId: String) = setPrep(stepId, !session.planned(stepId).prepReady)

    /** Ticking prep never starts the clock by itself: the cook presses Start when ready. */
    fun setPrep(stepId: String, ready: Boolean = true) = session.setPrepReady(stepId, ready)

    fun done(stepId: String) { session.markDone(stepId); if (selected == stepId) selected = null }

    fun addTime(stepId: String, sec: Int) { session.addTime(stepId, sec); selected = null }

    fun untilISay(stepId: String) { session.untilISay(stepId); selected = null }

    /** Open the adjust panel for a step, if it's cooking. Null closes it. */
    fun select(stepId: String?) { selected = stepId?.takeIf { session.isAdjustable(it) } }

    /** Select the cooking step under a tap on the timeline (with a little slack for fingers). */
    fun tapTimeline(at: Offset, slackPx: Float) {
        hitRects.firstOrNull { (r, id) -> r.inflate(slackPx).contains(at) && session.isAdjustable(id) }
            ?.let { select(it.second) }
    }

    /** Steps cooking right now (including ones waiting for Done). */
    fun onTheHeat(plan: List<PlannedStep>) =
        plan.filter { it.status == StepStatus.ACTIVE || it.status == StepStatus.HOLD }

    fun dismiss() { overlay = null }

    /** What to do next: anything waiting on the cook first, then the soonest upcoming step. */
    fun nextStep(plan: List<PlannedStep>): PlannedStep? =
        plan.firstOrNull { it.status == StepStatus.WAITING_ON_PREP || it.status == StepStatus.HOLD }
            ?: plan.filter { it.status == StepStatus.UP }.minByOrNull { it.startSec }

    /** The step after [p], if it's close enough that the cook should know it's coming straight after. */
    fun thenStep(plan: List<PlannedStep>, p: PlannedStep): PlannedStep? =
        plan.filter { it !== p && it.status == StepStatus.UP && it.startSec >= p.startSec && it.startSec - p.startSec <= 90 }
            .minByOrNull { it.startSec }

    /** Before cooking: just the start list. While cooking: prep needed in the next 15 minutes, soonest first. */
    fun prepList(plan: List<PlannedStep>): List<PlannedStep> =
        if (!session.started) plan.filter { it.step in session.setupItems }
        else plan.filter { (val step, val status, val startSec) -> step.prep != null && status == StepStatus.UP && startSec - clock <= 900 }
            .sortedBy { it.startSec }
}

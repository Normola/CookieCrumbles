package uk.co.undergroundbunker.cookiecrumbles.plan

import kotlin.math.max

/** User-tunable alert and planning settings. */
data class PlanSettings(
    /** Extra warning added before every prep alert, on top of the prep's own lead time. */
    val prepMarginSec: Int = 30,
    /** How long before a step starts the "next up" alert fires. */
    val nextWarnSec: Int = 20,
    /** If true, a dish's first step (or a step after a CAN_WAIT step) waits until its prep is ticked. */
    val waitForPrep: Boolean = true,
)

enum class StepStatus { UP, WAITING_ON_PREP, ACTIVE, HOLD, DONE }

enum class AlertKind {
    /** Do this prep now; the step needs it in [Alert.leadSec]. */
    PREP,
    /** The step starts in [Alert.leadSec]. */
    NEXT,
    /** The step starts now. */
    NOW,
    /** An UNTIL_READY step has passed its estimate; check it and tap Done. */
    HOLD,
    /** A step can't start until its prep is ticked. */
    WAIT,
    /** Everything is done. */
    SERVE,
    /** The plan changed after a Done or a prep tick. */
    REPLAN,
}

data class Alert(
    val kind: AlertKind,
    /** Cooking-clock time the alert fired, in seconds. */
    val atSec: Double,
    val step: Step? = null,
    val dish: Dish? = null,
    /** Seconds until the step starts (PREP, NEXT). */
    val leadSec: Double = 0.0,
    /** Set when [step]'s prep has not been ticked yet (NEXT alerts nag about it). */
    val prepMissing: Boolean = false,
    /** REPLAN: how many seconds earlier serving moved (0 if unchanged). */
    val servedEarlierBySec: Double = 0.0,
    /** REPLAN: the dish that now sets the serve time. */
    val bottleneck: Dish? = null,
)

/** One step's place in the current plan. */
data class PlannedStep(
    val step: Step,
    val dish: Dish,
    val startSec: Double,
    val endSec: Double,
    val status: StepStatus,
    /** When the prep alert fires (null if the step has no prep). */
    val prepAlertSec: Double?,
    val prepReady: Boolean,
)

/** An alert the current plan expects to fire later, for scheduling OS notifications. */
data class ScheduledAlert(val kind: AlertKind, val atSec: Double, val step: Step?, val dish: Dish?)

/**
 * A live cooking session. Pure logic: the caller supplies the clock via [tick].
 *
 * Re-planning rules:
 * - [serveAtSec] is the time everything aims to finish together.
 * - A dish that hasn't started is scheduled backwards from it.
 * - A dish that has started is chained from its actual start (food can't be paused),
 *   except CAN_WAIT steps, which stretch or shrink to reach the serve time.
 * - The serve time is pushed later whenever a dish can't make it (held steps, prep not ready),
 *   and pulled as early as possible whenever a step is marked Done or a waiting prep is ticked.
 */
class CookingSession(val meal: Meal, var settings: PlanSettings = PlanSettings()) {

    private class Runtime(val step: Step, val dish: Dish, val index: Int) {
        var start = 0.0
        var end = 0.0
        var startedAt: Double? = null
        var doneAt: Double? = null
        var prepReady = false
        var skipGate = false
        var firedPrep = false
        var firedNextFor: Double? = null
        var firedNow = false
        var firedHold = false
        var firedWait = false
    }

    private val runtimes: List<Runtime> =
        meal.dishes.flatMap { d -> d.steps.mapIndexed { i, s -> Runtime(s, d, i) } }
    private val byId = runtimes.associateBy { it.step.id }
    private val byDish = runtimes.groupBy { it.dish.id }

    var nowSec = 0.0
        private set
    var started = false
        private set
    var serveAtSec: Double = meal.dishes.maxOf { it.totalSec }.toDouble()
        private set
    var served = false
        private set

    private enum class Replan { NONE, LOUD, QUIET }
    private var replan = Replan.NONE
    private val pending = mutableListOf<Alert>()

    /** Prep to do before the clock starts: short prep needed in the first two minutes of cooking. */
    val setupItems: List<Step>

    init {
        plan()
        setupItems = runtimes
            .filter { r -> r.step.prep.let { it != null && it.leadSec <= 300 } && prepAlertAt(r)!! < 120 }
            .map { it.step }
    }

    // ---- actions ----

    /** Start the cooking clock. Setup items not ticked by now won't hold their step back. */
    fun begin() {
        if (started) return
        runtimes.filter { it.step in setupItems && !it.prepReady }.forEach { it.skipGate = true }
        started = true
    }

    /** True once every setup item is ticked; the UI can then start automatically. */
    val setupComplete: Boolean get() = setupItems.all { byId.getValue(it.id).prepReady }

    fun setPrepReady(stepId: String, ready: Boolean = true) {
        val r = byId.getValue(stepId)
        r.prepReady = ready
        if (ready && started && r.startedAt == null && nowSec >= r.start) { replan = Replan.QUIET; plan() }
    }

    /** Mark an UNTIL_READY step done (early or late). Ignored for other steps or steps not yet started. */
    fun markDone(stepId: String) {
        val r = byId.getValue(stepId)
        if (r.step.kind != StepKind.UNTIL_READY || r.doneAt != null || r.startedAt == null) return
        r.doneAt = nowSec
        replan = Replan.LOUD
        plan() // re-plan at the moment of the tap; any resulting alert is returned by the next tick
    }

    /** Advance the clock to [nowSec] and return the alerts that fired since the last tick. */
    fun tick(nowSec: Double): List<Alert> {
        this.nowSec = nowSec
        plan()
        if (started) check()
        return pending.toList().also { pending.clear() }
    }

    // ---- queries ----

    fun snapshot(): List<PlannedStep> = runtimes.map {
        PlannedStep(it.step, it.dish, it.start, it.end, status(it), prepAlertAt(it), it.prepReady)
    }

    fun statusOf(stepId: String): StepStatus = status(byId.getValue(stepId))

    fun planned(stepId: String): PlannedStep = snapshot().first { it.step.id == stepId }

    /**
     * Alerts the current plan expects later, soonest first. Use to schedule OS notifications
     * (e.g. iOS local notifications) and re-run after every plan change.
     */
    fun upcomingAlerts(): List<ScheduledAlert> {
        val out = mutableListOf<ScheduledAlert>()
        for (r in runtimes) {
            val st = status(r)
            if (st == StepStatus.DONE) continue
            if (st == StepStatus.UP) {
                prepAlertAt(r)?.let { if (!r.prepReady && !r.firedPrep && it > nowSec) out += ScheduledAlert(AlertKind.PREP, it, r.step, r.dish) }
                val nextAt = r.start - settings.nextWarnSec
                if (r.firedNextFor == null && nextAt > nowSec) out += ScheduledAlert(AlertKind.NEXT, nextAt, r.step, r.dish)
                out += ScheduledAlert(AlertKind.NOW, r.start, r.step, r.dish)
            }
            if (r.step.kind == StepKind.UNTIL_READY && !r.firedHold) {
                out += ScheduledAlert(AlertKind.HOLD, r.start + r.step.durationSec, r.step, r.dish)
            }
        }
        if (!served) out += ScheduledAlert(AlertKind.SERVE, serveAtSec, null, null)
        return out.filter { it.atSec >= nowSec }.sortedBy { it.atSec }
    }

    // ---- planning ----

    private fun prepAlertAt(r: Runtime): Double? =
        r.step.prep?.let { r.start - it.leadSec - settings.prepMarginSec }

    private fun after(steps: List<Runtime>, i: Int) = steps.drop(i + 1).sumOf { it.step.durationSec }

    /** Earliest this dish can finish, given what has already started. */
    private fun laneMin(steps: List<Runtime>): Double {
        if (steps.first().startedAt == null) return nowSec + steps.sumOf { it.step.durationSec }
        var c = nowSec
        for (r in steps) {
            val at = r.startedAt
            if (at != null) {
                c = when (r.step.kind) {
                    StepKind.UNTIL_READY -> r.doneAt ?: max(at + r.step.durationSec, nowSec + EPS)
                    StepKind.CAN_WAIT -> at // can end any time once started, so never holds up serving
                    StepKind.FIXED -> at + r.step.durationSec
                }
            } else if (r.step.kind != StepKind.CAN_WAIT) {
                c = max(c, nowSec) + r.step.durationSec // a step not yet started can't begin in the past
            }
        }
        return c
    }

    private fun layout(steps: List<Runtime>) {
        var c = if (steps.first().startedAt == null) serveAtSec - steps.sumOf { it.step.durationSec } else nowSec
        steps.forEachIndexed { i, r ->
            val st = r.startedAt ?: c
            r.start = st
            r.end = when (r.step.kind) {
                StepKind.UNTIL_READY -> r.doneAt ?: max(st + r.step.durationSec, nowSec + EPS)
                StepKind.CAN_WAIT -> max(st, serveAtSec - after(steps, i))
                StepKind.FIXED -> st + r.step.durationSec
            }
            c = r.end
        }
    }

    private fun gated(r: Runtime): Boolean {
        val prev = if (r.index > 0) byDish.getValue(r.dish.id)[r.index - 1] else null
        return settings.waitForPrep && r.step.prep != null && !r.prepReady && !r.skipGate &&
            r.startedAt == null && (prev == null || prev.step.kind == StepKind.CAN_WAIT)
    }

    /** Steps whose planned start has arrived begin at that planned time, not at the (later) tick that noticed. */
    private fun markStarted(firstStepsOnly: Boolean = false) {
        if (!started) return
        for (r in runtimes) {
            if (firstStepsOnly && r.index > 0) continue
            if (r.startedAt == null && nowSec >= r.start && !gated(r)) r.startedAt = r.start
        }
    }

    private fun plan() {
        // Before re-planning, so a tick landing just after a dish's start doesn't count that dish as late.
        // Only first steps: later steps chain from their dish's actual progress and are marked after layout.
        markStarted(firstStepsOnly = true)
        val lanes = meal.dishes.map { byDish.getValue(it.id) }
        val mins = lanes.map(::laneMin)
        val need = mins.max()
        if (replan != Replan.NONE) {
            val old = serveAtSec
            serveAtSec = need
            val earlier = old - need
            if (earlier > 2 || (replan == Replan.LOUD && need > nowSec)) {
                pending += Alert(
                    AlertKind.REPLAN, nowSec,
                    servedEarlierBySec = if (earlier > 2) earlier else 0.0,
                    bottleneck = meal.dishes[mins.indexOf(need)],
                )
            }
            replan = Replan.NONE
        } else {
            serveAtSec = max(serveAtSec, need)
        }
        lanes.forEach(::layout)
        // And after, for steps the new layout has just made due (e.g. the step after one marked Done).
        markStarted()
    }

    private fun status(r: Runtime): StepStatus = when {
        !started || nowSec < r.start -> StepStatus.UP
        r.startedAt == null -> StepStatus.WAITING_ON_PREP
        r.step.kind == StepKind.UNTIL_READY -> when {
            r.doneAt != null -> StepStatus.DONE
            nowSec >= r.start + r.step.durationSec -> StepStatus.HOLD
            else -> StepStatus.ACTIVE
        }
        nowSec >= r.end -> StepStatus.DONE
        else -> StepStatus.ACTIVE
    }

    // ---- alerts ----

    private fun check() {
        for (dish in meal.dishes) {
            var blocked = false
            for (r in byDish.getValue(dish.id)) {
                val st = status(r)
                if (st == StepStatus.DONE) continue
                if (blocked) {
                    if (st == StepStatus.UP) { r.firedNextFor = null; r.firedNow = false }
                    continue
                }
                if (st == StepStatus.HOLD) {
                    if (!r.firedHold) { r.firedHold = true; fire(AlertKind.HOLD, r) }
                    blocked = true; continue
                }
                if (st == StepStatus.WAITING_ON_PREP) {
                    if (!r.firedWait) { r.firedWait = true; fire(AlertKind.WAIT, r) }
                    blocked = true; continue
                }
                if (st == StepStatus.UP) {
                    val prepAt = prepAlertAt(r)
                    if (prepAt != null && !r.firedPrep && !r.prepReady && nowSec >= prepAt) {
                        r.firedPrep = true; fire(AlertKind.PREP, r)
                    }
                    // A re-plan pushed the step later after we warned: warn again when it's close.
                    r.firedNextFor?.let { if (r.start - it > 15) r.firedNextFor = null }
                    if (r.firedNextFor == null && nowSec >= r.start - settings.nextWarnSec && r.start - nowSec > 1) {
                        r.firedNextFor = r.start; fire(AlertKind.NEXT, r)
                    }
                }
                if (!r.firedNow && nowSec >= r.start) {
                    r.firedNow = true; r.firedNextFor = r.start; fire(AlertKind.NOW, r)
                }
            }
        }
        if (!served && runtimes.all { status(it) == StepStatus.DONE }) {
            served = true
            pending += Alert(AlertKind.SERVE, nowSec)
        }
    }

    private fun fire(kind: AlertKind, r: Runtime) {
        pending += Alert(
            kind, nowSec, r.step, r.dish,
            leadSec = r.start - nowSec,
            prepMissing = r.step.prep != null && !r.prepReady,
        )
    }

    private companion object {
        const val EPS = 0.01
    }
}

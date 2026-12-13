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
    /** Move forgiving steps so two hands-on actions never land at once. */
    val avoidClashes: Boolean = true,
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
    /** REPLAN: how many seconds later serving moved, after time was added to a step. */
    val servedLaterBySec: Double = 0.0,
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
    /** The step's kind as currently planned: a step switched to "until I say" reports UNTIL_READY. */
    val kind: StepKind,
    /** Seconds this step was moved to avoid a clash: positive is later (the step before runs long), negative earlier. */
    val nudgeSec: Double = 0.0,
    /** The dish this step was moved to make room for. */
    val madeWayFor: Dish? = null,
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
        /** Time the cook added with +1 min / +3 min. */
        var extraSec = 0.0
        /** Switched to "until I say": behaves as UNTIL_READY from now on. */
        var openEnded = false
        val kind get() = if (openEnded) StepKind.UNTIL_READY else step.kind
        val dur get() = step.durationSec + extraSec
        /** Clash avoidance: seconds this step's start was moved from its natural place. */
        var nudge = 0.0
        var madeWayFor: Dish? = null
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
    private val lanes: List<List<Runtime>> = meal.dishes.map { byDish.getValue(it.id) }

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

    /** True if [stepId] is cooking right now and the cook can end or extend it. */
    fun isAdjustable(stepId: String): Boolean = byId.getValue(stepId).let { canAdjust(it) }

    private fun canAdjust(r: Runtime) = started && r.startedAt != null && r.doneAt == null && nowSec < r.end + EPS

    /**
     * End a cooking step now: an UNTIL_READY step that's ready, or any step finishing early ("the bacon's catching").
     * The dish's next step starts immediately and everything re-plans.
     */
    fun markDone(stepId: String) {
        val r = byId.getValue(stepId)
        if (!canAdjust(r)) return
        r.doneAt = nowSec
        replan = Replan.LOUD
        plan() // re-plan at the moment of the tap; any resulting alert is returned by the next tick
    }

    /** Give a cooking step more time ("bacon's still pink"). The rest of its dish shifts; serving may move later. */
    fun addTime(stepId: String, sec: Int) {
        val r = byId.getValue(stepId)
        if (!canAdjust(r) || r.step.kind == StepKind.CAN_WAIT) return
        // For a held UNTIL_READY step, the new estimate counts from now.
        if (r.kind == StepKind.UNTIL_READY && nowSec > r.startedAt!! + r.dur) r.extraSec = nowSec - r.startedAt!! - r.step.durationSec
        r.extraSec += sec
        r.firedHold = false // check again when the new estimate runs out
        val old = serveAtSec
        plan()
        val later = serveAtSec - old
        if (later > 2) pending += Alert(AlertKind.REPLAN, nowSec, servedLaterBySec = later, bottleneck = r.dish)
    }

    /** Stop timing a cooking step: it holds until the cook taps Done. */
    fun untilISay(stepId: String) {
        val r = byId.getValue(stepId)
        if (!canAdjust(r) || r.step.kind == StepKind.CAN_WAIT || r.kind == StepKind.UNTIL_READY) return
        r.openEnded = true
        // Already past its time: hold straight away, without a "check" alert for something just decided.
        r.firedHold = nowSec >= r.startedAt!! + r.dur
        plan()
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
        PlannedStep(it.step, it.dish, it.start, it.end, status(it), prepAlertAt(it), it.prepReady, it.kind, it.nudge, it.madeWayFor)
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
            if (r.kind == StepKind.UNTIL_READY && !r.firedHold) {
                out += ScheduledAlert(AlertKind.HOLD, holdAt(r), r.step, r.dish)
            }
        }
        if (!served) out += ScheduledAlert(AlertKind.SERVE, serveAtSec, null, null)
        return out.filter { it.atSec >= nowSec }.sortedBy { it.atSec }
    }

    // ---- planning ----

    private fun prepAlertAt(r: Runtime): Double? =
        r.step.prep?.let { r.start - it.leadSec - settings.prepMarginSec }

    private fun after(steps: List<Runtime>, i: Int) = steps.drop(i + 1).sumOf { it.dur }

    /**
     * Earliest this dish can finish, given what has already started.
     * [keepRests]: count the planned length of CAN_WAIT steps that haven't started (e.g. a 2-minute rest).
     * Rests are kept when pulling serving earlier, but may shrink to absorb a delay.
     */
    private fun laneMin(steps: List<Runtime>, keepRests: Boolean = false): Double {
        if (steps.first().startedAt == null) return nowSec + steps.sumOf { it.dur }
        var c = nowSec
        for (r in steps) {
            val at = r.startedAt
            if (at != null) {
                c = r.doneAt ?: when (r.kind) {
                    StepKind.UNTIL_READY -> max(at + r.dur, nowSec + EPS)
                    StepKind.CAN_WAIT -> at // can end any time once started, so never holds up serving
                    StepKind.FIXED -> at + r.dur
                }
            } else if (r.kind != StepKind.CAN_WAIT || keepRests) {
                c = max(c, nowSec) + r.dur // a step not yet started can't begin in the past
            }
        }
        return c
    }

    private fun layout(steps: List<Runtime>) {
        var c = if (steps.first().startedAt == null) serveAtSec - steps.sumOf { it.dur } else nowSec
        steps.forEachIndexed { i, r ->
            val st = r.startedAt ?: (c + r.nudge)
            // The step before runs until this one starts: longer if this one was moved later.
            if (i > 0) steps[i - 1].let { p -> if (p.doneAt == null) p.end = st }
            r.start = st
            r.end = r.doneAt ?: when (r.kind) {
                // If the next step was moved later, it starts at its planned time or when the cook says, whichever is later.
                StepKind.UNTIL_READY -> max(st + r.dur, nowSec + EPS - nextNudge(r))
                StepKind.CAN_WAIT -> max(st, serveAtSec - after(steps, i))
                StepKind.FIXED -> st + r.dur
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
        val mins = lanes.map { laneMin(it) }
        val need = mins.max()
        if (replan != Replan.NONE) {
            val old = serveAtSec
            // Pull earlier as far as the dishes allow while keeping planned rests; never later because of a rest.
            val withRests = lanes.map { laneMin(it, keepRests = true) }
            serveAtSec = max(need, minOf(old, withRests.max()))
            val earlier = old - serveAtSec
            if (earlier > 2 || (replan == Replan.LOUD && serveAtSec > nowSec)) {
                pending += Alert(
                    AlertKind.REPLAN, nowSec,
                    servedEarlierBySec = if (earlier > 2) earlier else 0.0,
                    bottleneck = meal.dishes[mins.indexOf(need)], // the dish that truly can't go faster
                )
            }
            replan = Replan.NONE
        } else {
            serveAtSec = max(serveAtSec, need)
        }
        resolveClashes()
        // And after, for steps the new layout has just made due (e.g. the step after one marked Done).
        markStarted()
    }

    // ---- clashes ----

    /**
     * One cook, one pair of hands: when two steps would start within each other's hands-on time,
     * the less forgiving one keeps its time and the other moves. Moving later lets the step before it
     * run long (within its leeway); moving earlier needs a keep-warm before it, or starts its dish sooner.
     * A dish must still finish on time (keep-warms absorb the shift), so serving never moves for this.
     * Re-run from scratch on every plan; steps that have started are fixed.
     */
    private fun resolveClashes() {
        if (!settings.avoidClashes) {
            for (r in runtimes) if (r.startedAt == null) { r.nudge = 0.0; r.madeWayFor = null }
            lanes.forEach(::layout)
            return
        }
        // Classify with the moves already made, so a step moved later isn't mistaken for "due now" at its old time.
        lanes.forEach(::layout)

        val placed = mutableListOf<Runtime>()
        val movable = mutableListOf<Runtime>()
        for (lane in lanes) {
            for (r in lane) {
                if (r.startedAt != null) {
                    if (nowSec < r.start + hands(r)) placed += r // the cook is still busy with it
                    if (r.doneAt == null && r.kind == StepKind.UNTIL_READY && nowSec >= holdAt(r)) break // held: the rest slides
                    continue
                }
                if (r.index > 0 && lane[r.index - 1].doneAt != null) {
                    // The cook said the step before is done: this one starts now, never moved.
                    r.nudge = 0.0; r.madeWayFor = null; placed += r; continue
                }
                if (r.index > 0 && lane[r.index - 1].let { it.startedAt != null && it.kind == StepKind.UNTIL_READY }) {
                    // Its "until ready" step is cooking and was told to run long: keep the move, or it would drift with the clock.
                    placed += r; continue
                }
                if (r.start <= nowSec + 1) {
                    if (started && nowSec >= r.start + 1) break // waiting on prep: the rest of this dish slides, leave it alone
                    placed += r; continue // due this second: fixed
                }
                movable += r
            }
        }
        val previous = movable.associateWith { it.nudge to it.madeWayFor }
        for (r in movable) { r.nudge = 0.0; r.madeWayFor = null }
        lanes.forEach(::layout)
        movable.sortWith(compareBy({ flex(it) }, { it.start }))

        for (r in movable) {
            val lane = byDish.getValue(r.dish.id)
            val baseClashes = clashes(lane, placed)
            val lateBase = lateness(lane)
            val earlyBase = earliness(lane)
            val blocker = placed.firstOrNull { it.dish != r.dish && overlap(it, r) }?.dish
            var ok = false
            for (d in candidates) {
                r.nudge = d.toDouble()
                layout(lane)
                if (feasible(r, lane, lateBase, earlyBase) && clashes(lane, placed + r) == baseClashes) { ok = true; break }
            }
            if (!ok) {
                // Nothing works: keep the last move (or none) and let the cook see "then…".
                val (n, why) = previous.getValue(r)
                r.nudge = n; r.madeWayFor = why; layout(lane)
            } else if (r.nudge != 0.0) r.madeWayFor = blocker
            placed += r
        }
    }

    /** How much later than planned the step after [r] was moved (only later moves let [r] run long). */
    private fun nextNudge(r: Runtime): Double =
        byDish.getValue(r.dish.id).getOrNull(r.index + 1)?.takeIf { it.startedAt == null }?.nudge?.coerceAtLeast(0.0) ?: 0.0

    /** When an UNTIL_READY step asks "is it ready?": its estimate, plus any time it's running long to make room. */
    private fun holdAt(r: Runtime) = r.start + r.dur + nextNudge(r)

    private fun hands(r: Runtime) = max(1, r.step.handsOnSec).toDouble()

    private fun overlap(a: Runtime, b: Runtime) = a.start < b.start + hands(b) && b.start < a.start + hands(a)

    /** Clashing pairs among [set] that involve [lane]. */
    private fun clashes(lane: List<Runtime>, set: List<Runtime>): Int {
        var n = 0
        for (a in set) if (a.dish == lane.first().dish) for (b in set) if (a !== b && (b.dish != a.dish || b.index > a.index) && overlap(a, b)) n++
        return n
    }

    /** How easily a step can move; the least forgiving are placed first and keep their time. */
    private fun flex(r: Runtime): Int {
        val lane = byDish.getValue(r.dish.id)
        // Moving a step shifts the rest of its dish too, until a keep-warm absorbs it; with none, only the end's leeway.
        val absorb = if (lane.drop(r.index).any { it.kind == StepKind.CAN_WAIT }) BIG else lane.last().step.leewaySec
        if (r.index == 0) return absorb
        val p = lane[r.index - 1]
        return minOf(absorb, when {
            p.doneAt != null -> 0
            p.kind == StepKind.CAN_WAIT -> BIG
            else -> p.step.leewaySec
        })
    }

    private fun lastEnd(lane: List<Runtime>) = lane.last().let { if (it.kind == StepKind.CAN_WAIT) max(it.start, serveAtSec) else it.end }
    private fun lateness(lane: List<Runtime>) = max(0.0, lastEnd(lane) - serveAtSec)
    private fun earliness(lane: List<Runtime>) = if (lane.last().kind == StepKind.CAN_WAIT) 0.0 else max(0.0, serveAtSec - lastEnd(lane))

    private fun feasible(r: Runtime, lane: List<Runtime>, lateBase: Double, earlyBase: Double): Boolean {
        if (r.start < nowSec + 1) return false
        if (r.nudge == 0.0) return true
        if (r.index > 0) {
            val p = lane[r.index - 1]
            if (p.doneAt != null) return false
            if (r.nudge > 0 && p.kind != StepKind.CAN_WAIT && r.nudge > p.step.leewaySec) return false
            if (r.nudge < 0 && (p.kind != StepKind.CAN_WAIT || r.start < p.start)) return false
        }
        if (lateness(lane) > lateBase + EPS) return false
        val early = earliness(lane)
        return early <= earlyBase + EPS || early <= lane.last().step.leewaySec + EPS
    }

    private fun status(r: Runtime): StepStatus = when {
        !started || nowSec < r.start -> StepStatus.UP
        r.startedAt == null -> StepStatus.WAITING_ON_PREP
        r.doneAt != null -> StepStatus.DONE
        r.kind == StepKind.UNTIL_READY -> when {
            nowSec >= holdAt(r) -> StepStatus.HOLD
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
        const val BIG = 1_000_000
        const val MAX_NUDGE = 180
        /** Shifts to try, nearest first; later before earlier ("let it go long"). */
        val candidates: List<Int> = listOf(0) + (5..MAX_NUDGE step 5).flatMap { listOf(it, -it) }
    }
}

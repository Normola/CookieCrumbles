package uk.co.undergroundbunker.cookiecrumbles.plan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CookingSessionTest {

    private val meal = SampleMeals.fryUp

    /** Advance one cooking-second at a time (like the UI's frame loop) and collect every alert. */
    private fun CookingSession.runTo(t: Int): List<Alert> {
        val out = mutableListOf<Alert>()
        var s = nowSec.toInt()
        while (s < t) { s++; out += tick(s.toDouble()) }
        return out
    }

    private fun session(readyExcept: Set<String> = emptySet(), settings: PlanSettings = PlanSettings()) =
        CookingSession(meal, settings).apply {
            meal.steps.filter { (val id, val prep) -> prep != null && id !in readyExcept }.forEach { setPrepReady(it.id) }
            begin()
        }

    @Test
    fun initialPlanFinishesEverythingTogether() {
        val s = CookingSession(meal, PlanSettings(avoidClashes = false))
        assertEquals(900.0, s.serveAtSec)
        assertEquals(0.0, s.planned("sausage0").startSec)
        assertEquals(480.0, s.planned("beans0").startSec)
        assertEquals(600.0, s.planned("eggs0").startSec)
        assertEquals(720.0, s.planned("toast0").startSec)
        meal.dishes.forEach { (val name, val steps) -> assertEquals(900.0, s.planned(steps.last().id).endSec, name) }
    }

    @Test
    fun setupListHoldsShortPrepNeededInTheFirstTwoMinutes() {
        val s = CookingSession(meal)
        assertEquals(listOf("sausage0", "sausage1", "bacon0"), s.setupItems.map { it.id })
        assertFalse(s.setupComplete)
        s.setupItems.forEach { s.setPrepReady(it.id) }
        assertTrue(s.setupComplete)
    }

    @Test
    fun clockDoesNothingUntilBegin() {
        val s = CookingSession(meal)
        assertTrue(s.runTo(100).isEmpty())
        assertTrue(s.snapshot().all { it.status == StepStatus.UP })
    }

    @Test
    fun prepAlertFiresAheadOfStepByLeadPlusMargin() {
        val s = session(readyExcept = setOf("eggs0"))
        val alerts = s.runTo(400)
        val prep = alerts.single { (val kind, val step) -> kind == AlertKind.PREP && step?.id == "eggs0" }
        assertEquals(600.0 - 180 - 30, prep.atSec) // needed at 600, 3 min to whisk, 30 s extra warning
    }

    @Test
    fun doneEarlyOnTheBottleneckPullsServingForward() {
        val s = session()
        s.runTo(700); s.markDone("sausage2")
        var alerts = s.runTo(701)
        assertEquals(900.0, s.serveAtSec, "sausages weren't the bottleneck")
        assertEquals("eggs", alerts.single { it.kind == AlertKind.REPLAN }.bottleneck?.id)

        s.runTo(780); s.markDone("toast0")
        s.runTo(820); s.markDone("eggs2")
        alerts = s.runTo(821)
        assertEquals(820.0, s.serveAtSec, 0.5)
        assertEquals(80.0, alerts.single { it.kind == AlertKind.REPLAN }.servedEarlierBySec, 0.5)
        // Keep-warm / keep-hot steps shrink so the other dishes finish at the new time.
        listOf("sausage3", "bacon3", "beans1").forEach { assertEquals(820.0, s.planned(it).endSec, 0.5, it) }
    }

    @Test
    fun serveFiresOnceEverythingIsDoneAndTheServeTimeStopsMoving() {
        val s = session()
        s.runTo(780); s.markDone("sausage2"); s.markDone("toast0")
        s.runTo(820); s.markDone("eggs2")
        val alerts = s.runTo(900)
        assertEquals(820.0, s.serveAtSec, 0.5)
        assertEquals(1, alerts.count { it.kind == AlertKind.SERVE })
        assertTrue(s.served)
    }

    @Test
    fun heldStepBlocksTheRestOfItsDishUntilDone() {
        val s = session()
        val alerts = s.runTo(850) // turned at 500 (moved 20s for the bacon), checked 30s late to make room for the eggs
        assertEquals(830.0, alerts.single { (val kind, val step) -> kind == AlertKind.HOLD && step?.id == "sausage2" }.atSec)
        assertEquals(StepStatus.HOLD, s.statusOf("sausage2"))
        assertEquals(StepStatus.UP, s.statusOf("sausage3"))
        s.markDone("sausage2"); s.runTo(851)
        assertEquals(StepStatus.ACTIVE, s.statusOf("sausage3"))
    }

    @Test
    fun unreadyPrepHoldsADishsFirstStepAndPushesServingLater() {
        val s = session(readyExcept = setOf("eggs0"))
        val alerts = s.runTo(660)
        assertEquals(StepStatus.WAITING_ON_PREP, s.statusOf("eggs0"))
        assertTrue(alerts.any { (val kind, val step) -> kind == AlertKind.WAIT && step?.id == "eggs0" })
        assertEquals(960.0, s.serveAtSec, 1.0)
        assertTrue(s.planned("toast0").startSec > 720.0, "unstarted dishes slide later")

        s.setPrepReady("eggs0"); s.runTo(661)
        assertEquals(StepStatus.ACTIVE, s.statusOf("eggs0"))
    }

    @Test
    fun midDishStepsNeverWaitButNagWhenPrepIsMissing() {
        val s = session(readyExcept = setOf("bacon1"))
        val alerts = s.runTo(241)
        assertEquals(StepStatus.ACTIVE, s.statusOf("bacon1")) // bacon is already in the pan
        assertTrue(alerts.single { (val kind, val step) -> kind == AlertKind.NEXT && step?.id == "bacon1" }.prepMissing)
    }

    @Test
    fun prepWaitingCanBeSwitchedOff() {
        val s = session(readyExcept = setOf("eggs0"), settings = PlanSettings(waitForPrep = false))
        s.runTo(601)
        assertEquals(StepStatus.ACTIVE, s.statusOf("eggs0"))
    }

    // ---- adjusting a step while it cooks (bacon fries 4:00 to 8:00, then flips until 11:00, then keeps warm) ----

    @Test
    fun burningBaconCanBeEndedEarlyAndTheNextStepStartsNow() {
        val s = session()
        s.runTo(300); s.markDone("bacon1")
        val alerts = s.runTo(301)
        assertEquals(StepStatus.DONE, s.statusOf("bacon1"))
        assertEquals(300.0, s.planned("bacon2").startSec)
        assertTrue(alerts.any { (val kind, val step) -> kind == AlertKind.NOW && step?.id == "bacon2" })
        assertEquals(900.0, s.serveAtSec, "bacon wasn't the slowest dish, so serving stays put")
        assertEquals(900.0, s.planned("bacon3").endSec, 0.5, "keep warm stretches instead")
    }

    @Test
    fun pinkBaconCanHaveTimeAddedAndServingMovesLaterOnlyIfNeeded() {
        val s = session()
        s.runTo(300); s.addTime("bacon1", 60)
        assertEquals(540.0, s.planned("bacon1").endSec)
        assertEquals(900.0, s.serveAtSec, "a minute is absorbed by the keep-warm step")

        s.addTime("bacon1", 300)
        val alerts = s.runTo(301)
        assertEquals(1020.0, s.serveAtSec, 0.5)
        assertEquals(120.0, alerts.single { it.kind == AlertKind.REPLAN }.servedLaterBySec, 0.5)
        assertEquals(720.0, s.planned("eggs0").startSec, 0.5, "eggs haven't started, so they slide later")
    }

    @Test
    fun untilISayTurnsATimedStepIntoOneThatWaitsForDone() {
        val s = session()
        s.runTo(300); s.untilISay("bacon1")
        assertEquals(StepKind.UNTIL_READY, s.planned("bacon1").kind)
        val alerts = s.runTo(500)
        assertEquals(480.0, alerts.single { (val kind, val step) -> kind == AlertKind.HOLD && step?.id == "bacon1" }.atSec)
        assertEquals(StepStatus.HOLD, s.statusOf("bacon1"))
        assertEquals(StepStatus.UP, s.statusOf("bacon2"))
        s.markDone("bacon1"); s.runTo(501)
        assertEquals(StepStatus.ACTIVE, s.statusOf("bacon2"))
    }

    @Test
    fun onlyStepsThatAreCookingCanBeAdjusted() {
        val s = session()
        s.runTo(300)
        assertTrue(s.isAdjustable("bacon1"))
        assertFalse(s.isAdjustable("bacon2"), "not started yet")
        assertFalse(s.isAdjustable("bacon0"), "already finished")
        s.addTime("eggs0", 60) // ignored: eggs haven't started
        assertEquals(600.0, s.planned("eggs0").startSec)
    }

    @Test
    fun upcomingAlertsAreSortedAndIncludeServe() {
        val s = session(readyExcept = setOf("eggs0"))
        s.runTo(100)
        val up = s.upcomingAlerts()
        assertEquals(up.sortedBy { it.atSec }, up)
        assertTrue(up.any { (val kind, val step, val atSec) -> kind == AlertKind.PREP && step?.id == "eggs0" && atSec == 390.0 })
        assertEquals(AlertKind.SERVE, up.last().kind)
    }

    // ---- clashes ----

    private fun clash(a: PlannedStep, b: PlannedStep) =
        a.startSec < b.startSec + b.step.handsOnSec && b.startSec < a.startSec + a.step.handsOnSec

    @Test
    fun theNaturalPlanHasClashes() {
        val s = CookingSession(meal, PlanSettings(avoidClashes = false))
        assertTrue(clash(s.planned("bacon3"), s.planned("eggs1"))) // both at 660
        assertTrue(clash(s.planned("bacon2"), s.planned("sausage2"))) // both at 480
    }

    @Test
    fun noTwoHandsOnActionsLandAtOnceAndServingDoesNotMove() {
        val s = CookingSession(meal)
        val plan = s.snapshot()
        for (a in plan) for (b in plan) if (a !== b) assertFalse(clash(a, b), "${a.step.id} @${a.startSec} vs ${b.step.id} @${b.startSec}")
        assertEquals(900.0, s.serveAtSec)
        meal.dishes.forEach { (val name, val steps) ->
            (val step, val endSec) = s.planned(steps.last().id)
            assertTrue(endSec in (900.0 - step.leewaySec)..900.0, "$name ends $endSec")
        }
    }

    @Test
    fun theLeastForgivingStepsKeepTheirTime() {
        val s = CookingSession(meal)
        assertEquals(600.0, s.planned("eggs0").startSec)
        assertEquals(660.0, s.planned("eggs1").startSec)
        assertEquals(810.0, s.planned("eggs2").startSec)
        // The bacon makes way: it stays in the pan a little longer before going to the oven.
        (val nudgeSec, val madeWayFor, val startSec) = s.planned("bacon3")
        assertTrue(nudgeSec > 0)
        assertEquals("eggs", madeWayFor?.id)
        assertEquals(startSec, s.planned("bacon2").endSec)
    }

    @Test
    fun movedStepsStayWithinWhatTheStepBeforeCanTake() {
        val s = CookingSession(meal)
        val plan = s.snapshot()
        for ((val step, val dish, val nudgeSec, val madeWayFor) in plan.filter { it.nudgeSec != 0.0 }) {
            val i = dish.steps.indexOf(step)
            val before = if (i > 0) dish.steps[i - 1] else null
            if (nudgeSec > 0 && before != null && before.kind != StepKind.CAN_WAIT) {
                assertTrue(nudgeSec <= before.leewaySec, "${step.id} moved $nudgeSec")
            }
            if (nudgeSec < 0) assertTrue(before == null || before.kind == StepKind.CAN_WAIT, "${step.id} moved earlier")
            assertTrue(madeWayFor != null, step.id)
        }
    }

    @Test
    fun cookingTheWholeMealNeverCallsTwoStepsAtOnce() {
        val s = session()
        val alerts = mutableListOf<Alert>()
        for (t in 1..1200) {
            alerts += s.tick(t.toDouble())
            // The cook taps Done on "until ready" steps as soon as they're checked.
            s.snapshot().filter { it.status == StepStatus.HOLD }.forEach { s.markDone(it.step.id) }
        }
        val now = alerts.filter { it.kind == AlertKind.NOW }
        assertEquals(meal.steps.size, now.size)
        now.zipWithNext().forEach { [a, b] ->
            assertTrue(b.atSec - a.atSec >= a.step!!.handsOnSec, "${a.step.id} @${a.atSec} then ${b.step!!.id} @${b.atSec}")
        }
        assertTrue(s.served)
    }
}

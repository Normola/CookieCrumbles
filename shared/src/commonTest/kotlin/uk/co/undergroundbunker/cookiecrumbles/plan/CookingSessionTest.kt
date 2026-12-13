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
            meal.steps.filter { it.prep != null && it.id !in readyExcept }.forEach { setPrepReady(it.id) }
            begin()
        }

    @Test
    fun initialPlanFinishesEverythingTogether() {
        val s = CookingSession(meal)
        assertEquals(900.0, s.serveAtSec)
        assertEquals(0.0, s.planned("sausage0").startSec)
        assertEquals(480.0, s.planned("beans0").startSec)
        assertEquals(600.0, s.planned("eggs0").startSec)
        assertEquals(720.0, s.planned("toast0").startSec)
        meal.dishes.forEach { d -> assertEquals(900.0, s.planned(d.steps.last().id).endSec, d.name) }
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
        val prep = alerts.single { it.kind == AlertKind.PREP && it.step?.id == "eggs0" }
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
        val alerts = s.runTo(800)
        assertEquals(780.0, alerts.single { it.kind == AlertKind.HOLD && it.step?.id == "sausage2" }.atSec)
        assertEquals(StepStatus.HOLD, s.statusOf("sausage2"))
        assertEquals(StepStatus.UP, s.statusOf("sausage3"))
        s.markDone("sausage2"); s.runTo(801)
        assertEquals(StepStatus.ACTIVE, s.statusOf("sausage3"))
    }

    @Test
    fun unreadyPrepHoldsADishsFirstStepAndPushesServingLater() {
        val s = session(readyExcept = setOf("eggs0"))
        val alerts = s.runTo(660)
        assertEquals(StepStatus.WAITING_ON_PREP, s.statusOf("eggs0"))
        assertTrue(alerts.any { it.kind == AlertKind.WAIT && it.step?.id == "eggs0" })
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
        assertTrue(alerts.single { it.kind == AlertKind.NEXT && it.step?.id == "bacon1" }.prepMissing)
    }

    @Test
    fun prepWaitingCanBeSwitchedOff() {
        val s = session(readyExcept = setOf("eggs0"), settings = PlanSettings(waitForPrep = false))
        s.runTo(601)
        assertEquals(StepStatus.ACTIVE, s.statusOf("eggs0"))
    }

    @Test
    fun upcomingAlertsAreSortedAndIncludeServe() {
        val s = session(readyExcept = setOf("eggs0"))
        s.runTo(100)
        val up = s.upcomingAlerts()
        assertEquals(up.sortedBy { it.atSec }, up)
        assertTrue(up.any { it.kind == AlertKind.PREP && it.step?.id == "eggs0" && it.atSec == 390.0 })
        assertEquals(AlertKind.SERVE, up.last().kind)
    }
}

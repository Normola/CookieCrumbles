package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import uk.co.undergroundbunker.cookiecrumbles.plan.StepKind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.co.undergroundbunker.cookiecrumbles.plan.AlertKind
import uk.co.undergroundbunker.cookiecrumbles.plan.PlannedStep
import uk.co.undergroundbunker.cookiecrumbles.plan.StepStatus

@Composable
fun CookingScreen(state: CookingState) {
    state.frame // recompose with the clock (countdowns, cards)
    val plan = state.plan
    Box(Modifier.fillMaxSize().background(Iron)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (maxWidth > maxHeight) LandscapeLayout(state, plan) else PortraitLayout(state, plan)
        }
        state.selected?.takeIf { state.session.isAdjustable(it) }?.let { id -> AdjustPanel(state, plan.first { it.step.id == id }) }
        state.overlay?.let { AlertOverlay(state, it) }
    }
}

@Composable
private fun PortraitLayout(state: CookingState, plan: List<PlannedStep>) {
    Column(Modifier.fillMaxSize()) {
        StatusBar(state)
        NextCard(state, plan, Modifier.padding(horizontal = 10.dp).padding(bottom = 8.dp))
        OnTheHeat(state, plan, Modifier.padding(start = 10.dp, bottom = 8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            StationTimeline(state, vertical = true, modifier = Modifier.fillMaxSize())
            PrepSheet(state, plan, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun LandscapeLayout(state: CookingState, plan: List<PlannedStep>) {
    Row(Modifier.fillMaxSize()) {
        StationTimeline(state, vertical = false, modifier = Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.width(280.dp).fillMaxHeight().background(Iron)) {
            StatusBar(state, narrow = true)
            NextCard(state, plan, Modifier.padding(horizontal = 10.dp).padding(bottom = 8.dp))
            OnTheHeat(state, plan, Modifier.padding(start = 10.dp, bottom = 8.dp))
            Text("Get ready", color = Cream, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                PrepRows(state, state.prepList(plan), ink = Cream)
            }
        }
    }
}

@Composable
private fun StatusBar(state: CookingState, narrow: Boolean = false) {
    val s = state.session
    val testControls = @Composable {
        // Back to the recipe list, but never mid-cook, where a stray tap would lose the session.
        val leave = state.onLeave
        if (leave != null && (!s.started || s.served)) Chip("← Recipes", onClick = leave)
        // Test controls: run the meal faster while trying the app out.
        if (s.started && !s.served) {
            Chip(if (state.running) "Pause" else "Resume") { state.togglePause() }
            Chip("${state.speed}×") { state.cycleSpeed() }
            Chip("+1m") { state.skipMinute() }
        }
    }
    if (narrow) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(fmt(maxOf(0.0, s.serveAtSec - state.clock)), color = Yolk, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp, maxLines = 1, softWrap = false)
            Text(
                when { !s.started -> "Clock starts when you're set up"; s.served -> "Served"; else -> "to serve · cooking ${fmt(state.clock)}" },
                color = Muted, fontSize = 13.sp,
            )
            Row(Modifier.padding(top = 6.dp)) { testControls() }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(fmt(maxOf(0.0, s.serveAtSec - state.clock)), color = Yolk, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp)
            Text(
                when { !s.started -> "Clock starts when you're set up"; s.served -> "Served"; else -> "to serve · cooking ${fmt(state.clock)}" },
                color = Muted, fontSize = 13.sp,
            )
        }
        testControls()
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 6.dp).heightIn(min = 40.dp).background(Iron2, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun NextCard(state: CookingState, plan: List<PlannedStep>, modifier: Modifier) {
    val s = state.session
    if (!s.started) {
        val ready = s.setupComplete
        Card(Yolk, "Before you begin", null, if (ready) "All set" else "Tick the start list below", modifier) {
            CardButton(if (ready) "Start cooking" else "Start anyway") { state.start() }
        }
        return
    }
    val p = state.nextStep(plan)
    if (p == null) {
        Card(Yolk, "All done", null, "Plate up!", modifier) {}
        return
    }
    val color = Color(p.dish.color)
    val where = "${p.dish.name} · ${p.step.station}"
    when (p.status) {
        StepStatus.WAITING_ON_PREP -> Card(color, "Do now · $where", null, "Prep: ${p.step.prep?.text}", modifier, urgent = true) {
            CardButton("It's ready ✓") { state.setPrep(p.step.id) }
        }
        StepStatus.HOLD -> Card(color, "Check now · $where", null, "Is it ${p.step.cue?.removePrefix("until ")}?", modifier, urgent = true) {
            CardButton("Done") { state.done(p.step.id) }
        }
        else -> {
            val needPrep = p.step.prep != null && !p.prepReady && state.clock >= (p.prepAlertSec ?: Double.MAX_VALUE)
            Card(color, "Up next · " + where, "in ${fmt(p.startSec - state.clock)}", p.step.how, modifier, upcoming = true) {
                movedNote(p)?.let { CardNote(it) }
                state.thenStep(plan, p)?.let { (val startSec, val dish, val step) ->
                    CardNote("Then ${fmt(startSec - p.startSec)} later: ${dish.name} · ${step.title.lowercase()}")
                }
                if (needPrep) CardButton("Ready: ${p.step.prep?.text}") { state.setPrep(p.step.id) }
            }
        }
    }
}

@Composable
private fun Card(
    color: Color, label: String, right: String?, big: String, modifier: Modifier,
    urgent: Boolean = false, upcoming: Boolean = false, content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val ink = if (upcoming) Cream else Iron
    Column(
        modifier.fillMaxWidth().clip(shape)
            .then(if (upcoming) Modifier.stripes(color) else Modifier.background(color))
            .then(if (urgent) Modifier.border(3.dp, Yolk, shape) else if (upcoming) Modifier.border(2.dp, color, shape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row {
            Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (right != null) Text(right, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(big, color = ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 24.sp, modifier = Modifier.padding(top = 2.dp))
        content()
    }
}

@Composable
private fun CardButton(label: String, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Iron, contentColor = Cream),
    ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun PrepSheet(state: CookingState, plan: List<PlannedStep>, modifier: Modifier) {
    val items = state.prepList(plan)
    Column(
        modifier.fillMaxWidth().background(Cream, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 14.dp).padding(bottom = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { state.sheetOpen = !state.sheetOpen },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (state.session.started) "Get ready" else "Before you begin", color = Iron, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${items.size} item${if (items.size == 1) "" else "s"} ${if (state.sheetOpen) "▾" else "▴"}", color = Iron, fontSize = 14.sp)
        }
        val shown = if (state.sheetOpen) items else items.take(1)
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            PrepRows(state, shown, ink = Iron)
        }
    }
}

@Composable
private fun PrepRows(state: CookingState, items: List<PlannedStep>, ink: Color) {
    if (items.isEmpty()) {
        Text("No prep coming up.", color = ink.copy(alpha = 0.6f), fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp))
        return
    }
    for (p in items) {
        val dish = Color(p.dish.color)
        val due = state.clock >= (p.prepAlertSec ?: Double.MAX_VALUE) && !p.prepReady
        Row(
            Modifier.fillMaxWidth().clickable { state.togglePrep(p.step.id) }.padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).border(3.dp, dish, CircleShape)
                    .background(if (p.prepReady) dish else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (p.prepReady) Text("✓", color = Iron, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.step.prep?.text.orEmpty(), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    color = when { p.prepReady -> ink.copy(alpha = 0.45f); due -> Tomato; else -> ink },
                )
                Text(
                    "${p.dish.name} · ${p.step.title.lowercase()} · ${neededWhen(state, p)}",
                    color = ink.copy(alpha = 0.65f), fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun AlertOverlay(state: CookingState, alert: uk.co.undergroundbunker.cookiecrumbles.plan.Alert) {
    (val small, val big, val sub) = alertText(alert)
    val dish = alert.dish?.let { Color(it.color) } ?: Yolk
    val loud = alert.kind == AlertKind.NOW || alert.kind == AlertKind.SERVE
    LaunchedEffect(alert) {
        val ms = when (alert.kind) {
            AlertKind.NEXT -> 3500L
            AlertKind.PREP, AlertKind.NOW, AlertKind.REPLAN, AlertKind.SERVE -> 6000L
            else -> null // HOLD and WAIT stay until answered
        }
        if (ms != null) { delay(ms); if (state.overlay == alert) state.dismiss() }
    }
    Box(
        Modifier.fillMaxSize().background(if (loud) dish else Iron)
            .border(14.dp, if (loud) Cream else dish).clickable(enabled = false) {}
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (loud) Iron else Cream
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(small, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(big, color = ink, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp, textAlign = TextAlign.Center)
            Text(sub, color = ink, fontSize = 18.sp, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                val id = alert.step?.id
                val readyBtn = id != null && (alert.kind == AlertKind.PREP || alert.kind == AlertKind.WAIT || (alert.kind == AlertKind.NEXT && alert.prepMissing))
                if (readyBtn) OverlayButton("It's ready ✓", loud) { state.setPrep(id!!); state.dismiss() }
                if (alert.kind == AlertKind.HOLD && id != null) OverlayButton("Done", loud) { state.done(id); state.dismiss() }
                OverlayButton(if (alert.kind == AlertKind.HOLD || alert.kind == AlertKind.WAIT) "Not yet" else "Got it", loud) { state.dismiss() }
            }
        }
    }
}

@Composable
private fun OverlayButton(label: String, loud: Boolean, onClick: () -> Unit) {
    Button(
        onClick, Modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (loud) Iron else Cream, contentColor = if (loud) Cream else Iron),
    ) { Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

/** Diagonal stripes in [color] over a dark wash: "coming up, not yet". */
private fun Modifier.stripes(color: Color) = drawBehind {
    drawRect(Iron2)
    drawRect(color.copy(alpha = 0.25f))
    val gap = 16.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(color.copy(alpha = 0.55f), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 6.dp.toPx())
        x += gap
    }
}

/** Before Start the clock is paused, so say where in the cook it's needed rather than a countdown that doesn't move. */
private fun neededWhen(state: CookingState, p: PlannedStep): String {
    if (state.session.started) return "needed in ${fmt(p.startSec - state.clock)}"
    val t = p.startSec.toInt()
    return when {
        t <= 0 -> "needed at start"
        t % 60 == 0 -> "needed ${t / 60} min in"
        else -> "needed ${fmt(p.startSec)} in"
    }
}

/** Chips for every step cooking right now; tap one to adjust it. */
@Composable
private fun OnTheHeat(state: CookingState, plan: List<PlannedStep>, modifier: Modifier) {
    val cooking = state.onTheHeat(plan)
    if (cooking.isEmpty()) return
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        Text("Cooking:", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(end = 6.dp))
        for ((val step, val dish, val status, val endSec) in cooking) {
            val color = Color(dish.color)
            val left = if (status == StepStatus.HOLD) "check" else fmt(endSec - state.clock)
            Box(
                Modifier.padding(end = 6.dp).height(40.dp).background(color, RoundedCornerShape(10.dp))
                    .then(if (state.selected == step.id) Modifier.border(3.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier)
                    .clickable { state.select(step.id) }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text("${dish.name} · $left", color = Iron, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Done now / more time / until I say, for a step that's cooking. */
@Composable
private fun AdjustPanel(state: CookingState, p: PlannedStep) {
    val color = Color(p.dish.color)
    val untilReady = p.kind == StepKind.UNTIL_READY
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { state.select(null) }) {
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth()
                .background(Iron2, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .border(3.dp, color, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {}
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${p.dish.name} · ${p.step.station}", color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(p.step.title, color = Cream, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (untilReady) "Cooking until you say it's done" else "${fmt(p.endSec - state.clock)} left",
                color = Muted, fontSize = 15.sp,
            )
            AdjustButton("Done now", color, Iron) { state.done(p.step.id) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdjustButton("+1 min", Iron, Cream, Modifier.weight(1f)) { state.addTime(p.step.id, 60) }
                AdjustButton("+3 min", Iron, Cream, Modifier.weight(1f)) { state.addTime(p.step.id, 180) }
            }
            if (!untilReady) AdjustButton("Until I say", Iron, Cream) { state.untilISay(p.step.id) }
            AdjustButton("Cancel", Color.Transparent, Muted) { state.select(null) }
        }
    }
}

@Composable
private fun AdjustButton(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    Button(
        onClick, modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
    ) { Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun CardNote(text: String) {
    Text(text, color = Cream, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
}

/** Why a step isn't at its natural time: it made room for another dish. */
private fun movedNote(p: PlannedStep): String? {
    val other = p.madeWayFor ?: return null
    val n = p.nudgeSec
    if (kotlin.math.abs(n) < 1) return null
    if (n < 0) return "Starting ${fmt(-n)} early to leave room for the ${other.name.lowercase()}"
    val i = p.dish.steps.indexOf(p.step)
    val before = p.dish.steps.getOrNull(i - 1)
    val waiting = if (before != null) "${before.title.lowercase()} runs ${fmt(n)} longer" else "starting ${fmt(n)} later"
    return "${other.name} first: ${waiting}"
}

package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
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
        state.overlay?.let { AlertOverlay(state, it) }
    }
}

@Composable
private fun PortraitLayout(state: CookingState, plan: List<PlannedStep>) {
    Column(Modifier.fillMaxSize()) {
        StatusBar(state)
        NextCard(state, plan, Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp))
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
            StatusBar(state)
            NextCard(state, plan, Modifier.padding(horizontal = 10.dp).padding(bottom = 8.dp))
            Text("Get ready", color = Cream, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                PrepRows(state, state.prepList(plan), ink = Cream)
            }
        }
    }
}

@Composable
private fun StatusBar(state: CookingState) {
    val s = state.session
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(fmt(maxOf(0.0, s.serveAtSec - state.clock)), color = Yolk, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 36.sp)
            Text(
                when { !s.started -> "Clock starts when you're set up"; s.served -> "Served"; else -> "to serve · cooking ${fmt(state.clock)}" },
                color = Muted, fontSize = 13.sp,
            )
        }
        // Test controls: run the meal faster while trying the app out.
        if (s.started && !s.served) {
            Chip(if (state.running) "Pause" else "Resume") { state.togglePause() }
            Chip("${state.speed}×") { state.cycleSpeed() }
            Chip("+1m") { state.skipMinute() }
        }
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
        StepStatus.WAITING_ON_PREP -> Card(color, where, "waiting on you", "Prep: ${p.step.prep?.text}", modifier, striped = true) {
            CardButton("It's ready ✓") { state.setPrep(p.step.id) }
        }
        StepStatus.HOLD -> Card(color, where, "check", "Is it ${p.step.cue?.removePrefix("until ")}?", modifier, striped = true) {
            CardButton("Done") { state.done(p.step.id) }
        }
        else -> {
            val needPrep = p.step.prep != null && !p.prepReady && state.clock >= (p.prepAlertSec ?: Double.MAX_VALUE)
            Card(color, where, "in ${fmt(p.startSec - state.clock)}", p.step.how, modifier) {
                if (needPrep) CardButton("Ready: ${p.step.prep?.text}") { state.setPrep(p.step.id) }
            }
        }
    }
}

@Composable
private fun Card(
    color: Color, label: String, right: String?, big: String, modifier: Modifier,
    striped: Boolean = false, content: @Composable () -> Unit,
) {
    Column(
        modifier.fillMaxWidth().background(color, RoundedCornerShape(14.dp))
            .then(if (striped) Modifier.border(3.dp, Yolk, RoundedCornerShape(14.dp)) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row {
            Text(label, color = Iron, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (right != null) Text(right, color = Iron, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(big, color = Iron, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 24.sp, modifier = Modifier.padding(top = 2.dp))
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
                    "${p.dish.name} · ${p.step.title.lowercase()} · needed in ${fmt(p.startSec - state.clock)}",
                    color = ink.copy(alpha = 0.65f), fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun AlertOverlay(state: CookingState, alert: uk.co.undergroundbunker.cookiecrumbles.plan.Alert) {
    val text = alertText(alert)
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
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (loud) Iron else Cream
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text.small, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(text.big, color = ink, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp, textAlign = TextAlign.Center)
            Text(text.sub, color = ink, fontSize = 18.sp, textAlign = TextAlign.Center)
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

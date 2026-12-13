package uk.co.undergroundbunker.cookiecrumbles.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.co.undergroundbunker.cookiecrumbles.plan.StepStatus
import kotlin.math.floor
import kotlin.math.max

/** How much cooking time the timeline shows at once, in seconds. */
private const val WINDOW_SEC = 600.0

private val shortStation = mapOf("Small pan" to "Pot", "Toaster" to "Toast", "Counter" to "Board")
fun shortName(station: String) = shortStation[station] ?: station

/**
 * Station swim lanes scrolling past a fixed "now" line.
 * [vertical]: stations are columns and time flows down (portrait); otherwise stations are rows (landscape).
 */
@Composable
fun StationTimeline(state: CookingState, vertical: Boolean, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer(cacheSize = 64)
    Canvas(modifier) {
        state.frame // redraw every frame
        drawTimeline(state, vertical, tm)
    }
}

private fun DrawScope.drawTimeline(state: CookingState, vertical: Boolean, tm: TextMeasurer) {
    val now = state.clock
    val plan = state.plan
    val stations = state.meal.stations
    val n = stations.size
    val head = if (vertical) 28.dp.toPx() else 0f
    val labelW = if (vertical) 0f else 60.dp.toPx()
    val trackLen = if (vertical) size.height - head else size.width - labelW
    val pps = (trackLen / WINDOW_SEC).toFloat()
    val nowOffset = trackLen * if (vertical) 0.1f else 0.15f
    val origin = if (vertical) head else labelW
    fun pos(t: Double) = origin + ((t - now) * pps).toFloat() + nowOffset
    val lane = if (vertical) size.width / n else size.height / n
    val labelStyle = TextStyle(color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val blockStyle = TextStyle(color = Iron, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 13.sp)

    drawRect(Track)

    clipRect(left = labelW, top = head) {
        // Lane separators and a faint line every minute.
        for (i in 1 until n) {
            if (vertical) drawLine(Grid, Offset(i * lane, head), Offset(i * lane, size.height))
            else drawLine(Grid, Offset(labelW, i * lane), Offset(size.width, i * lane))
        }
        var t = floor((now - nowOffset / pps) / 60) * 60
        while (pos(t) < (if (vertical) size.height else size.width)) {
            val p = pos(t)
            if (vertical) drawLine(Tick, Offset(0f, p), Offset(size.width, p)) else drawLine(Tick, Offset(p, 0f), Offset(p, size.height))
            t += 60
        }

        for (ps in plan) {
            val i = stations.indexOf(ps.step.station).coerceAtLeast(0)
            val dish = Color(ps.dish.color)
            val center = i * lane + lane / 2

            // Prep tail: dotted line from when you're warned to when the step starts.
            val alertAt = ps.prepAlertSec
            if (alertAt != null && ps.status == StepStatus.UP) {
                val a = pos(alertAt); val b = pos(ps.startSec)
                drawLine(
                    dish.copy(alpha = if (ps.prepReady) 0.2f else 0.65f),
                    if (vertical) Offset(center, a) else Offset(a, center),
                    if (vertical) Offset(center, b) else Offset(b, center),
                    strokeWidth = 3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }

            val len = max(4.dp.toPx(), ((ps.endSec - ps.startSec) * pps).toFloat() - 2.dp.toPx())
            val r = if (vertical) Rect(Offset(i * lane + 3.dp.toPx(), pos(ps.startSec)), Size(lane - 6.dp.toPx(), len))
            else Rect(Offset(pos(ps.startSec), i * lane + 4.dp.toPx()), Size(len, lane - 8.dp.toPx()))
            val corner = CornerRadius(7.dp.toPx())
            val alpha = if (ps.status == StepStatus.DONE) 0.3f else 1f
            drawRoundRect(dish.copy(alpha = alpha), r.topLeft, r.size, corner)
            when (ps.status) {
                StepStatus.ACTIVE -> drawRoundRect(Cream, r.topLeft, r.size, corner, style = Stroke(2.dp.toPx()))
                StepStatus.HOLD, StepStatus.WAITING_ON_PREP -> {
                    val pulse = 0.15f + 0.2f * ((state.frame % 60) / 60f)
                    drawRoundRect(Color.White.copy(alpha = pulse), r.topLeft, r.size, corner)
                    drawRoundRect(Yolk, r.topLeft, r.size, corner, style = Stroke(3.dp.toPx()))
                }
                else -> {}
            }
            if (r.width > 12.dp.toPx() && r.height > 12.dp.toPx()) {
                val layout = tm.measure(
                    ps.step.title, blockStyle.copy(color = blockStyle.color.copy(alpha = alpha)),
                    overflow = TextOverflow.Clip, softWrap = vertical, maxLines = if (vertical) 3 else 1,
                    constraints = Constraints(maxWidth = (r.width - 8.dp.toPx()).toInt().coerceAtLeast(1)),
                )
                clipRect(r.left, r.top, r.right, r.bottom) {
                    drawText(layout, topLeft = Offset(r.left + 4.dp.toPx(), r.top + 3.dp.toPx()))
                }
            }
        }

        // The now line.
        val p = pos(now)
        if (vertical) drawLine(Yolk, Offset(0f, p), Offset(size.width, p), strokeWidth = 3.dp.toPx())
        else drawLine(Yolk, Offset(p, 0f), Offset(p, size.height), strokeWidth = 3.dp.toPx())
    }

    // Station labels.
    if (vertical) drawRect(Header, size = Size(size.width, head)) else drawRect(Header, size = Size(labelW, size.height))
    stations.forEachIndexed { i, st ->
        val layout = tm.measure(shortName(st), labelStyle, maxLines = 1,
            constraints = Constraints(maxWidth = (if (vertical) lane else labelW - 6.dp.toPx()).toInt().coerceAtLeast(1)))
        val topLeft = if (vertical) Offset(i * lane + (lane - layout.size.width) / 2, (head - layout.size.height) / 2)
        else Offset(6.dp.toPx(), i * lane + (lane - layout.size.height) / 2)
        drawText(layout, topLeft = topLeft)
    }
}

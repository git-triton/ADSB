package com.adsbradar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val RingColor = Color(0xFF2E7D32)
private val RingLabelColor = Color(0xFF66BB6A)
private val OwnColor = Color(0xFF00E5FF)
private val StatusGrey = Color(0xFF8E8E93)
private val WarnRed = Color(0xFFFF3B30)

/** Full radar screen: status line, the radar itself, and the range and view buttons. */
@Composable
fun RadarScreen(
    state: RadarState,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onShowList: () -> Unit,
    onToggleDemo: () -> Unit,
) {
    val mono = FontFamily.Monospace
    Box(Modifier.fillMaxSize()) {
        RadarView(state, Modifier.fillMaxSize())

        // Status, top left.
        Column(Modifier.align(Alignment.TopStart).padding(12.dp)) {
            val own = state.ownship
            val src = when (state.headingSource) {
                HeadingSource.GPS -> "TRK"
                HeadingSource.COMPASS -> "HDG"
                HeadingSource.NONE -> "N-UP"
            }
            Text(
                if (state.headingSource == HeadingSource.NONE) src
                else String.format(Locale.US, "%s %03.0f°", src, state.mapHeadingDeg),
                color = OwnColor, fontFamily = mono, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                if (own == null) "Waiting for GPS..."
                else "ALT ${own.altFt?.toString() ?: "---"} ft   GS ${own.speedKt?.let { "%.0f".format(Locale.US, it) } ?: "--"} kt",
                color = OwnColor, fontFamily = mono, fontSize = 14.sp,
            )
            if (state.demo) {
                Text(
                    if (own?.standIn == true) "DEMO · fake traffic · no GPS yet" else "DEMO · fake traffic",
                    color = Color(0xFFFFCC00), fontFamily = mono, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
            }
            val age = state.dataAgeSec
            val stale = age == null || age > 10
            Text(
                when {
                    state.error != null && stale -> "NO TRAFFIC DATA"
                    age == null -> "Waiting for traffic..."
                    else -> "${state.targets.size} aircraft · ${age}s"
                },
                color = if (stale) WarnRed else StatusGrey, fontFamily = mono, fontSize = 13.sp,
                fontWeight = if (stale) FontWeight.Bold else FontWeight.Normal,
            )
        }

        // Data source credit, required by the adsb.fi terms.
        Text(
            "Data: adsb.fi",
            color = StatusGrey, fontFamily = mono, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        )

        // Buttons along the bottom.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onShowList) { Text("LIST", color = StatusGrey, fontFamily = mono) }
            Spacer(Modifier.weight(1f))
            RangeButton("−", onZoomIn)
            Text(
                "${state.rangeNm} NM", color = Color.White, fontFamily = mono, fontSize = 20.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            RangeButton("+", onZoomOut)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onToggleDemo) {
                Text(
                    "DEMO", fontFamily = mono,
                    color = if (state.demo) Color(0xFFFFCC00) else StatusGrey,
                    fontWeight = if (state.demo) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** The radar drawing: rings, compass marks, own airplane and traffic. Heading-up. */
@Composable
fun RadarView(state: RadarState, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = min(size.width, size.height) / 2f * 0.86f
        val heading = state.mapHeadingDeg

        drawRings(center, radius, state.rangeNm, measurer)
        drawCompass(center, radius, heading, measurer)

        // Draw the most urgent colors last so they stay on top.
        val order = listOf(AltitudeBand.UNKNOWN, AltitudeBand.GREEN, AltitudeBand.YELLOW, AltitudeBand.RED)
        state.targets.sortedBy { order.indexOf(it.band) }.forEach { t ->
            drawTarget(t, center, radius, state.rangeNm.toDouble(), heading, measurer)
        }

        drawOwnship(center)
    }
}

private fun DrawScope.drawRings(center: Offset, radius: Float, rangeNm: Int, measurer: TextMeasurer) {
    val style = TextStyle(color = RingLabelColor, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    for (i in 1..4) {
        val r = radius * i / 4f
        drawCircle(RingColor, r, center, style = Stroke(width = if (i == 4) 2.dp.toPx() else 1.dp.toPx()))
        // Label each ring just below its crossing with the 135° line, out of the way of traffic labels.
        val a = Math.toRadians(135.0)
        val p = Offset(center.x + (r * sin(a)).toFloat() + 3.dp.toPx(), center.y - (r * cos(a)).toFloat())
        drawText(measurer, RadarMath.ringLabel(rangeNm, i), topLeft = p, style = style)
    }
}

private fun DrawScope.drawCompass(center: Offset, radius: Float, heading: Double, measurer: TextMeasurer) {
    for (deg in 0 until 360 step 10) {
        val a = Math.toRadians(RadarMath.screenAngle(deg.toDouble(), heading))
        val len = if (deg % 30 == 0) 10.dp.toPx() else 5.dp.toPx()
        val outer = Offset(center.x + (radius * sin(a)).toFloat(), center.y - (radius * cos(a)).toFloat())
        val inner = Offset(center.x + ((radius - len) * sin(a)).toFloat(), center.y - ((radius - len) * cos(a)).toFloat())
        drawLine(RingColor, inner, outer, strokeWidth = 1.5.dp.toPx())
    }
    val letters = listOf(0 to "N", 90 to "E", 180 to "S", 270 to "W")
    for ((deg, letter) in letters) {
        val a = Math.toRadians(RadarMath.screenAngle(deg.toDouble(), heading))
        val r = radius + 12.dp.toPx()
        val layout = measurer.measure(
            letter,
            TextStyle(
                color = if (letter == "N") WarnRed else RingLabelColor,
                fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
            ),
        )
        val p = Offset(
            center.x + (r * sin(a)).toFloat() - layout.size.width / 2f,
            center.y - (r * cos(a)).toFloat() - layout.size.height / 2f,
        )
        drawText(layout, topLeft = p)
    }
}

private fun DrawScope.drawOwnship(center: Offset) {
    val s = 12.dp.toPx()
    val path = Path().apply {
        moveTo(center.x, center.y - s)
        lineTo(center.x + s * 0.7f, center.y + s * 0.8f)
        lineTo(center.x, center.y + s * 0.35f)
        lineTo(center.x - s * 0.7f, center.y + s * 0.8f)
        close()
    }
    drawPath(path, OwnColor)
}

private fun DrawScope.drawTarget(
    t: Target,
    center: Offset,
    radius: Float,
    rangeNm: Double,
    heading: Double,
    measurer: TextMeasurer,
) {
    val color = t.band.color()
    val (fx, fy) = RadarMath.toScreen(t.bearingDeg, t.distanceNm, rangeNm, heading)
    val p = Offset(center.x + (fx * radius).toFloat(), center.y + (fy * radius).toFloat())
    val s = 9.dp.toPx()

    val track = t.aircraft.trackDeg
    if (track != null) {
        // Arrow pointing the way the airplane is flying.
        rotate(RadarMath.screenAngle(track, heading).toFloat(), pivot = p) {
            val path = Path().apply {
                moveTo(p.x, p.y - s * 1.3f)
                lineTo(p.x + s * 0.75f, p.y + s * 0.8f)
                lineTo(p.x, p.y + s * 0.35f)
                lineTo(p.x - s * 0.75f, p.y + s * 0.8f)
                close()
            }
            drawPath(path, color)
        }
    } else {
        drawCircle(color, s * 0.6f, p)
    }

    val ac = t.aircraft
    // Flight number on top, tail number on the line below it, then altitude.
    val name = buildString {
        append(ac.label)
        if (ac.registration != null && ac.registration != ac.label) append("\n").append(ac.registration)
    }
    val alt = when {
        ac.onGround -> "GND"
        ac.altBaroFt != null -> "${ac.altBaroFt}"
        ac.altGeomFt != null -> "${ac.altGeomFt}"
        else -> "----"
    }
    val style = TextStyle(color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    drawText(measurer, "$name\n$alt", topLeft = Offset(p.x + s * 1.3f, p.y - s), style = style)
}

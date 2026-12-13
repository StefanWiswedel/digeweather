package com.digeweather.widget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Surface card like the dashboard's .metric / .chart-card. */
@Composable
fun DCard(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    raised: Boolean = false,
    padding: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .clip(shape)
            .background(if (raised) Pal.bgRaised else Pal.bgSurface)
            .border(1.dp, if (raised) Pal.borderSubtle else Pal.borderDim, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding)
    ) { content() }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = body(13.sp, Pal.textTertiary, FontWeight.Medium), modifier = modifier.padding(start = 2.dp, bottom = 10.dp))
}

@Composable
fun Header(title: String, subtitle: String, right: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = display(18.sp, FontWeight.Medium))
            Text(subtitle, style = body(12.sp, Pal.textTertiary))
        }
        right()
    }
}

@Composable
fun StatusPip(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (ok) Pal.ok else Pal.err))
        Spacer(Modifier.width(6.dp))
        Text(text, style = body(12.sp, Pal.textTertiary))
    }
}

/** Value with a small faded unit, as in the dashboard's .metric-value. */
@Composable
fun ValueText(value: String, unit: String, color: Color, size: Int = 20, unitSize: Int = 10) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, fontSize = size.sp, color = color)) { append(value) }
            if (unit.isNotEmpty()) withStyle(SpanStyle(fontFamily = Newsreader, fontWeight = FontWeight.Light, fontSize = unitSize.sp, color = Pal.textGhost)) { append(unit) }
        },
        textAlign = TextAlign.Center,
    )
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    extra: @Composable (() -> Unit)? = null,
) {
    DCard(modifier.fillMaxHeight(), radius = 12.dp, padding = 0.dp) {
        Column(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = body(11.sp, Pal.textTertiary), maxLines = 1)
            Spacer(Modifier.size(6.dp))
            ValueText(value, unit, color)
            if (extra != null) {
                Spacer(Modifier.size(5.dp))
                extra()
            }
        }
    }
}

/** Small compass from the wind metric: ring with a needle pointing [deg] degrees. */
@Composable
fun MiniCompass(deg: Float, size: Dp = 20.dp, color: Color = Pal.wind) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Pal.bgRaised).border(1.dp, Pal.borderSubtle, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size).rotate(deg)) {
            val c = center
            val len = this.size.height * 0.32f
            drawLine(color, c, Offset(c.x, c.y - len), strokeWidth = 2.dp.toPx())
            val head = Path().apply {
                moveTo(c.x, c.y - len - 3.dp.toPx())
                lineTo(c.x - 2.5.dp.toPx(), c.y - len + 0.5.dp.toPx())
                lineTo(c.x + 2.5.dp.toPx(), c.y - len + 0.5.dp.toPx())
                close()
            }
            drawPath(head, color)
        }
    }
}

/** Segmented control styled like the dashboard's range buttons. */
@Composable
fun RangeSelector(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(Pal.bgRaised).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        for (o in options) {
            val active = o == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (active) Pal.bgOverlay else Color.Transparent)
                    .clickable { onSelect(o) }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(o, style = body(12.sp, if (active) Pal.accent else Pal.textGhost))
            }
        }
    }
}

/** A clock that ticks every [periodMs] so "x min ago" labels stay current. */
@Composable
fun rememberNow(periodMs: Long = 15_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            delay(periodMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

fun agoText(ms: Long): String {
    val s = ms / 1000
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60} min ago"
        s < 86400 -> "${s / 3600} hr ago"
        s < 2 * 86400 -> "1 day ago"
        else -> "${s / 86400} days ago"
    }
}

@Composable
fun Footer(vararg lines: String) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        for (l in lines) Text(l, style = body(11.sp, Pal.textGhost), textAlign = TextAlign.Center)
    }
}

/** Thin progress bar, used for the car battery. */
@Composable
fun BarMeter(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(Pal.bgRaised, cornerRadius = r)
        drawRoundRect(color, size = size.copy(width = size.width * fraction.coerceIn(0f, 1f)), cornerRadius = r)
        drawRoundRect(Pal.borderSubtle, cornerRadius = r, style = Stroke(1f))
    }
}

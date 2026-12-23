package dev.jotnar.materialisland.overlay

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.jotnar.materialisland.model.ChargeInfo
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.materialisland.model.IslandItem
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ── Carga ────────────────────────────────────────────────────────────

private val ChargeGreen = Color(0xFF6DD58C)

/** postedAt del aviso de carga que ya hizo su animación de entrada. */
private var chargeIntroShownFor = 0L

/** Estado de carga en vivo: la demo usa sus datos fijos, lo real se relee cada 2 s mientras se ve. */
@Composable
private fun rememberCharge(initial: ChargeInfo): ChargeInfo {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val live by androidx.compose.runtime.produceState(initial, initial.demo) {
        if (initial.demo) return@produceState
        while (true) {
            value = dev.jotnar.materialisland.core.Battery.read(ctx); delay(2000)
        }
    }
    return live
}

/**
 * Anillo ondulado de Material 3 Expressive que se llena hasta el nivel, con el rayo latiendo dentro
 * y una onda que sale del centro al conectar.
 */
@Composable
private fun ChargeRing(level: Int, charging: Boolean, color: Color, track: Color, size: Dp, iconSize: Dp, ripple: Boolean, intro: Boolean = true) {
    val fill = remember { Animatable(if (intro) 0f else level / 100f) }
    LaunchedEffect(level) { fill.animateTo(level / 100f, spring(dampingRatio = 0.8f, stiffness = 60f)) }
    val pulse = if (charging) {
        val t = rememberInfiniteTransition(label = "bolt")
        t.animateFloat(0.86f, 1.06f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s").value
    } else 1f
    val wave = remember { Animatable(0f) }
    LaunchedEffect(ripple) {
        if (!ripple) return@LaunchedEffect
        repeat(2) { wave.snapTo(0f); wave.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (ripple) Box(
            Modifier.size(size).drawBehind {
                val k = wave.value
                if (k in 0.001f..0.999f) drawCircle(color.copy(alpha = 0.45f * (1f - k)), radius = this.size.minDimension / 2 * (0.6f + 1.1f * k))
            },
        )
        CircularWavyProgressIndicator(
            progress = { fill.value }, modifier = Modifier.size(size),
            color = color, trackColor = track,
            stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = with(androidx.compose.ui.platform.LocalDensity.current) { (size / 12).toPx() }, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            trackStroke = androidx.compose.ui.graphics.drawscope.Stroke(width = with(androidx.compose.ui.platform.LocalDensity.current) { (size / 12).toPx() }, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            amplitude = { if (charging) 1f else 0f },
        )
        Icon(
            Icons.Rounded.Bolt, null, tint = color,
            modifier = Modifier.size(iconSize).graphicsLayer { scaleX = pulse; scaleY = pulse },
        )
    }
}

/** Porcentaje que cuenta desde 0 hasta el nivel. */
@Composable
private fun countUp(level: Int, intro: Boolean = true): Int {
    val a = remember { Animatable(if (intro) 0f else level.toFloat()) }
    LaunchedEffect(level) { a.animateTo(level.toFloat(), tween(1100, easing = FastOutSlowInEasing)) }
    return a.value.roundToInt()
}

/** Primer estado: píldora con anillo, título y porcentaje, y un barrido de luz al conectar. */
@Composable
internal fun ChargingPill(item: IslandItem, c: ChargeInfo, p: IslandPalette, d: Dims) {
    val on = item.compactText == "on"
    val color = if (on) ChargeGreen else p.variant
    // La entrada animada solo una vez por conexión: al volver de la tarjeta no se repite.
    val intro = remember { (on && item.postedAt != chargeIntroShownFor).also { chargeIntroShownFor = item.postedAt } }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on && intro) sweep.animateTo(1f, tween(1300, delayMillis = 150, easing = FastOutSlowInEasing)) }
    Row(
        Modifier.width(d.wideW).height(d.pillH)
            .drawBehind {
                val k = sweep.value
                if (on && k in 0.001f..0.999f) {
                    // Relleno plano que avanza como la carga y se desvanece al llegar al final.
                    drawRect(
                        ChargeGreen.copy(alpha = 0.26f * (1f - k)),
                        size = androidx.compose.ui.geometry.Size(this.size.width * k, this.size.height),
                    )
                }
            }
            .padding(horizontal = d.edgePad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            ChargeRing(c.level, on, color, color.copy(alpha = 0.22f), d.icon, d.icon * 0.55f, ripple = on && intro, intro = intro)
            Spacer(Modifier.width(Sp.iconText))
            Text(
                if (on) "Charging" else item.title, style = MaterialTheme.typography.labelLarge, color = p.content,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(d.cameraW))
        Row(Modifier.weight(1f).padding(end = Sp.iconText), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (on && c.speed == ChargeInfo.Speed.FAST) {
                Text(
                    "FAST", color = ChargeGreen, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(ChargeGreen.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                "${if (on) countUp(c.level, intro) else c.level}%", color = color, maxLines = 1,
                style = MaterialTheme.typography.titleSmall.merge(Tabular).copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

private fun formatFullIn(c: ChargeInfo): String = when {
    c.level >= 100 -> "Fully charged"
    !c.charging -> "Not charging"
    c.fullInMs <= 0 -> "Estimating time to full…"
    else -> {
        val min = ((c.fullInMs + 59_999) / 60_000).toInt()
        val t = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
        "Full in $t"
    }
}

/** Dato pequeño de la tarjeta de carga: ícono + texto en una pastilla de 40. */
@Composable
private fun ChargeChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, p: IslandPalette, modifier: Modifier) {
    Row(
        modifier.height(Sp.action).clip(RoundedCornerShape(Sp.action / 2)).background(p.accentContainer.copy(alpha = 0.45f))
            .padding(horizontal = Sp.group),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = p.content, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Sp.iconText / 2 + 2.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = p.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Segundo estado: nivel grande, tiempo hasta el 100 %, barra y datos del cargador. */
@Composable
internal fun ChargingCard(item: IslandItem, p: IslandPalette) {
    val c = rememberCharge(item.charge ?: return)
    val color = if (c.charging) ChargeGreen else p.variant
    Column(Modifier.fillMaxWidth().padding(Sp.edge)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChargeRing(c.level, c.charging, color, color.copy(alpha = 0.2f), Sp.banner, 34.dp, ripple = false)
            Spacer(Modifier.width(Sp.edge))
            Column(Modifier.weight(1f)) {
                Caption(if (c.charging) c.speed.label else "Not charging", color)
                Spacer(Modifier.height(Sp.lines))
                Text(
                    "${c.level}%", color = p.content,
                    style = MaterialTheme.typography.displaySmall.merge(Tabular).copy(fontWeight = FontWeight.Medium),
                )
                Spacer(Modifier.height(Sp.lines))
                Text(formatFullIn(c), style = MaterialTheme.typography.bodyMedium, color = p.variant, maxLines = 1)
            }
        }
        Spacer(Modifier.height(Sp.edge))
        WavyProgress(c.level / 100f, animate = c.charging, color = color, track = color.copy(alpha = 0.2f))
        Spacer(Modifier.height(Sp.edge))
        Row(horizontalArrangement = Arrangement.spacedBy(Sp.iconText)) {
            val plugIcon = when (c.plug) {
                ChargeInfo.Plug.WIRELESS -> Icons.Rounded.Waves
                ChargeInfo.Plug.DOCK -> Icons.Rounded.Dock
                ChargeInfo.Plug.NONE -> Icons.Rounded.PowerOff
                else -> Icons.Rounded.Cable
            }
            ChargeChip(plugIcon, c.plug.label, p, Modifier.weight(1f))
            ChargeChip(Icons.Rounded.Bolt, c.watts?.let { "%.1f W".format(it) } ?: c.speed.label.substringBefore(" "), p, Modifier.weight(1f))
            c.tempC?.let { ChargeChip(Icons.Rounded.Thermostat, "%.0f °C".format(it), p, Modifier.weight(1f)) }
        }
    }
}

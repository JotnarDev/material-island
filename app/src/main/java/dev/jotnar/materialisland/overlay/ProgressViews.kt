package dev.jotnar.materialisland.overlay

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.graphics.toArgb
import dev.jotnar.materialisland.model.ProgressLine

/**
 * Barra por tramos de una Live Update: cada tramo con su color, los hitos como puntos y, sobre el avance,
 * el icono de la app (o [fallbackIcon]). Solo se mueve cuando cambia el avance.
 */
@Composable
internal fun SegmentedProgress(line: ProgressLine, p: IslandPalette, modifier: Modifier = Modifier, fallbackIcon: ImageVector? = null) {
    val pos by animateFloatAsState(line.fraction, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow), label = "linePos")
    // Los colores los elige la app pensando en su notificación: el que no se vea sobre la isla se cambia por el acento.
    fun visible(argb: Int?): Color {
        if (argb == null) return p.accent
        val contrast = ColorUtils.calculateContrast(argb, p.bg.toArgb() or 0xFF000000.toInt())
        return if (contrast < 1.8) p.accent else Color(argb)
    }
    val chip = 26.dp
    val hasChip = line.tracker != null || fallbackIcon != null
    BoxWithConstraints(
        modifier.fillMaxWidth().height(chip).semantics { progressBarRangeInfo = ProgressBarRangeInfo(line.fraction, 0f..1f) },
        contentAlignment = Alignment.CenterStart,
    ) {
        val width = maxWidth
        Canvas(Modifier.fillMaxWidth().height(chip)) {
            val y = size.height / 2
            val stroke = 6.dp.toPx()
            val cap = stroke / 2
            val gap = 4.dp.toPx()
            fun x(at: Float) = cap + (size.width - stroke) * at
            fun bar(from: Float, to: Float, color: Color) {
                if (to >= from) drawLine(color, Offset(from, y), Offset(to, y), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            var start = 0
            line.segments.forEachIndexed { i, s ->
                // El hueco se reparte entre los dos tramos vecinos; los extremos redondeados ya van dentro.
                val from = x(start.toFloat() / line.max) + if (i == 0) 0f else gap / 2 + cap
                val to = x((start + s.length).toFloat() / line.max) - if (i == line.segments.lastIndex) 0f else gap / 2 + cap
                val color = visible(s.color)
                if (line.styledByProgress) {
                    bar(from, to.coerceAtLeast(from), color.copy(alpha = 0.3f))
                    if (x(pos) > from) bar(from, minOf(to, x(pos)).coerceAtLeast(from), color)
                } else bar(from, to.coerceAtLeast(from), color)
                start += s.length
            }
            line.points.forEach {
                val at = x((it.position.toFloat() / line.max).coerceIn(0f, 1f))
                drawCircle(p.bg, radius = stroke, center = Offset(at, y))
                drawCircle(visible(it.color), radius = stroke * 0.66f, center = Offset(at, y))
            }
            if (!hasChip) drawCircle(p.content, radius = stroke * 0.8f, center = Offset(x(pos), y))
        }
        if (hasChip) {
            Box(
                Modifier.offset(x = (width - chip) * pos).size(chip).clip(CircleShape).background(p.accentContainer),
                contentAlignment = Alignment.Center,
            ) {
                val tracker = line.tracker
                if (tracker != null) Image(tracker.asImageBitmap(), null, Modifier.size(20.dp))
                else if (fallbackIcon != null) Icon(fallbackIcon, null, tint = p.onAccentContainer, modifier = Modifier.size(16.dp))
            }
        }
    }
}

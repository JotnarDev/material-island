package dev.jotnar.materialisland.overlay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind

// ── Píldora compacta ─────────────────────────────────────────────────

@Composable
internal fun Compact(item: IslandItem, p: IslandPalette, d: Dims, s: IslandSettings) {
    // Linterna regulable: la píldora se llena de ámbar hasta la intensidad actual.
    val level by animateFloatAsState(
        if (item.kind == Kind.TORCH) item.progress.coerceAtLeast(0f) else 0f, spring(dampingRatio = 0.8f, stiffness = 600f), label = "torch",
    )
    val fill = if (item.kind == Kind.TORCH && item.progress >= 0f) Modifier.drawBehind {
        drawRect(TorchAmber.copy(alpha = 0.22f), size = androidx.compose.ui.geometry.Size(size.width * level, size.height))
    } else Modifier
    Row(
        Modifier.width(d.wing * 2 + d.cameraW).height(d.pillH).then(fill).padding(horizontal = d.edgePad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { CompactLeft(item, p, d.icon, s) }
        Spacer(Modifier.width(d.cameraW))
        Box(Modifier.weight(1f).padding(end = 6.dp), contentAlignment = Alignment.CenterEnd) { CompactRight(item, p, d.icon) }
    }
}

@Composable
fun AppOrKindIcon(item: IslandItem, p: IslandPalette, size: Dp) {
    val bmp = item.appIcon
    if (bmp != null) {
        Image(bmp.asImageBitmap(), null, Modifier.size(size).clip(CircleShape))
    } else {
        Box(Modifier.size(size).clip(CircleShape).background(p.accentContainer), contentAlignment = Alignment.Center) {
            Icon(kindIcon(item), null, tint = p.onAccentContainer, modifier = Modifier.size(size * 0.6f))
        }
    }
}

@Composable
internal fun CompactLeft(item: IslandItem, p: IslandPalette, size: Dp, s: IslandSettings) {
    when (item.kind) {
        Kind.MEDIA -> MorphingArt(item.media?.art, item.media?.playing == true, size, s.morphingArt, p.accentContainer)
        Kind.CALL -> PulsingShapeIcon(Icons.Rounded.Call, CallGreen, Color.White, size, item.incoming)
        Kind.RECORDING -> PulsingShapeIcon(Icons.Rounded.FiberManualRecord, CallRed, Color.White, size, true)
        Kind.PRIVACY -> PrivacyCompactIcon(item, size)
        Kind.TIMER -> Box(Modifier.size(size).clip(CircleShape).background(p.accentContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Timer, null, tint = p.onAccentContainer, modifier = Modifier.size(size * 0.62f))
        }
        Kind.NAVIGATION -> Box(Modifier.size(size).clip(CircleShape).background(p.accentContainer), contentAlignment = Alignment.Center) {
            val img = item.image
            if (img != null) Image(img.asImageBitmap(), null, Modifier.size(size * 0.72f))
            else Icon(Icons.Rounded.Navigation, null, tint = p.onAccentContainer, modifier = Modifier.size(size * 0.62f))
        }
        Kind.TRIP -> TripCompactIcon(item, p, size)
        Kind.TORCH -> Box(Modifier.size(size).clip(CircleShape).background(TorchAmber), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.FlashlightOn, null, tint = Color.Black, modifier = Modifier.size(size * 0.62f))
        }
        Kind.MISSED_CALL -> PulsingShapeIcon(Icons.Rounded.PhoneMissed, CallRed, Color.White, size, false)
        else -> AppOrKindIcon(item, p, size)
    }
}

@Composable
private fun CompactRight(item: IslandItem, p: IslandPalette, size: Dp) {
    val style = MaterialTheme.typography.labelLarge.merge(Tabular).copy(fontWeight = FontWeight.SemiBold)
    @Composable
    fun T(text: String?, color: Color = p.accent) =
        // En alas estrechas la letra se encoge hasta caber ("4:35" en vez de "4:…"); solo si ni así cabe, puntos suspensivos.
        Text(
            text ?: "", style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = (style.fontSize.value * 0.62f).sp, maxFontSize = style.fontSize, stepSize = 0.5.sp,
            ),
        )

    when (item.kind) {
        Kind.MEDIA -> Visualizer(item.media?.playing == true, p.accent)
        Kind.CALL -> if (item.incoming) T("Incoming", SoftGreen) else T(chronoText(item, rememberNow()) ?: "On call", SoftGreen)
        Kind.RECORDING -> T(chronoText(item, rememberNow()) ?: "REC", SoftRed)
        Kind.PRIVACY -> PrivacyCompactRight(item, size)
        Kind.TIMER -> T(chronoText(item, rememberNow()) ?: item.compactText ?: item.title)
        Kind.NAVIGATION, Kind.TRIP -> T(item.compactText ?: item.title)
        // Linterna regulable: cinco barras que se encienden con el brillo (el porcentaje no cabe en alas estrechas).
        Kind.TORCH -> if (item.progress >= 0f) {
            val lit by animateFloatAsState(item.progress, spring(dampingRatio = 0.8f, stiffness = 600f), label = "torchBars")
            androidx.compose.foundation.Canvas(Modifier.size(size * 0.9f, size * 0.62f)) {
                val n = 5; val gap = size.toPx() * 0.07f
                val w = (this.size.width - gap * (n - 1)) / n
                for (i in 0 until n) {
                    val h = this.size.height * (0.4f + 0.6f * i / (n - 1))
                    val on = lit * n > i + 0.01f
                    drawRoundRect(
                        if (on) TorchAmber else TorchAmber.copy(alpha = 0.28f),
                        topLeft = androidx.compose.ui.geometry.Offset(i * (w + gap), this.size.height - h),
                        size = androidx.compose.ui.geometry.Size(w, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2),
                    )
                }
            }
        } else T(item.compactText, TorchAmber)
        Kind.MISSED_CALL -> T(item.compactText ?: item.title, SoftRed)
        Kind.PROGRESS, Kind.LIVE -> when {
            item.indeterminate -> LoadingIndicator(Modifier.size(size), color = p.accent)
            item.progress >= 0f -> Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { item.progress }, modifier = Modifier.size(size * 0.82f),
                    color = p.accent, trackColor = p.track, strokeWidth = 3.dp,
                )
            }
            else -> T(item.compactText ?: item.title)
        }
        else -> T(item.compactText ?: item.title)
    }
}

// ── Píldora ancha (eventos del sistema, códigos, pagos) ───────────────

@Composable
internal fun Wide(item: IslandItem, p: IslandPalette, d: Dims, copied: Boolean) {
    if (item.kind == Kind.CHARGING && item.charge != null) { ChargingPill(item, item.charge, p, d); return }
    if (item.kind == Kind.BLUETOOTH && item.buds != null) { BudsPill(item, item.buds, p, d); return }
    val color = when (item.kind) {
        Kind.CHARGING -> if (item.compactText == "off") p.accent else SoftGreen
        Kind.BATTERY -> SoftRed
        Kind.PAYMENT -> SoftGreen
        else -> p.accent
    }
    Row(
        Modifier.width(d.wideW).height(d.pillH).padding(horizontal = d.edgePad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(d.icon).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(kindIcon(item), null, tint = color, modifier = Modifier.size(d.icon * 0.6f))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (copied) "Copied" else item.title, style = MaterialTheme.typography.labelLarge,
                color = p.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(d.cameraW))
        Box(Modifier.weight(1f).padding(end = Sp.iconText), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (copied) Icon(Icons.Rounded.Check, null, tint = color, modifier = Modifier.size(18.dp).padding(end = 2.dp))
                Text(
                    item.value ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, color = color,
                    style = MaterialTheme.typography.titleSmall.merge(Tabular).copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (item.kind == Kind.OTP) 2.sp else 0.sp,
                    ),
                )
            }
        }
    }
}

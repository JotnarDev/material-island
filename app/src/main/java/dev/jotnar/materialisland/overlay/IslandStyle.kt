package dev.jotnar.materialisland.overlay

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import dev.jotnar.materialisland.data.AccentMode
import dev.jotnar.materialisland.data.BackgroundMode
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind

// ── Colores ────────────────────────────────────────────────────────────

internal val CallGreen = Color(0xFF1E8E3E)
internal val CallRed = Color(0xFFD93025)
internal val SoftGreen = Color(0xFF6DD58C)
internal val SoftRed = Color(0xFFFFB4AB)
internal val TorchAmber = Color(0xFFFFD54F)

@Immutable
data class IslandPalette(
    val bg: Color,
    val content: Color,
    val variant: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val track: Color,
)

private fun tone(argb: Int, lightness: Float, maxSat: Float = 0.9f): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = hsl[1].coerceAtMost(maxSat)
    hsl[2] = lightness
    return Color(ColorUtils.HSLToColor(hsl))
}

@Composable
internal fun palette(s: IslandSettings, item: IslandItem?, mode: Mode): IslandPalette {
    val scheme = MaterialTheme.colorScheme
    val base = when (s.background) {
        BackgroundMode.BLACK -> Color.Black
        BackgroundMode.MATERIAL -> scheme.surfaceContainer
        BackgroundMode.CUSTOM -> Color(s.customBackground.toInt())
    }
    val itemColor = item?.media?.artColor?.takeIf { s.albumTint } ?: item?.accent
    val accentArgb: Int? = when (s.accent) {
        AccentMode.MATERIAL -> if (item?.kind == Kind.MEDIA && s.albumTint) item.media?.artColor else null
        AccentMode.APP -> itemColor
        AccentMode.CUSTOM -> s.customAccent.toInt()
    }
    val accent = accentArgb?.let { tone(it, 0.72f) } ?: scheme.primary
    val accentContainer = accentArgb?.let { tone(it, 0.26f, 0.6f) } ?: scheme.primaryContainer
    val onAccentContainer = accentArgb?.let { tone(it, 0.9f) } ?: scheme.onPrimaryContainer
    val tinted = mode == Mode.EXPANDED && item?.kind == Kind.MEDIA && s.albumTint && item.media?.artColor != null
    val bg = if (tinted) lerp(base, tone(item!!.media!!.artColor!!, 0.14f, 0.55f), 0.9f) else base
    val content = Color(0xFFF2F1F6)
    return IslandPalette(
        bg = bg, content = content, variant = content.copy(alpha = 0.68f),
        accent = accent, accentContainer = accentContainer, onAccentContainer = onAccentContainer,
        track = accent.copy(alpha = 0.25f),
    )
}

/** Medidas derivadas de la cámara y la configuración. */
internal data class Dims(
    val pillH: Dp, val restD: Dp, val cameraW: Dp, val wing: Dp, val wideW: Dp, val cardW: Dp,
    val icon: Dp, val edgePad: Dp,
)

internal val Tabular = TextStyle(fontFeatureSettings = "tnum")

/**
 * Espaciado de la isla, sacado de la guía del banner de llamada entrante:
 * 10 de margen con la pantalla · banner de 76 · 12 de padding junto a un elemento redondo y 16 en los
 * demás bordes · avatar de 46 · 8 entre ícono y texto · 2 entre líneas · 12 entre grupos y botones ·
 * botones de 40 · títulos de 16.
 */
internal object Sp {
    val banner = 76.dp          // alto de una fila tipo banner
    val avatar = 46.dp          // avatar / elemento principal a la izquierda
    val action = 40.dp          // botones redondos y alto de los botones de acción
    val leadRound = 12.dp       // borde junto a un elemento redondo (avatar, ícono)
    val edge = 16.dp            // resto de bordes
    val iconText = 8.dp         // ícono → texto
    val lines = 2.dp            // entre dos líneas de texto
    val group = 12.dp           // entre grupos y entre botones
    val bannerV = (banner - avatar) / 2   // 15: centra el avatar en el banner
}

/** Para usar el color en sitios que piden ARGB. */
fun Color.argb(): Int = toArgb()

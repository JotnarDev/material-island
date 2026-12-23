package dev.jotnar.materialisland.overlay

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.materialisland.data.IdleAction
import dev.jotnar.materialisland.data.IslandSettings

// ── Tarjeta de accesos (cámara en reposo) ─────────────────────────────

private fun shortcutIcon(a: IdleAction, torch: Boolean, ringer: Int): androidx.compose.ui.graphics.vector.ImageVector = when (a) {
    IdleAction.FLASHLIGHT -> if (torch) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff
    IdleAction.SOUND_MODE -> when (ringer) {
        android.media.AudioManager.RINGER_MODE_VIBRATE -> Icons.Rounded.Vibration
        android.media.AudioManager.RINGER_MODE_SILENT -> Icons.Rounded.NotificationsOff
        else -> Icons.Rounded.NotificationsActive
    }
    IdleAction.VOLUME -> Icons.Rounded.VolumeUp
    IdleAction.ALARMS -> Icons.Rounded.Alarm
    IdleAction.TIMER -> Icons.Rounded.HourglassTop
    IdleAction.CAMERA -> Icons.Rounded.PhotoCamera
    IdleAction.INTERNET -> Icons.Rounded.Wifi
    IdleAction.SCREENSHOT -> Icons.Rounded.Screenshot
    IdleAction.NOTIFICATIONS -> Icons.Rounded.Notifications
    IdleAction.QUICK_SETTINGS -> Icons.Rounded.Tune
    IdleAction.LOCK_SCREEN -> Icons.Rounded.Lock
    IdleAction.OPEN_ISLAND_APP -> Icons.Rounded.Settings
    IdleAction.MIRROR -> Icons.Rounded.Face
    else -> Icons.Rounded.Apps
}

private fun shortcutLabel(a: IdleAction, ringer: Int): String = when (a) {
    IdleAction.SOUND_MODE -> when (ringer) {
        android.media.AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
        android.media.AudioManager.RINGER_MODE_SILENT -> "Silent"
        else -> "Sound on"
    }
    IdleAction.OPEN_ISLAND_APP -> "Island"
    IdleAction.QUICK_SETTINGS -> "Quick settings"
    else -> a.label
}

/**
 * Accesos rápidos en cuadrícula de 3 columnas. La linterna y el modo de sonido muestran su estado
 * (encendidos = color de acento).
 */
@Composable
internal fun ShortcutsCard(s: IslandSettings, p: IslandPalette, d: Dims, tick: Int, cb: IslandCallbacks) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val torch = remember(tick) { dev.jotnar.materialisland.core.Actions.torchOn }
    val ringer = remember(tick) { dev.jotnar.materialisland.core.Actions.ringerMode(ctx) }
    val items = s.shortcuts.filter { it != IdleAction.NONE && it != IdleAction.SHORTCUTS }
    Column(Modifier.width(d.cardW).padding(Sp.edge)) {
        Caption("Shortcuts", p.variant)
        Spacer(Modifier.height(Sp.group))
        if (items.isEmpty()) {
            Text("Choose shortcuts in Gestures.", style = MaterialTheme.typography.bodyMedium, color = p.variant)
        }
        items.chunked(3).forEachIndexed { r, row ->
            if (r > 0) Spacer(Modifier.height(Sp.group))
            Row(horizontalArrangement = Arrangement.spacedBy(Sp.group)) {
                row.forEach { a ->
                    val active = (a == IdleAction.FLASHLIGHT && torch) ||
                        (a == IdleAction.SOUND_MODE && ringer != android.media.AudioManager.RINGER_MODE_NORMAL)
                    val bg by androidx.compose.animation.animateColorAsState(
                        if (active) p.accent else p.accentContainer.copy(alpha = 0.55f), label = "tile",
                    )
                    val fg = if (active) Color.Black.copy(alpha = 0.85f) else p.content
                    Column(
                        Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(22.dp)).background(bg)
                            .a11yButton { cb.onShortcut(a) }
                            .pointerInput(a) { detectTapGestures { cb.onShortcut(a) } },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(shortcutIcon(a, torch, ringer), null, tint = fg, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(Sp.iconText - 2.dp))
                        Text(
                            shortcutLabel(a, ringer), style = MaterialTheme.typography.labelMedium, color = fg,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

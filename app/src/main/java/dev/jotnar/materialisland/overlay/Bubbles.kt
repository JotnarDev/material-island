package dev.jotnar.materialisland.overlay

import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jotnar.materialisland.model.IslandItem

// ── Burbujas de mensajes sin leer ─────────────────────────────────────

/**
 * Avatares apilados a la izquierda de la isla (el más reciente pegado a la isla y por encima).
 * Si hay más de [max], el primero de la izquierda es un "+N" que abre el panel.
 */
@Composable
internal fun UnreadBubbles(items: List<IslandItem>, max: Int, size: Dp, cb: IslandCallbacks, modifier: Modifier) {
    val shown = if (items.size > max) items.take(max - 1) else items.take(max)
    val extra = items.size - shown.size
    val step = size * 0.68f
    // Orden de dibujo de izquierda a derecha: "+N", los más viejos, ..., el más reciente.
    val slots: List<IslandItem?> = (if (extra > 0) listOf<IslandItem?>(null) else emptyList()) + shown.reversed()
    Box(modifier.width(size + step * (slots.size - 1)).height(size)) {
        slots.forEachIndexed { i, item ->
            androidx.compose.runtime.key(item?.id ?: "more") {
                val scale = remember { androidx.compose.animation.core.Animatable(0.3f) }
                LaunchedEffect(Unit) { scale.animateTo(1f, spring(0.5f, 420f)) }
                Box(
                    Modifier
                        .padding(start = step * i)
                        .size(size)
                        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                        .a11yButton(
                            item?.let { describe(it) } ?: "+$extra unread",
                            onLongClick = item?.let { i -> { cb.onBubbleLongPress(i) } },
                        ) { if (item != null) cb.onBubbleTap(item) else cb.onBubbleOverflow() }
                        .pointerInput(item?.id) {
                            detectTapGestures(
                                onTap = { if (item != null) cb.onBubbleTap(item) else cb.onBubbleOverflow() },
                                onLongPress = { if (item != null) cb.onBubbleLongPress(item) else cb.onBubbleOverflow() },
                            )
                        },
                ) {
                    if (item == null) {
                        Box(
                            Modifier.fillMaxSize().clip(CircleShape).background(Color.Black).padding(2.dp)
                                .clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+$extra", color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    } else {
                        val face = item.image ?: item.appIcon
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.Black).padding(2.dp).clip(CircleShape)) {
                            if (face != null) Image(face.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Box(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(item.title.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        // Insignia con el ícono de la app (solo si la cara es un avatar).
                        val badge = item.appIcon
                        if (item.image != null && badge != null) {
                            Image(
                                badge.asImageBitmap(), null,
                                Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(size * 0.42f)
                                    .clip(CircleShape).background(Color.Black).padding(1.5.dp).clip(CircleShape),
                            )
                        }
                    }
                }
            }
        }
    }
}

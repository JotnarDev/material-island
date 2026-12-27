package dev.jotnar.materialisland.overlay

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jotnar.materialisland.core.Skald
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.model.IslandItem
import kotlinx.coroutines.delay

/** Posición actual que avanza sola mientras suena. */
@Composable
private fun rememberMediaPos(m: dev.jotnar.materialisland.model.MediaInfo): Long {
    val now by androidx.compose.runtime.produceState(android.os.SystemClock.elapsedRealtime(), m.playing) {
        while (m.playing) {
            value = android.os.SystemClock.elapsedRealtime(); delay(250)
        }
    }
    return m.currentPosition(now)
}

/** Play/pausa que cambia de forma: píldora en pausa, cuadrado redondeado sonando (como el Pixel). */
@Composable
private fun PlayPauseButton(playing: Boolean, container: Color, content: Color, height: Dp, onClick: () -> Unit) {
    // Siempre el onClick más reciente: si no, se queda con el estado del primer toque y solo hace play o solo pausa.
    val click by androidx.compose.runtime.rememberUpdatedState(onClick)
    val radius by animateDpAsState(if (playing) height / 3 else height / 2, spring(0.5f, 400f), label = "pp")
    val width by animateDpAsState(if (playing) height * 1.25f else height * 1.5f, spring(0.55f, 400f), label = "ppw")
    Box(
        Modifier
            .width(width).height(height)
            .clip(RoundedCornerShape(radius))
            .background(container)
            .a11yButton("Play/pause") { click() }
            .pointerInput(Unit) { detectTapGestures { click() } },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null,
            tint = content, modifier = Modifier.size(height * 0.55f),
        )
    }
}

@Composable
private fun MediaControls(
    item: IslandItem, p: IslandPalette, playing: Boolean, cb: IslandCallbacks,
    iconTint: Color, playContainer: Color, playContent: Color, sideContainer: Color?,
) {
    // Con Skald la fila se abre hasta los bordes: abrir la app a un lado y «me gusta» al otro.
    val skald = item.pkg == Skald.PACKAGE
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (skald) Arrangement.SpaceBetween else Arrangement.spacedBy(Sp.group * 2, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun Side(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, cmd: MediaCmd) {
            val current by androidx.compose.runtime.rememberUpdatedState(item)
            Box(
                Modifier.size(Sp.avatar).clip(CircleShape)
                    .then(if (sideContainer != null) Modifier.background(sideContainer) else Modifier)
                    .a11yButton(desc) { cb.onMedia(current, cmd) }
                    .pointerInput(Unit) { detectTapGestures { cb.onMedia(current, cmd) } },
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = iconTint, modifier = Modifier.size(26.dp)) }
        }
        @Composable
        fun Extra(desc: String, onClick: () -> Unit, content: @Composable () -> Unit) {
            val click by androidx.compose.runtime.rememberUpdatedState(onClick)
            Box(
                Modifier.size(Sp.avatar).clip(CircleShape)
                    .then(if (sideContainer != null) Modifier.background(sideContainer) else Modifier)
                    .a11yButton(desc) { click() }
                    .pointerInput(Unit) { detectTapGestures { click() } },
                contentAlignment = Alignment.Center,
            ) { content() }
        }
        if (skald) Extra("Open in Skald", { cb.onOpen(item) }) { AppOrKindIcon(item, p, 30.dp) }
        Side(Icons.Rounded.SkipPrevious, "Previous", MediaCmd.PREV)
        PlayPauseButton(playing, playContainer, playContent, 52.dp) { cb.onMedia(item, MediaCmd.PLAY_PAUSE) }
        Side(Icons.Rounded.SkipNext, "Next", MediaCmd.NEXT)
        if (skald) {
            val like = item.media?.like
            // Sin «me gusta» (pódcast, libro) queda el hueco: los demás botones no se mueven.
            if (like == null) Spacer(Modifier.size(Sp.avatar))
            else Extra(like.label, { cb.onMedia(item, MediaCmd.LIKE) }) {
                Image(
                    like.icon.asImageBitmap(), null, Modifier.size(26.dp),
                    colorFilter = ColorFilter.tint(if (like.on && sideContainer == null) p.accent else iconTint),
                )
            }
        }
    }
}

/** El artista bajo el título: su logo en blanco si lo hay, y si no el nombre. */
@Composable
private fun Artist(m: dev.jotnar.materialisland.model.MediaInfo, color: Color, logoHeight: Dp) {
    val logo = m.logo
    if (logo != null) Image(
        logo.asImageBitmap(), m.artist, Modifier.height(logoHeight).widthIn(max = 180.dp),
        contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, colorFilter = ColorFilter.tint(Color.White),
    ) else Text(m.artist, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Barra de progreso con los tiempos a los lados: 0:57 ~~~~~─── 3:35 */
@Composable
private fun MediaProgress(item: IslandItem, pos: Long, color: Color, track: Color, label: Color, cb: IslandCallbacks) {
    val m = item.media ?: return
    if (m.durationMs <= 0) return
    val style = MaterialTheme.typography.labelMedium.merge(Tabular)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatDuration(pos), style = style, color = label)
        Spacer(Modifier.width(Sp.group))
        Box(Modifier.weight(1f)) {
            WavyProgress(
                progress = pos.toFloat() / m.durationMs, animate = m.playing, color = color, track = track,
                onSeek = { f -> cb.onSeek(item, f) },
            )
        }
        Spacer(Modifier.width(Sp.group))
        Text(formatDuration(m.durationMs), style = style, color = label)
    }
}

/**
 * Nivel 2: carátula 64 · título y artista · visualizador a la derecha; debajo la barra con los tiempos
 * a los lados y los controles centrados.
 */
@Composable
internal fun MediaCard(item: IslandItem, p: IslandPalette, s: IslandSettings, cb: IslandCallbacks) {
    val m = item.media ?: return
    val pos = rememberMediaPos(m)
    Column(Modifier.fillMaxWidth().padding(Sp.edge + 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MorphingArt(m.art, m.playing, 64.dp, s.morphingArt, p.accentContainer)
            Spacer(Modifier.width(Sp.edge))
            Column(Modifier.weight(1f)) {
                Text(
                    m.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = p.content, maxLines = 1, modifier = Modifier.basicMarquee(),
                )
                Spacer(Modifier.height(Sp.lines))
                Artist(m, p.variant, 20.dp)
            }
            Spacer(Modifier.width(Sp.group))
            Visualizer(m.playing, p.accent, height = 22.dp, bars = 5)
        }
        Spacer(Modifier.height(Sp.edge + 4.dp))
        MediaProgress(item, pos, p.accent, p.track, p.variant, cb)
        Spacer(Modifier.height(Sp.edge))
        MediaControls(
            item, p, m.playing, cb, iconTint = p.content,
            playContainer = p.accent, playContent = Color.Black.copy(alpha = 0.85f), sideContainer = null,
        )
    }
}

/**
 * Nivel 3: la carátula ocupa toda la tarjeta y los controles flotan encima sobre un panel que
 * desenfoca la misma carátula (efecto de cristal), para separar los controles de la imagen.
 */
@Composable
internal fun MediaFull(
    item: IslandItem, p: IslandPalette, d: Dims, s: IslandSettings, cb: IslandCallbacks,
    footer: (@Composable () -> Unit)? = null,
) {
    val m = item.media ?: return
    val pos = rememberMediaPos(m)
    val art = m.art
    var panelH by remember { mutableStateOf(0) }
    val fallback = androidx.compose.ui.graphics.SolidColor(p.accentContainer)
    Box(Modifier.width(d.cardW).height(d.cardW * 1.08f)) {
        @Composable
        fun ArtLayer(modifier: Modifier) {
            if (art != null) Image(art.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
            else Box(modifier.background(fallback))
        }
        ArtLayer(Modifier.matchParentSize())
        // Desenfoque progresivo: varias copias de la carátula, cada una más desenfocada y visible
        // más abajo, que se funden con un degradado. Arriba nítida → abajo desenfoque completo.
        val fadeLen = 72.dp
        listOf(6.dp to 0f, 14.dp to 0.33f, 30.dp to 0.66f).forEach { (radius, stage) ->
            ArtLayer(
                Modifier.matchParentSize()
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val top = size.height - panelH - fadeLen.toPx()
                        val start = top + (size.height - top) * stage * 0.6f
                        val end = start + fadeLen.toPx()
                        drawRect(
                            Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = start, endY = end),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                    .blur(radius, BlurredEdgeTreatment.Rectangle),
            )
        }
        // Velo negro en degradado: transparente arriba, negro abajo, para que el texto se lea.
        Box(
            Modifier.matchParentSize().drawBehind {
                val top = size.height - panelH - fadeLen.toPx()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.45f), 1f to Color.Black.copy(alpha = 0.85f),
                        startY = top, endY = size.height,
                    ),
                )
            },
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .onSizeChanged { panelH = it.height }
                .padding(start = Sp.edge + 4.dp, end = Sp.edge + 4.dp, top = Sp.edge, bottom = if (footer == null) Sp.edge + 4.dp else 0.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            m.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(),
                        )
                        Spacer(Modifier.height(Sp.lines))
                        Artist(m, Color.White.copy(alpha = 0.75f), 24.dp)
                    }
                    Spacer(Modifier.width(Sp.group))
                    Visualizer(m.playing, Color.White, height = 22.dp, bars = 5)
                }
                Spacer(Modifier.height(Sp.group))
                MediaProgress(item, pos, Color.White, Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.75f), cb)
                Spacer(Modifier.height(Sp.group))
                MediaControls(
                    item, p, m.playing, cb, iconTint = Color.White,
                    playContainer = Color.White, playContent = Color.Black.copy(alpha = 0.85f),
                    sideContainer = Color.White.copy(alpha = 0.16f),
                )
                if (footer != null) {
                    Spacer(Modifier.height(Sp.group))
                    footer()
                }
            }
        }
        // Ícono de la app arriba a la izquierda, sobre una pastilla translúcida.
        // Con Skald no: su icono ya es el botón de abrir de la fila de controles.
        if (item.pkg != Skald.PACKAGE) Box(
            Modifier.align(Alignment.TopStart).padding(Sp.edge).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.35f)).padding(4.dp),
        ) { AppOrKindIcon(item, p, 24.dp) }
    }
}

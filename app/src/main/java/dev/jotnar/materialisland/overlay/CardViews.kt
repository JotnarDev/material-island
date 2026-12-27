package dev.jotnar.materialisland.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.Text
import dev.jotnar.materialisland.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.model.ActionStyle
import dev.jotnar.materialisland.model.IslandAction
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ── Tarjeta expandida / aviso ─────────────────────────────────────────

@Composable
internal fun Card(
    item: IslandItem, p: IslandPalette, d: Dims, s: IslandSettings, ui: IslandUi, cb: IslandCallbacks,
    sizeSpec: androidx.compose.animation.core.FiniteAnimationSpec<IntSize>,
) {
    Column(Modifier.width(d.cardW).animateContentSize(sizeSpec)) {
        when (item.kind) {
            // Llamadas y mensajes son banners: la etiqueta de la app va encima del nombre, sin encabezado.
            Kind.CALL -> CallBody(item, p, cb)
            Kind.NOTIFICATION -> NotificationBody(item, p, ui, cb)
            Kind.CHARGING -> ChargingCard(item, p)
            Kind.BLUETOOTH -> BudsCard(item, p)
            Kind.MEDIA -> androidx.compose.animation.AnimatedContent(
                targetState = ui.full,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(90)))
                        .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ -> sizeSpec })
                },
                label = "mediaLevel",
            ) { full ->
                if (full) MediaFull(item, p, d, s, cb, footer = pageDots(item, p.copy(accent = Color.White, track = Color.White.copy(alpha = 0.3f)), ui))
                else MediaCard(item, p, s, cb)
            }
            else -> {
                CardHeader(item, p, d)
                Column(Modifier.padding(start = Sp.edge, end = Sp.edge, bottom = Sp.edge)) {
                    when (item.kind) {
                        Kind.TIMER, Kind.RECORDING -> TimerBody(item, p, cb)
                        Kind.NAVIGATION -> NavBody(item, p, cb)
                        Kind.TRIP -> TripBody(item, p) { ActionRow(item, p, cb) }
                        Kind.PRIVACY -> PrivacyBody(item, p) { ActionRow(item, p, cb) }
                        else -> ProgressBody(item, p, cb)
                    }
                }
            }
        }
        // En la música a toda carátula los puntos van dentro, sobre la portada: debajo la cortarían.
        if (!(item.kind == Kind.MEDIA && ui.full)) pageDots(item, p, ui)?.invoke()
    }
}

/** Los puntos de página de esta tarjeta, o null si no hay otra actividad a la que pasar. */
private fun pageDots(item: IslandItem, p: IslandPalette, ui: IslandUi): (@Composable () -> Unit)? =
    if (ui.pageCount >= 2 && item.kind.persistent && ui.pageIndex >= 0) ({ PageDots(ui.pageCount, ui.pageIndex, p) }) else null

/** Puntos de página: cuántas actividades hay y en cuál estás. Deslizar de lado pasa a la siguiente. */
@Composable
private fun PageDots(count: Int, index: Int, p: IslandPalette) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count.coerceAtMost(6)) { i ->
            val active = i == index
            val w by androidx.compose.animation.core.animateDpAsState(
                if (active) 16.dp else 6.dp, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 800f), label = "dot",
            )
            Box(Modifier.width(w).height(6.dp).clip(CircleShape).background(if (active) p.accent else p.track))
        }
    }
}

@Composable
private fun CardHeader(item: IslandItem, p: IslandPalette, d: Dims) {
    Row(
        Modifier.fillMaxWidth().height(d.pillH).padding(horizontal = Sp.edge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            AppOrKindIcon(item, p, 20.dp)
            Spacer(Modifier.width(Sp.iconText))
            Text(
                item.appLabel ?: kindLabel(item.kind), style = MaterialTheme.typography.labelLarge,
                color = p.variant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (item.concealed) {
                Spacer(Modifier.width(Sp.iconText / 2))
                Icon(Icons.Rounded.Lock, null, tint = p.variant, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(d.cameraW))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            val style = MaterialTheme.typography.labelLarge.merge(Tabular)
            when (item.kind) {
                Kind.MEDIA -> Visualizer(item.media?.playing == true, p.accent, height = 14.dp)
                Kind.CALL -> Text(
                    if (item.incoming) "Incoming" else chronoText(item, rememberNow()) ?: "", style = style, color = SoftGreen,
                )
                Kind.PROGRESS, Kind.LIVE -> if (item.progress >= 0f) Text("${(item.progress * 100).roundToInt()}%", style = style, color = p.accent)
                Kind.NOTIFICATION -> Text("now", style = style, color = p.variant)
                Kind.TRIP -> item.trip?.let { Text(it.stages[it.stage], style = style, color = p.accent) }
                else -> Unit
            }
        }
    }
}

@Composable
internal fun ActionRow(item: IslandItem, p: IslandPalette, cb: IslandCallbacks, actions: List<IslandAction> = item.actions) {
    if (actions.isEmpty()) return
    Spacer(Modifier.height(Sp.group))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Sp.group)) {
        actions.take(3).forEach { a ->
            FilledTonalButton(
                onClick = { if (a.onReply != null) cb.onReplyStart(item) else cb.onAction(item, a) },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = p.accentContainer, contentColor = p.onAccentContainer,
                ),
                contentPadding = PaddingValues(horizontal = Sp.group, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(Sp.action),
            ) {
                if (a.onReply != null) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Sp.iconText / 2))
                }
                Text(a.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Avatar(item: IslandItem, p: IslandPalette, size: Dp) {
    val img = item.image
    if (item.concealed) {
        Box(Modifier.size(size).clip(CircleShape).background(p.accentContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, null, tint = p.onAccentContainer, modifier = Modifier.size(size * 0.5f))
        }
    } else if (img != null) {
        Image(img.asImageBitmap(), null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.size(size).clip(CircleShape).background(p.accentContainer), contentAlignment = Alignment.Center) {
            Text(
                item.title.trim().take(1).uppercase(), color = p.onAccentContainer,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

/** Una línea pequeña encima del título (app, estado, hora), como "iPhone" en la guía. */
@Composable
internal fun Caption(text: String, color: Color) = Text(
    text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/**
 * Banner de llamada, medidas de la guía: 76 de alto · 12 | avatar 46 | 8 | etiqueta + nombre (16) | 12 |
 * botones de 40 separados 12 | 16.
 */
@Composable
private fun CallBody(item: IslandItem, p: IslandPalette, cb: IslandCallbacks) {
    val round = item.actions.filter { it.style != ActionStyle.NORMAL }
    val other = item.actions.filter { it.style == ActionStyle.NORMAL }
    Row(
        Modifier.fillMaxWidth().height(Sp.banner).padding(start = Sp.leadRound, end = Sp.edge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(item, p, Sp.avatar)
        Spacer(Modifier.width(Sp.iconText))
        Column(Modifier.weight(1f)) {
            val caption = if (item.incoming) item.appLabel ?: "Incoming call"
            else chronoText(item, rememberNow()) ?: item.text ?: "On call"
            Caption(caption, if (item.incoming) p.variant else SoftGreen)
            Spacer(Modifier.height(Sp.lines))
            Text(
                item.title, style = MaterialTheme.typography.titleMedium, color = p.content,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(Sp.group))
        round.forEachIndexed { i, a ->
            if (i > 0) Spacer(Modifier.width(Sp.group))
            CallButton(a, item.incoming) { cb.onAction(item, a) }
        }
    }
    if (other.isNotEmpty()) {
        Column(Modifier.padding(start = Sp.edge, end = Sp.edge, bottom = Sp.edge)) {
            ActionRow(item, p, cb, other)
        }
    }
}

@Composable
private fun CallButton(a: IslandAction, incoming: Boolean, onClick: () -> Unit) {
    val positive = a.style == ActionStyle.POSITIVE
    val wiggle = if (positive && incoming) {
        val t = rememberInfiniteTransition(label = "wiggle")
        val r by t.animateFloat(-14f, 14f, infiniteRepeatable(tween(140, easing = LinearEasing), RepeatMode.Reverse), label = "r")
        val gate by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "g")
        if (gate < 0.35f) r else 0f
    } else 0f
    FilledIconButton(
        onClick = onClick, modifier = Modifier.size(Sp.action), shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (positive) CallGreen else CallRed, contentColor = Color.White,
        ),
    ) {
        Icon(
            if (positive) Icons.Rounded.Call else Icons.Rounded.CallEnd, dev.jotnar.materialisland.i18n.Tr.tr(a.title),
            modifier = Modifier.size(22.dp).rotate(wiggle),
        )
    }
}

@Composable
private fun TimerBody(item: IslandItem, p: IslandPalette, cb: IslandCallbacks) {
    val now = rememberNow()
    val red = item.kind == Kind.RECORDING
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                chronoText(item, now) ?: item.compactText ?: item.title,
                style = MaterialTheme.typography.displayMedium.merge(Tabular).copy(fontWeight = FontWeight.Medium),
                color = if (red) SoftRed else p.accent, maxLines = 1,
            )
            val sub = listOfNotNull(item.title.takeIf { chronoText(item, now) != null }, item.text).joinToString(" · ")
            if (sub.isNotBlank()) Spacer(Modifier.height(Sp.lines))
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = p.variant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PulsingShapeIcon(
            if (red) Icons.Rounded.FiberManualRecord else Icons.Rounded.Timer,
            if (red) CallRed else p.accentContainer, if (red) Color.White else p.onAccentContainer, Sp.avatar + Sp.iconText, true,
        )
    }
    ActionRow(item, p, cb)
}

@Composable
private fun NavBody(item: IslandItem, p: IslandPalette, cb: IslandCallbacks) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Sp.avatar).clip(RoundedCornerShape(14.dp)).background(p.accentContainer), contentAlignment = Alignment.Center) {
            val img = item.image
            if (img != null) Image(img.asImageBitmap(), null, Modifier.size(Sp.avatar * 0.7f))
            else Icon(Icons.Rounded.TurnRight, null, tint = p.onAccentContainer, modifier = Modifier.size(Sp.avatar * 0.62f))
        }
        Spacer(Modifier.width(Sp.group))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = p.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
            item.text?.let { Spacer(Modifier.height(Sp.lines)); Text(it, style = MaterialTheme.typography.bodyMedium, color = p.variant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
    ActionRow(item, p, cb)
}

@Composable
private fun ProgressBody(item: IslandItem, p: IslandPalette, cb: IslandCallbacks) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val img = item.image
        if (img != null) Image(img.asImageBitmap(), null, Modifier.size(Sp.avatar).clip(RoundedCornerShape(14.dp)))
        else AppOrKindIcon(item, p, Sp.avatar)
        Spacer(Modifier.width(Sp.group))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = p.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
            item.text?.let { Spacer(Modifier.height(Sp.lines)); Text(it, style = MaterialTheme.typography.bodyMedium, color = p.variant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (item.indeterminate) { Spacer(Modifier.width(Sp.group)); LoadingIndicator(Modifier.size(Sp.action), color = p.accent) }
    }
    if (item.line != null) {
        Spacer(Modifier.height(Sp.group))
        SegmentedProgress(item.line, p)
    } else if (!item.indeterminate && item.progress >= 0f) {
        Spacer(Modifier.height(Sp.group))
        WavyProgress(item.progress, animate = true, color = p.accent, track = p.track)
    }
    ActionRow(item, p, cb)
}

/**
 * Mensaje como banner: 12 | avatar 46 | 8 | "App · now" encima del remitente (16) y el texto | 16.
 * Las acciones (40 de alto, separadas 12) van debajo con 16 a los lados.
 */
@Composable
private fun NotificationBody(item: IslandItem, p: IslandPalette, ui: IslandUi, cb: IslandCallbacks) {
    Row(
        Modifier.fillMaxWidth().padding(start = Sp.leadRound, end = Sp.edge, top = Sp.bannerV, bottom = Sp.bannerV),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(item, p, Sp.avatar)
        Spacer(Modifier.width(Sp.iconText))
        Column(
            Modifier.weight(1f).heightIn(min = Sp.avatar).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.Center,
        ) {
            Caption(listOfNotNull(item.appLabel, tr("now")).joinToString(" · "), p.variant)
            Spacer(Modifier.height(Sp.lines))
            Text(
                item.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = p.content, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            item.text?.let {
                Spacer(Modifier.height(Sp.lines))
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = p.variant,
                    maxLines = if (ui.expanded) 10 else 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val reply = item.actions.firstOrNull { it.onReply != null }
    Column(Modifier.padding(start = Sp.edge, end = Sp.edge, bottom = if (item.actions.isEmpty()) 0.dp else Sp.edge)) {
        if (ui.replyingId == item.id && reply != null) {
            ReplyField(p, onSend = { cb.onReplySend(item, reply, it) }, onCancel = { cb.onReplyCancel() })
        } else if (item.actions.isNotEmpty()) {
            // El banner ya deja 15 debajo del texto: la fila va sin espacio extra arriba.
            ActionRowTight(item, p, cb)
        }
    }
}

/** Fila de acciones sin el espacio superior (cuando el bloque de arriba ya trae su padding). */
@Composable
private fun ActionRowTight(item: IslandItem, p: IslandPalette, cb: IslandCallbacks) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Sp.group)) {
        item.actions.take(3).forEach { a ->
            FilledTonalButton(
                onClick = { if (a.onReply != null) cb.onReplyStart(item) else cb.onAction(item, a) },
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = p.accentContainer, contentColor = p.onAccentContainer),
                contentPadding = PaddingValues(horizontal = Sp.group, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(Sp.action),
            ) {
                if (a.onReply != null) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Sp.iconText / 2))
                }
                Text(a.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ReplyField(p: IslandPalette, onSend: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(180)
        runCatching { fr.requestFocus() }
        kb?.show()
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.accentContainer.copy(alpha = 0.55f))
            .padding(start = Sp.edge, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text, onValueChange = { text = it },
            modifier = Modifier.weight(1f).focusRequester(fr).padding(vertical = Sp.group),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.content),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank()) onSend(text) }),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("Write a reply…", color = p.variant, style = MaterialTheme.typography.bodyLarge)
                    inner()
                }
            },
        )
        IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, dev.jotnar.materialisland.i18n.Tr.tr("Cancel"), tint = p.variant) }
        FilledIconButton(
            onClick = { if (text.isNotBlank()) onSend(text) },
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = p.accent, contentColor = Color.Black),
        ) { Icon(Icons.AutoMirrored.Rounded.Send, dev.jotnar.materialisland.i18n.Tr.tr("Send")) }
    }
}

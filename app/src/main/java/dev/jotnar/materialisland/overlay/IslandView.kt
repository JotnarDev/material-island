package dev.jotnar.materialisland.overlay

import androidx.compose.ui.unit.Density
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import dev.jotnar.materialisland.i18n.tr
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlinx.coroutines.launch
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.Animatable
import dev.jotnar.materialisland.data.OpenStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.jotnar.materialisland.data.IdleAction
import dev.jotnar.materialisland.data.IslandSettings
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Nombre y acciones de la isla según cómo esté abierta. */
private fun islandSemantics(ui: IslandUi, mode: Mode, item: IslandItem?, cb: IslandCallbacks, idleTouchable: Boolean): Modifier {
    if (mode == Mode.HIDDEN || mode == Mode.REST && (!idleTouchable || ui.screenReader)) return Modifier
    val open = item?.let { i -> { cb.onOpen(i) } }
    val next = if (ui.pageCount >= 2) ({ cb.onNextActivity() }) else null
    return when (mode) {
        // Abierta, cada botón se recorre por separado; el contenedor solo ofrece las acciones generales.
        Mode.PEEK, Mode.EXPANDED -> Modifier.semantics {
            if (ui.glance) contentDescription = dev.jotnar.materialisland.i18n.Tr.tr("At a glance")
            else if (item != null) contentDescription = item.appLabel ?: describe(item)
            customActions = a11yActions("Close" to { cb.onClose() }, "Open app" to open, "Next activity" to next)
        }
        else -> Modifier.a11yPill(
            describe(item),
            announce = item != null && !item.kind.persistent,
            actions = a11yActions("Open app" to open, "Dismiss" to item?.takeIf { !it.kind.persistent }?.let { { cb.onClose() } }, "Next activity" to next),
            onLongClick = { cb.onLongPress(item, mode) },
            onClick = { cb.onTap(item, mode) },
        )
    }
}

// La píldora mide lo que la cámara y los botones tienen alto fijo: la letra crece con la del sistema, hasta donde cabe.
private const val PILL_MAX_FONT_SCALE = 1.3f
private const val CARD_MAX_FONT_SCALE = 1.6f

/** Por debajo del tope se respeta la escala del sistema tal cual (en Android 14+ no es lineal). */
@Composable
private fun CappedFontScale(max: Float, base: Density, content: @Composable () -> Unit) {
    val density = if (base.fontScale > max) Density(base.density, max) else base
    androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides density, content = content)
}

// ── Composable principal ──────────────────────────────────────────────

/**
 * La isla completa. La usa el overlay real y también la vista previa de la app (con [interactive]
 * en false y callbacks vacíos).
 */
@Composable
fun IslandView(
    ui: IslandUi,
    geo: IslandGeometry,
    s: IslandSettings,
    cb: IslandCallbacks,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    MaterialTheme(
        colorScheme = dynamicDarkColorScheme(ctx),
        typography = remember { dev.jotnar.materialisland.ui.theme.PixelFonts.typography() },
    ) {
        IslandBody(ui, geo, s, cb, modifier)
    }
}

@Composable
private fun IslandBody(ui: IslandUi, geo: IslandGeometry, s: IslandSettings, cb: IslandCallbacks, modifier: Modifier) {
    val density = LocalDensity.current
    val systemDensity = density
    val primary = if (ui.glance) null else ui.state.primary
    val targetMode = resolveMode(ui)
    val bar = s.openStyle == OpenStyle.BAR
    // La barra usa toda la animación de la gota; además, en reposo se extiende de borde a borde.
    val drop = s.openStyle == OpenStyle.DROP || bar

    // Estilo "gota": la isla no cambia de forma sobre la cámara. Una gota (tamaño de reposo) se
    // estira desde la cámara con un cuello líquido, se suelta, cae rebotando y al aterrizar se abre.
    // Al cerrar: se encoge a gota, sube, el cuello vuelve a formarse y se reabsorbe en la cámara.
    // `mode` es lo que se dibuja (va por detrás de `targetMode` durante la caída/subida).
    var mode by remember { mutableStateOf(targetMode) }
    var lowered by remember { mutableStateOf(drop && !targetMode.isResting()) }
    val pillH = (geo.holeDiameterDp + 2 * s.pillPaddingDp).dp
    val dims = Dims(
        pillH = pillH,
        restD = (geo.holeDiameterDp + s.restSizeAdjustDp).dp,
        cameraW = (geo.holeDiameterDp + 12f).dp,
        wing = s.wingDp.dp,
        wideW = s.wideWidthDp.dp,
        cardW = (geo.widthDp - 2 * s.expandedMarginDp).dp,
        icon = pillH - 12.dp,
        edgePad = 6.dp,
    )

    val stiff = 380f * s.speed
    val sizeSpec = spring<IntSize>(
        // En el estilo gota, el encogimiento a gota no rebota (si no, pasa por una barra delgada).
        dampingRatio = if (drop && mode.isResting()) 0.9f else s.damping,
        stiffness = stiff,
    )
    val dpSpec = spring<Dp>(dampingRatio = s.damping, stiffness = stiff)

    val resting = mode.isResting()
    val holeTop = geo.holeCenterYDp.dp
    val restTop = holeTop - dims.restD / 2 + s.offsetYDp.dp
    val dropTop = holeTop + dims.restD / 2 + s.dropGapDp.dp + s.offsetYDp.dp
    // Punto donde el cuello se corta: un poco antes de llegar, para que la gota "se suelte" y rebote.
    val breakTop = dropTop - s.dropGapDp.dp * 0.35f
    val morphTop by animateDpAsState(
        (if (resting) holeTop - dims.restD / 2 else holeTop - pillH / 2) + s.offsetYDp.dp, dpSpec, label = "top",
    )
    val dropAnim = remember { Animatable(if (lowered) dropTop else restTop, Dp.VectorConverter) }
    // Burbujas de mensajes en el estilo gota: 0 = en su sitio, 1 = guardadas dentro de la cámara.
    // Se guardan antes de que la gota se mueva y vuelven a salir cuando la animación termina.
    val bubblesIn = remember { Animatable(0f) }
    // Lo que va a los lados de la cámara: burbujas (izquierda) y At a glance (derecha).
    val hasUnread = ui.unread.isNotEmpty() || ui.glanceOn
    suspend fun stowBubbles() {
        if (!hasUnread) { bubblesIn.snapTo(1f); return }
        // Entre reposo y píldora siguen visibles junto a la cámara: no hace falta guardarlos.
        val sideMode = { m: Mode -> m == Mode.REST || m == Mode.COMPACT }
        if (sideMode(mode) && sideMode(targetMode)) return
        val visible = mode == Mode.REST || mode == Mode.COMPACT
        if (visible) bubblesIn.animateTo(1f, tween((200 / s.speed).toInt(), easing = FastOutSlowInEasing))
        else bubblesIn.snapTo(1f)
    }
    suspend fun releaseBubbles() = bubblesIn.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 420f * s.speed))
    // Barra: 1 = de borde a borde, 0 = recogida dentro de la cámara.
    val barK = remember { Animatable(if (bar && targetMode.isResting()) 1f else 0f) }
    suspend fun barIn() = barK.animateTo(0f, tween((260 / s.speed).toInt(), easing = CubicBezierEasing(0.6f, 0f, 0.9f, 0.6f)))
    suspend fun barOut() = barK.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f * s.speed))
    LaunchedEffect(targetMode, drop, bar, restTop, dropTop) {
        if (!drop) { mode = targetMode; lowered = false; bubblesIn.snapTo(0f); barK.snapTo(0f); return@LaunchedEffect }
        if (!bar) barK.snapTo(0f)
        val wantDown = !targetMode.isResting()
        when {
            wantDown && !lowered -> {
                // Barra: primero se recoge hacia la cámara, como si la absorbiera; luego cae la gota.
                if (bar && barK.value > 0f) { launch { stowBubbles() }; barIn() }
                // La gota empieza a estirarse cuando las burbujas ya casi están dentro.
                val stow = launch { stowBubbles() }
                delay((130 / s.speed).toLong())
                lowered = true; mode = Mode.REST
                // 1) se estira despacio con el cuello  2) se suelta y cae con rebote  3) se abre
                dropAnim.animateTo(breakTop, tween((240 / s.speed).toInt(), easing = CubicBezierEasing(0.55f, 0f, 0.85f, 0.55f)))
                launch { dropAnim.animateTo(dropTop, spring(dampingRatio = 0.42f, stiffness = stiff * 1.1f)) }
                delay((90 / s.speed).toLong())
                mode = targetMode
                stow.join()
                delay((320 / s.speed).toLong())                                    // que termine de abrirse
                releaseBubbles()
            }
            !wantDown && lowered -> {
                stowBubbles()
                mode = Mode.REST
                delay((220 / s.speed).toLong())                                    // se encoge a gota
                // Sube; las burbujas salen en cuanto la gota se reabsorbe, sin esperar a que el resorte se asiente.
                launch { dropAnim.animateTo(restTop, spring(dampingRatio = 0.62f, stiffness = stiff * 0.8f)) }
                delay((300 / s.speed).toLong())
                lowered = false; mode = targetMode
                if (bar) launch { barOut() }
                releaseBubbles()
            }
            else -> {
                mode = targetMode
                if (!dropAnim.isRunning) dropAnim.snapTo(if (lowered) dropTop else restTop)
                if (bar && !wantDown && barK.value < 1f && !barK.isRunning) launch { barOut() }
                if (bubblesIn.value != 0f) releaseBubbles()
            }
        }
    }
    val top = if (drop) dropAnim.value else morphTop
    val corner by animateDpAsState(
        when (mode) {
            Mode.REST, Mode.HIDDEN -> dims.restD / 2
            Mode.COMPACT, Mode.WIDE -> pillH / 2
            else -> s.expandedCornerDp.dp
        },
        dpSpec, label = "corner",
    )
    val alpha by animateFloatAsState(if (mode == Mode.HIDDEN) 0f else 1f, tween(220), label = "alpha")
    val pal = palette(s, primary, mode)
    val bg by animateColorAsState(if (resting) Color.Black else pal.bg, tween(260), label = "bg")
    val outline = s.outline && !resting || s.calibration
    val outlineColor = if (s.calibration) Color(0xFFFF5449) else pal.accent.copy(alpha = 0.35f)

    // Gestos (con el estado más reciente aunque el pointerInput no se reinicie).
    val curItem by rememberUpdatedState(primary)
    val curMode by rememberUpdatedState(mode)
    var pressed by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    // Linterna regulable: deslizar de lado cambia la intensidad en vez de pasar de actividad.
    var torchDrag by remember { mutableStateOf(false) }
    var torchStart by remember { mutableStateOf(-1f) }
    val pressScale by animateFloatAsState(
        if (pressed) (if (curMode == Mode.EXPANDED || curMode == Mode.PEEK) 0.985f else 0.94f) else 1f,
        spring(dampingRatio = 0.5f, stiffness = 700f), label = "press",
    )
    val stretchY by animateFloatAsState(
        if (dragging) (drag.y * 0.18f).coerceIn(-24f, 40f) else 0f, spring(0.45f, 500f), label = "stretchY",
    )
    val stretchX by animateFloatAsState(
        if (dragging && !torchDrag) (drag.x * 0.12f).coerceIn(-30f, 30f) else 0f, spring(0.45f, 500f), label = "stretchX",
    )

    var mainRect by remember { mutableStateOf(Rect.Zero) }
    var satRect by remember { mutableStateOf<Rect?>(null) }
    var bubblesRect by remember { mutableStateOf<Rect?>(null) }
    val showBubbles = ui.unread.isNotEmpty() && (mode == Mode.REST || mode == Mode.COMPACT)
    val bubblesTouchable = showBubbles && bubblesIn.value == 0f
    var glanceRect by remember { mutableStateOf<Rect?>(null) }
    // En Morph la píldora con actividad empuja el icono hacia los iconos de estado de Android: solo en reposo.
    // En gota y barra se queda junto a la cámara, así que también se ve con una actividad.
    val showGlance = ui.glanceOn && (mode == Mode.REST || (mode == Mode.COMPACT && drop))
    val glanceTouchable = showGlance && bubblesIn.value == 0f

    val secondary = ui.state.secondary
    val showSat = s.showSecondary && mode == Mode.COMPACT && secondary != null
    var lastSecondary by remember { mutableStateOf(secondary) }
    if (secondary != null) lastSecondary = secondary

    // Zona táctil: solo la isla (y la burbuja). Fuera de ella los toques pasan a la app de debajo.
    val idleTouchable = s.idleTap != IdleAction.NONE || s.idleLongPress != IdleAction.NONE ||
        s.idleDoubleTap != IdleAction.NONE || s.calibration
    // El doble toque retrasa el toque simple, así que solo se escucha en reposo y si está configurado.
    val doubleTapOn = mode == Mode.REST && s.idleDoubleTap != IdleAction.NONE
    LaunchedEffect(mainRect, satRect, bubblesRect, glanceRect, mode, showSat, bubblesTouchable, glanceTouchable, idleTouchable, ui.screenReader) {
        val m = with(density) { 6.dp.toPx() }
        val rects = buildList {
            val touchMain = when (mode) {
                Mode.HIDDEN -> false
                Mode.REST -> idleTouchable && !ui.screenReader
                else -> true
            }
            if (touchMain && mainRect != Rect.Zero) add(mainRect.inflate(m).toAndroid())
            if (showSat) satRect?.let { add(it.inflate(m).toAndroid()) }
            if (bubblesTouchable) bubblesRect?.let { add(it.inflate(m).toAndroid()) }
            // El icono ya trae su margen táctil dentro (GLANCE_TOUCH_PAD).
            if (glanceTouchable) glanceRect?.let { add(it.toAndroid()) }
        }
        cb.onBounds(rects)
    }

    val cx = with(density) { (geo.holeCenterXDp + s.offsetXDp).dp.roundToPx() }
    val gapPx = with(density) { 6.dp.roundToPx() }

    Layout(
        contents = listOf(
            {
                // Estilo barra: de borde a borde en reposo, con la hora y la batería. Sin toques: deja bajar las notificaciones.
                if (bar && mode != Mode.HIDDEN && barK.value > 0.001f) {
                    val k = barK.value.coerceIn(0f, 1.04f)
                    val contentA = ((k - 0.7f) / 0.3f).coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
                    ) {
                        // Sitio a cada lado: hasta las burbujas / At a glance o, si no hay, hasta la cámara.
                        val pad = 16.dp
                        val margin = s.barMarginDp.dp
                        val camL = with(density) { (bubblesRect?.takeIf { showBubbles }?.left ?: (cx - dims.restD.toPx() / 2)).toDp() }
                        val camR = with(density) { (glanceRect?.takeIf { showGlance }?.right ?: (cx + dims.restD.toPx() / 2)).toDp() }
                        val screenW = geo.widthDp.dp
                        BarStatusContent(
                            s.barItems,
                            leftMax = (camL - margin - pad - 8.dp).coerceAtLeast(0.dp),
                            rightMax = (screenW - margin - pad - camR - 8.dp).coerceAtLeast(0.dp),
                            modifier = Modifier.fillMaxSize().padding(horizontal = pad).graphicsLayer { this.alpha = contentA },
                        )
                    }
                }
            },
            {
                // El contenedor lleva fondo, forma y gestos; AnimatedContent solo anima tamaño y contenido.
                Box(
                    Modifier
                            .graphicsLayer {
                                this.alpha = alpha
                                scaleX = pressScale * (1f + abs(stretchX) / 600f)
                                scaleY = pressScale * (1f + stretchY.coerceAtLeast(0f) / 400f)
                                translationX = stretchX
                                translationY = stretchY
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            }
                            .onGloballyPositioned { mainRect = it.boundsInWindow() }
                            .clip(RoundedCornerShape(corner))
                            .background(bg)
                            .then(if (outline) Modifier.border(1.dp, outlineColor, RoundedCornerShape(corner)) else Modifier)
                            .then(
                                islandSemantics(ui, mode, primary, cb, idleTouchable),
                            )
                            .pointerInput(doubleTapOn) {
                                detectTapGestures(
                                    onPress = {
                                        pressed = true; cb.onPressChanged(true)
                                        tryAwaitRelease()
                                        pressed = false; cb.onPressChanged(false)
                                    },
                                    onDoubleTap = if (doubleTapOn) { _ -> cb.onDoubleTap(curItem, curMode) } else null,
                                    onTap = { cb.onTap(curItem, curMode) },
                                    onLongPress = { cb.onLongPress(curItem, curMode) },
                                )
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        drag = Offset.Zero; dragging = true; torchDrag = false
                                        val it = curItem
                                        torchStart = if (it?.kind == Kind.TORCH && curMode == Mode.COMPACT) it.progress else -1f
                                    },
                                    onDragCancel = { dragging = false; torchDrag = false },
                                    onDragEnd = {
                                        dragging = false
                                        val d = drag
                                        if (torchDrag) torchDrag = false
                                        else if (maxOf(abs(d.x), abs(d.y)) > 16.dp.toPx()) {
                                            val dir = if (abs(d.x) > abs(d.y)) {
                                                if (d.x > 0) Swipe.RIGHT else Swipe.LEFT
                                            } else if (d.y > 0) Swipe.DOWN else Swipe.UP
                                            cb.onSwipe(curItem, curMode, dir)
                                        }
                                    },
                                    onDrag = { c, delta ->
                                        c.consume(); drag += delta
                                        if (torchStart >= 0f && (torchDrag || (abs(drag.x) > 12.dp.toPx() && abs(drag.x) > abs(drag.y)))) {
                                            torchDrag = true
                                            cb.onTorchStrength(torchStart + drag.x / mainRect.width.coerceAtLeast(1f))
                                        }
                                    },
                                )
                            },
                ) {
                    AnimatedContent(
                        targetState = Frame(mode, primary, ui.glance),
                        contentKey = { Triple(it.mode, it.item?.id, it.glance) },
                        transitionSpec = {
                            (fadeIn(tween(200, delayMillis = 70)) + scaleIn(spring(s.damping, stiff), initialScale = 0.92f))
                                .togetherWith(fadeOut(tween(80)) + scaleOut(tween(120), targetScale = 0.96f))
                                .using(SizeTransform(clip = true) { _, _ -> sizeSpec })
                        },
                        contentAlignment = Alignment.TopCenter,
                        label = "island",
                ) { frame ->
                        val item = frame.item
                        val p = palette(s, item, frame.mode)
                        // En píldora habla el contenedor: los textos de dentro se callan para no repetirse.
                        val card = frame.mode == Mode.PEEK || frame.mode == Mode.EXPANDED
                        val quiet = if (frame.mode == Mode.COMPACT || frame.mode == Mode.WIDE) Modifier.clearAndSetSemantics {} else Modifier
                        CappedFontScale(if (card) CARD_MAX_FONT_SCALE else PILL_MAX_FONT_SCALE, systemDensity) { Box(quiet) { when (frame.mode) {
                            Mode.HIDDEN, Mode.REST -> Box(Modifier.size(dims.restD))
                            Mode.COMPACT -> if (item != null) Compact(item, p, dims, s)
                            Mode.WIDE -> if (item != null) Wide(item, p, dims, ui.copiedId == item.id)
                            Mode.PEEK, Mode.EXPANDED -> if (frame.glance) GlanceCard(s, p, dims, ui, cb)
                                else if (item != null) Card(item, p, dims, s, ui, cb, sizeSpec)
                                else if (ui.shortcuts) ShortcutsCard(s, p, dims, ui.shortcutTick, cb)
                        } } }
                    }
                }
            },
            {
                AnimatedVisibility(
                    visible = showSat,
                    enter = scaleIn(spring(0.5f, 500f)) + fadeIn(),
                    exit = scaleOut(tween(150)) + fadeOut(tween(150)),
                ) {
                    val sec = lastSecondary
                    Box(
                        Modifier
                            .size(pillH)
                            .onGloballyPositioned { satRect = it.boundsInWindow() }
                            .clip(CircleShape)
                            .background(pal.bg)
                            .a11yButton(sec?.let { describe(it) }) { cb.onSecondaryTap() }
                            .pointerInput(Unit) { detectTapGestures { cb.onSecondaryTap() } },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sec != null) CompactLeft(sec, palette(s, sec, Mode.COMPACT), dims.icon, s)
                    }
                }
                if (!showSat) LaunchedEffect(Unit) { satRect = null }
            },
            {
                AnimatedVisibility(
                    visible = showBubbles,
                    enter = scaleIn(spring(0.55f, 450f), transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)) + fadeIn(),
                    exit = scaleOut(tween(150)) + fadeOut(tween(150)),
                ) {
                    CappedFontScale(PILL_MAX_FONT_SCALE, systemDensity) { UnreadBubbles(
                        ui.unread, s.maxBubbles.coerceAtLeast(1), pillH - 12.dp, cb,
                        Modifier
                            .graphicsLayer {
                                // Se encogen hacia su borde derecho (el lado de la cámara) al guardarse.
                                val k = bubblesIn.value
                                scaleX = 1f - 0.8f * k; scaleY = 1f - 0.8f * k
                                this.alpha = (1f - k * k).coerceIn(0f, 1f)
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                            }
                            .onGloballyPositioned { bubblesRect = it.boundsInWindow() },
                    ) }
                }
            },
            {
                AnimatedVisibility(
                    visible = showGlance,
                    enter = scaleIn(spring(0.55f, 450f), transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)) + fadeIn(),
                    exit = scaleOut(tween(150)) + fadeOut(tween(150)),
                ) {
                    CappedFontScale(PILL_MAX_FONT_SCALE, systemDensity) { GlanceChip(
                        ui, pillH - 12.dp, cb,
                        Modifier
                            .graphicsLayer {
                                val k = bubblesIn.value
                                scaleX = 1f - 0.8f * k; scaleY = 1f - 0.8f * k
                                this.alpha = (1f - k * k).coerceIn(0f, 1f)
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                            }
                            .onGloballyPositioned { glanceRect = it.boundsInWindow() },
                    ) }
                }
                if (!showGlance) LaunchedEffect(Unit) { glanceRect = null }
            },
        ),
        modifier = modifier.fillMaxSize().then(
            if (bar && mode != Mode.HIDDEN && barK.value > 0.001f) Modifier.drawBehind {
                val k = barK.value.coerceIn(0f, 1.04f)
                val r = dims.restD.toPx() / 2
                val margin = s.barMarginDp.dp.toPx()
                val l = (cx - r) + (margin - (cx - r)) * k
                val rgt = (cx + r) + (size.width - margin - (cx + r)) * k
                val h = dims.restD.toPx() + (pillH.toPx() - dims.restD.toPx()) * k.coerceAtMost(1f)
                val camY = (holeTop + s.offsetYDp.dp).toPx()
                drawRoundRect(
                    Color.Black.copy(alpha = alpha), topLeft = Offset(l, camY - h / 2), size = androidx.compose.ui.geometry.Size(rgt - l, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2),
                )
            } else Modifier,
        ).then(
            if (drop && mode != Mode.HIDDEN) Modifier.drawBehind {
                drawLiquidNeck(
                    cx = cx.toFloat(),
                    camCenterY = (holeTop + s.offsetYDp.dp).toPx(),
                    r = (dims.restD / 2).toPx(),
                    dropTop = top.toPx(),
                    breakGap = (breakTop - restTop - dims.restD).toPx(),
                    color = bg.copy(alpha = alpha),
                )
            } else Modifier,
        ),
    ) { (barM, mainM, satM, bubM, glM), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // La barra crece desde la cámara (círculo) hasta los bordes (píldora del alto de la barra de estado).
        val barPl = barM.firstOrNull()?.let { m ->
            val k = barK.value.coerceIn(0f, 1.04f)
            val r = dims.restD.toPx() / 2
            val margin = s.barMarginDp.dp.toPx()
            val l = (cx - r) + (margin - (cx - r)) * k
            val rgt = (cx + r) + (constraints.maxWidth - margin - (cx + r)) * k
            val h = dims.restD.toPx() + (pillH.toPx() - dims.restD.toPx()) * k.coerceAtMost(1f)
            Triple(m.measure(androidx.compose.ui.unit.Constraints.fixed((rgt - l).roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))), l, h)
        }
        val main = mainM.firstOrNull()?.measure(loose)
        val sat = satM.firstOrNull()?.measure(loose)
        val bub = bubM.firstOrNull()?.measure(loose)
        val gl = glM.firstOrNull()?.measure(loose)
        layout(constraints.maxWidth, constraints.maxHeight) {
            barPl?.let { (pl, l, h) ->
                val camY = (geo.holeCenterYDp + s.offsetYDp).dp.toPx()
                pl.place(l.roundToInt(), (camY - h / 2).roundToInt())
            }
            val topPx = top.roundToPx()
            if (main != null) {
                val x = (cx - main.width / 2).coerceIn(0, (constraints.maxWidth - main.width).coerceAtLeast(0))
                main.place(x, topPx)
                // La burbuja secundaria va a un lado de la isla; lo de ese lado se corre para dejarle sitio.
                val satW = if (sat != null && sat.width > 0) sat.width + gapPx else 0
                val satX = if (s.secondaryOnLeft) x - gapPx - (sat?.width ?: 0) else x + main.width + gapPx
                sat?.place(satX, topPx + (pillH.roundToPx() - sat.height) / 2)
                // Burbujas a la izquierda y At a glance a la derecha, centrados con la cámara.
                // Morph: junto a la isla. Gota: siempre junto a la cámara (la píldora cae debajo, ellos no se mueven).
                // k: 0 = en su sitio, 1 = guardados dentro de la cámara (solo en el estilo gota).
                val k = if (drop) bubblesIn.value else 0f
                val camY = (geo.holeCenterYDp + s.offsetYDp).dp.roundToPx()
                val camR = (dims.restD / 2).roundToPx()
                fun placeSide(pl: androidx.compose.ui.layout.Placeable, px: Int, stowX: Int) {
                    val py = camY - pl.height / 2
                    pl.place((px + (stowX - px) * k).roundToInt(), py)
                }
                if (bub != null && bub.width > 0) {
                    val shift = if (!drop && s.secondaryOnLeft) satW else 0
                    val bx = (if (drop) cx - camR else x - shift) - gapPx - bub.width
                    placeSide(bub, bx, cx - bub.width)
                }
                if (gl != null && gl.width > 0) {
                    val shift = if (!drop && !s.secondaryOnLeft) satW else 0
                    // Se descuenta el margen táctil para que el icono visible quede donde estaba.
                    val gx = (if (drop) cx + camR else x + main.width + shift) + gapPx - GLANCE_TOUCH_PAD.roundToPx()
                    placeSide(gl, gx, cx)
                }
            }
        }
    }
}

private data class Frame(val mode: Mode, val item: IslandItem?, val glance: Boolean = false)

private fun Mode.isResting() = this == Mode.REST || this == Mode.HIDDEN

/**
 * Cuello líquido entre la cámara y la gota, tratadas como dos círculos de radio [r]. Mientras se
 * solapan, rellena la "cintura" para que parezcan una sola forma que se estira; al separarse, el
 * cuello se adelgaza y se corta cuando el hueco llega a [breakGap].
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLiquidNeck(
    cx: Float, camCenterY: Float, r: Float, dropTop: Float, breakGap: Float, color: Color,
) {
    val dropCenterY = dropTop + r
    val d = dropCenterY - camCenterY                   // distancia entre centros
    val gap = d - 2 * r                                // hueco entre bordes (negativo = se solapan)
    if (d < r * 0.25f || breakGap <= 0f || gap >= breakGap) return
    // Ancho de la cintura: casi todo el radio cuando se solapan, se cierra hasta 0 en breakGap.
    val waist = if (gap <= 0f) r * (0.92f - 0.35f * (d / (2 * r)))
    else r * 0.57f * (1f - gap / breakGap).let { it * it }
    // Puntos de anclaje en cada círculo (ángulo de ~55° desde el eje vertical).
    val ax = r * 0.82f; val ay = r * 0.57f
    val yA = camCenterY + ay; val yB = dropCenterY - ay
    val mid = (yA + yB) / 2f; val k = (yB - yA) * 0.45f
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(cx - ax, yA)
        cubicTo(cx - ax + r * 0.12f, yA + k * 0.6f, cx - waist, mid - k * 0.5f, cx - waist, mid)
        cubicTo(cx - waist, mid + k * 0.5f, cx - ax + r * 0.12f, yB - k * 0.6f, cx - ax, yB)
        lineTo(cx + ax, yB)
        cubicTo(cx + ax - r * 0.12f, yB - k * 0.6f, cx + waist, mid + k * 0.5f, cx + waist, mid)
        cubicTo(cx + waist, mid - k * 0.5f, cx + ax - r * 0.12f, yA + k * 0.6f, cx + ax, yA)
        close()
    }
    drawPath(path, color)
    // La parte de arriba del cuello nace dentro de la cámara: un círculo detrás la "tapa" igual que el agujero real.
    drawCircle(color, r, androidx.compose.ui.geometry.Offset(cx, camCenterY))
}

private fun Rect.toAndroid() = android.graphics.Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

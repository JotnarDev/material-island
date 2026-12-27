package dev.jotnar.materialisland.overlay

import androidx.compose.ui.geometry.Rect
import dev.jotnar.materialisland.core.IslandState
import dev.jotnar.materialisland.data.IdleAction
import dev.jotnar.materialisland.model.IslandAction
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind

// ── Tipos públicos ─────────────────────────────────────────────────────

/** Posición del agujero de la cámara, en dp relativos a la ventana del overlay. */
data class IslandGeometry(
    val widthDp: Float,
    val holeCenterXDp: Float,
    val holeCenterYDp: Float,
    val holeDiameterDp: Float,
)

/** Forma que toma la isla. */
enum class Mode { HIDDEN, REST, COMPACT, WIDE, PEEK, EXPANDED }

enum class Swipe { UP, DOWN, LEFT, RIGHT }

enum class MediaCmd { PLAY_PAUSE, NEXT, PREV, LIKE }

data class IslandUi(
    val state: IslandState,
    val expanded: Boolean,
    val hidden: Boolean,
    val replyingId: String? = null,
    val copiedId: String? = null,
    /** Mensajes sin leer, el más reciente primero. */
    val unread: List<IslandItem> = emptyList(),
    /** Música en su tercer nivel (carátula grande). */
    val full: Boolean = false,
    /** Tarjeta de accesos abierta desde la cámara en reposo. */
    val shortcuts: Boolean = false,
    val shortcutTick: Int = 0,
    /** Icono de At a glance junto a la cámara (si está activado). */
    val glanceOn: Boolean = false,
    /** Tarjeta de At a glance abierta. */
    val glance: Boolean = false,
    val glanceData: dev.jotnar.materialisland.core.Glance.Data = dev.jotnar.materialisland.core.Glance.Data(),
    /** Vista elegida de At a glance (la que muestra el icono y la que se abre debajo). */
    val glanceView: dev.jotnar.materialisland.data.GlanceView? = null,
    /** Hacia dónde se cambió la última vez (1 = siguiente, -1 = anterior), para la animación. */
    val glanceDir: Int = 1,
    val glanceCount: Int = 0,
    /** TalkBack u otro lector explorando al tacto. */
    val screenReader: Boolean = false,
    /** Actividades en curso y cuál se ve, para los puntos de página de la tarjeta abierta. */
    val pageCount: Int = 0,
    val pageIndex: Int = -1,
)

interface IslandCallbacks {
    fun onTap(item: IslandItem?, mode: Mode) {}
    /** Acciones de TalkBack: lo mismo que los gestos, sin depender de cómo estén configurados. */
    fun onOpen(item: IslandItem) {}
    fun onClose() {}
    fun onNextActivity() {}
    fun onLongPress(item: IslandItem?, mode: Mode) {}
    fun onDoubleTap(item: IslandItem?, mode: Mode) {}
    fun onShortcut(action: IdleAction) {}
    fun onSwipe(item: IslandItem?, mode: Mode, dir: Swipe) {}
    fun onAction(item: IslandItem, action: IslandAction) {}
    fun onReplyStart(item: IslandItem) {}
    fun onReplySend(item: IslandItem, action: IslandAction, text: String) {}
    fun onReplyCancel() {}
    fun onMedia(item: IslandItem, cmd: MediaCmd) {}
    fun onSeek(item: IslandItem, fraction: Float) {}
    /** Intensidad de la linterna (0..1) mientras se desliza de lado sobre su píldora. */
    fun onTorchStrength(fraction: Float) {}
    fun onSecondaryTap() {}
    fun onBounds(rects: List<android.graphics.Rect>) {}
    fun onPressChanged(pressed: Boolean) {}
    fun onBubbleTap(item: IslandItem) {}
    fun onBubbleLongPress(item: IslandItem) {}
    fun onBubbleOverflow() {}
    fun onGlanceTap() {}
    /** Abrir algo desde At a glance (un evento, una videollamada) y cerrar la tarjeta. */
    fun onGlanceOpen(intent: android.content.Intent) {}
    /** Pasar a la vista siguiente (1) o anterior (-1) de At a glance. */
    fun onGlanceSwipe(step: Int) {}
}

fun resolveMode(ui: IslandUi): Mode {
    val p = ui.state.primary
    return when {
        ui.hidden -> Mode.HIDDEN
        ui.glance -> Mode.EXPANDED
        p == null -> if (ui.shortcuts) Mode.EXPANDED else Mode.REST
        p.kind == Kind.NOTIFICATION -> Mode.PEEK
        ui.expanded && p.kind == Kind.CHARGING -> Mode.EXPANDED
        ui.expanded && p.kind == Kind.BLUETOOTH && p.buds != null -> Mode.EXPANDED
        !p.kind.persistent -> Mode.WIDE
        ui.expanded -> Mode.EXPANDED
        else -> Mode.COMPACT
    }
}

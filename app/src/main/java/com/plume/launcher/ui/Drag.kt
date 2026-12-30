package com.plume.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import com.plume.launcher.engine.DragMath
import com.plume.launcher.engine.HomeArrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Glisser-déposer de l'accueil. Un appui long « arme » une app ou un dossier (son
 * menu s'ouvre) ; si le doigt bouge ensuite, l'élément le suit et les autres se
 * poussent. Le suivi se fait à la racine de l'écran : on peut donc partir du
 * tiroir ou d'un dossier, qui se referment pendant le geste.
 */
@Stable
class HomeDrag {
    /** Élément sous le doigt depuis l'appui long, pas encore déplacé. */
    var armed by mutableStateOf<String?>(null)
        private set

    /** Élément qui suit le doigt. */
    var dragging by mutableStateOf<String?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
        private set

    /** Rangement affiché pendant le geste, enregistré quand on lâche. */
    var preview by mutableStateOf<HomeArrange?>(null)
        private set

    /** App ou dossier visé, sur lequel lâcher pour ranger ensemble. */
    var folderTarget by mutableStateOf<String?>(null)
        private set
    var overRemove by mutableStateOf(false)
        private set

    /** Le doigt est sur le dock mais il n'y a plus de place. */
    var dockFull by mutableStateOf(false)
        private set

    /** Candidat au rangement : il devient [folderTarget] si le doigt s'attarde dessus. */
    internal var candidate by mutableStateOf<String?>(null)
        private set

    internal val slots = HashMap<String, LayoutCoordinates>()
    internal var home: LayoutCoordinates? = null
    internal var dock: LayoutCoordinates? = null
    internal var remove: LayoutCoordinates? = null
    internal var homeList: HomeList? = null

    /** Rangement au moment où le geste commence, fourni par l'écran d'accueil. */
    internal var start: () -> HomeArrange? = { null }
    internal var onBegin: (String) -> Unit = {}
    internal var onDrop: (String, HomeArrange, folderTarget: String?, removed: Boolean) -> Unit = { _, _, _, _ -> }
    internal var haptics: HapticFeedback? = null

    fun arm(key: String) {
        haptics?.performHapticFeedback(HapticFeedbackType.LongPress)
        armed = key
    }

    internal fun release() { armed = null }

    internal fun begin(at: Offset) {
        val key = armed ?: return
        val base = start() ?: return
        preview = base
        position = at
        dragging = key
        haptics?.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        onBegin(key)
    }

    internal fun moveTo(at: Offset) {
        position = at
        val key = dragging ?: return
        val current = preview ?: return
        dockFull = false
        overRemove = remove.rect()?.inflate(24f)?.contains(at) == true
        if (overRemove) return aim(null)

        val inDock = dock.rect()?.inflate(16f)?.contains(at) == true
        val list = if (inDock) current.dock else current.home
        // Au-dessus de sa propre place : rien à changer.
        if (key in list && slot(key)?.contains(at) == true) return aim(null)
        val others = list.filter { it != key }
        val slots = others.mapNotNull { k -> slot(k)?.let { DragMath.Slot(k, it.left, it.top, it.right, it.bottom) } }
        // Styles sans cases fixes (orbite, photo) : l'app garde sa place, ou s'ajoute à la fin.
        val target = if (slots.isEmpty() && others.isNotEmpty()) DragMath.Target(list.indexOf(key).takeIf { it >= 0 } ?: others.size)
        else DragMath.target(at.x, at.y, slots, canGroup = !inDock && !HomeArrange.isFolder(key))
        // Une app sortie de l'écran en faisant défiler ne peut pas être visée.
        if (target.group != null && homeList?.place.rect()?.contains(at) != false) return aim(target.group)
        aim(null)
        if (!inDock && home.rect()?.contains(at) != true) return
        val next = if (inDock) current.toDock(key, target.index) else current.toHome(key, target.index)
        if (next == null) { dockFull = !HomeArrange.isFolder(key); return }
        if (next != current) {
            preview = next
            haptics?.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    /** Vise [key] pour un rangement en dossier ; le doigt doit s'y attarder (voir [HomeDragEffects]). */
    private fun aim(key: String?) {
        if (candidate == key) return
        candidate = key
        folderTarget = null
    }

    internal fun confirmCandidate() {
        folderTarget = candidate ?: return
        haptics?.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    }

    internal fun drop() {
        val key = dragging
        val result = preview
        val target = folderTarget
        val removed = overRemove
        cancel()
        if (key != null && result != null) onDrop(key, result, target, removed)
    }

    fun cancel() {
        dragging = null; armed = null; preview = null
        candidate = null; folderTarget = null; overRemove = false; dockFull = false
    }

    private fun slot(key: String): Rect? = slots[key].rect()

    private fun LayoutCoordinates?.rect(): Rect? = this?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }

    /** Vitesse de défilement quand le doigt approche du haut ou du bas de l'accueil (px par image). */
    internal fun edgeSpeed(): Float {
        val r = homeList?.place.rect() ?: home.rect() ?: return 0f
        if (dragging == null || dock.rect()?.contains(position) == true || overRemove) return 0f
        val edge = r.height * 0.12f
        return when {
            position.y < r.top + edge -> -14f * ((r.top + edge - position.y) / edge).coerceIn(0f, 1f)
            position.y > r.bottom - edge -> 14f * ((position.y - r.bottom + edge) / edge).coerceIn(0f, 1f)
            else -> 0f
        }
    }
}

/** Liste qui défile sur l'accueil ; [reversed] : elle part du bas (mode une main). */
class HomeList(val scroll: ScrollState, val reversed: Boolean) {
    /** Sa partie visible, à l'écran. */
    var place: LayoutCoordinates? = null
}

/** Glisser-déposer de l'accueil courant (null hors de l'accueil : questionnaire, réglages…). */
val LocalHomeDrag = staticCompositionLocalOf<HomeDrag?> { null }

/** À poser sur la racine de l'écran : suit le doigt une fois un élément armé. */
fun Modifier.trackHomeDrag(drag: HomeDrag): Modifier = pointerInput(drag) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var origin: Offset? = null
        try {
            while (true) {
                // Passe « Initial » : on voit le doigt avant le défilement et les boutons.
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (drag.armed == null) { if (change.pressed) continue else break }
                change.consume()
                if (!change.pressed) { if (drag.dragging != null) drag.drop(); break }
                val from = origin ?: change.position.also { origin = it }
                if (drag.dragging == null && (change.position - from).getDistance() > slop) drag.begin(change.position)
                if (drag.dragging != null) drag.moveTo(change.position)
            }
        } finally {
            if (drag.dragging != null) drag.cancel() else drag.release()
        }
    }
}

/** Effets qui accompagnent un déplacement : défilement au bord et confirmation du rangement en dossier. */
@Composable
fun HomeDragEffects(drag: HomeDrag) {
    val moving = drag.dragging != null
    LaunchedEffect(drag, moving) {
        while (moving) {
            withFrameNanos { }
            val list = drag.homeList ?: continue
            val speed = drag.edgeSpeed() * if (list.reversed) -1f else 1f
            if (speed != 0f && list.scroll.scrollBy(speed) != 0f) drag.moveTo(drag.position)
        }
    }
    val candidate = drag.candidate
    LaunchedEffect(drag, candidate) {
        if (candidate != null) { delay(350); drag.confirmCandidate() }
    }
}

/**
 * Place d'un élément sur l'accueil ou dans le dock. Pendant le geste, celle de
 * l'élément déplacé reste visible en transparence et la cible d'un dossier grossit.
 */
fun Modifier.homeSlot(key: String): Modifier = composed {
    val drag = LocalHomeDrag.current ?: return@composed this
    // Au changement de style, la nouvelle place est notée avant que l'ancienne ne disparaisse : on n'efface que la sienne.
    val mine = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(drag, key) { onDispose { if (drag.slots[key] === mine[0]) drag.slots.remove(key) } }
    this
        .onGloballyPositioned { mine[0] = it; drag.slots[key] = it }
        .animatePlacement()
        .graphicsLayer {
            if (drag.dragging == key) alpha = 0.25f
            if (drag.folderTarget == key) {
                scaleX = 1.18f; scaleY = 1.18f
                // Une ligne entière grossit depuis son icône : le bord de l'écran ne la coupe pas.
                if (size.width > size.height * 2) transformOrigin = TransformOrigin(0f, 0.5f)
            }
        }
}

/** Fait glisser l'élément vers sa nouvelle place quand la mise en page change. */
fun Modifier.animatePlacement(): Modifier = composed {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(IntOffset.Zero) }
    var anim by remember { mutableStateOf<Animatable<IntOffset, AnimationVector2D>?>(null) }
    this
        .onPlaced { target = it.positionInParent().round() }
        .offset {
            val a = anim ?: Animatable(target, IntOffset.VectorConverter).also { anim = it }
            if (a.targetValue != target) scope.launch { a.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow)) }
            a.value - target
        }
}


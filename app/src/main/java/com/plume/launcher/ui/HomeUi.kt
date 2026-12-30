package com.plume.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.engine.HomeArrange
import com.plume.launcher.model.AppFolder
import com.plume.launcher.model.LauncherDesign
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Panneaux plein écran posés sur l'accueil (un seul à la fois). */
enum class Panel {
    ANALYSIS, GALLERY, STUDIO, CHAT;

    /** Les réglages cachent l'accueil ; les autres panneaux le montrent en miniature au-dessus d'eux. */
    val hidesHome get() = this == ANALYSIS
}

enum class StudioTab(val label: String) {
    THEMES("Thèmes"), LOOK("Look"), ICONS("Icônes"), HOME("Accueil"), WIDGETS("Widgets"), BACKUP("Sauvegarde")
}

/** Tout ce qui peut s'ouvrir par-dessus l'accueil. */
@Stable
class HomeUi(scope: CoroutineScope) {
    val drawer = DrawerState(scope)
    var panel by mutableStateOf<Panel?>(null)

    /** Onglet affiché par le Studio. */
    var studioTab by mutableStateOf(StudioTab.THEMES)

    /** Appui long sur un élément de l'accueil : ouvre ses réglages (branché par HomeScreen). */
    var customize: (StudioTab) -> Unit = {}

    /** Hauteur (px) laissée à la miniature de l'accueil par le panneau ou les outils ouverts. */
    var previewHeight by mutableIntStateOf(0)

    /** Taille de l'accueil à l'écran : 1 = plein écran, moins = en miniature au-dessus d'un panneau. */
    val stage = Animatable(1f)

    /** Outils de la création libre. */
    val editor = EditorState()

    /** Dossier ouvert (son identifiant). */
    var folder by mutableStateOf<String?>(null)

    /** App dont on choisit l'icône. Gardée ici : le tiroir, lui, se referme pendant qu'on cherche une image. */
    var dressing by mutableStateOf<InstalledApp?>(null)

    val anythingOpenButDrawer get() = panel != null || folder != null

    /** Augmente quand tout se referme ; les menus et fenêtres ouverts suivent (voir [CloseWithHome]). */
    var closings by mutableIntStateOf(0)
        private set

    fun closeAll() {
        closings++
        drawer.close()
        panel = null
        folder = null
        editor.sheet = null
    }
}

val LocalHomeUi = staticCompositionLocalOf<HomeUi?> { null }

/** Le bouton Accueil referme aussi ce menu ou cette fenêtre, comme le tiroir et les panneaux. */
@Composable
fun CloseWithHome(close: () -> Unit) {
    val ui = LocalHomeUi.current ?: return
    val latest by rememberUpdatedState(close)
    val before = remember { ui.closings }
    LaunchedEffect(ui.closings) { if (ui.closings != before) latest() }
}

/**
 * Tiroir « toutes les apps » : il suit le doigt entre fermé (0) et ouvert (1),
 * puis termine le mouvement tout seul selon l'élan donné.
 */
@Stable
class DrawerState(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
        private set
    var open by mutableStateOf(false)
        private set

    /** Placer le curseur dans la recherche à l'ouverture. */
    var focusSearch by mutableStateOf(false)
        private set

    /** Hauteur de l'écran en pixels. */
    var height = 2000f

    val visible by derivedStateOf { open || progress > 0.001f }

    /** Ni fermé ni complètement ouvert : le doigt le tient, ou il finit sa course. */
    val between by derivedStateOf { progress > 0f && progress < 1f }

    private var motion: Job? = null

    fun open(search: Boolean = false) { focusSearch = search; settle(true) }

    fun close() { if (visible) settle(false) }

    /** Ferme sans animation, quand l'accueil n'est plus à l'écran. */
    fun closeNow() {
        motion?.cancel()
        open = false
        focusSearch = false
        progress = 0f
    }

    /** Suit le doigt : [dy] négatif = vers le haut. */
    fun drag(dy: Float) {
        motion?.cancel()
        progress = (progress - dy / (height * TRAVEL)).coerceIn(0f, 1f)
    }

    /** Le doigt se lève avec cette vitesse (px/s, négative vers le haut). */
    fun release(velocity: Float) = settle(
        when {
            abs(velocity) > FLING -> velocity < 0
            open -> progress > 0.8f
            else -> progress > 0.25f
        },
        velocity,
    )

    private fun settle(toOpen: Boolean, velocity: Float = 0f) {
        open = toOpen
        if (!toOpen) focusSearch = false
        motion?.cancel()
        motion = scope.launch {
            animate(
                progress, if (toOpen) 1f else 0f, -velocity / (height * TRAVEL),
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 480f, visibilityThreshold = 0.002f),
            ) { v, _ -> progress = v.coerceIn(0f, 1f) }
        }
    }

    private companion object {
        /** Part de l'écran à parcourir du doigt pour ouvrir entièrement le tiroir. */
        const val TRAVEL = 0.6f
        const val FLING = 700f
    }
}

/** Ce qui est posé sur l'accueil : une app ou un dossier. */
sealed interface HomeEntry {
    val key: String

    class App(val app: InstalledApp) : HomeEntry {
        override val key get() = app.id
    }

    class Folder(val folder: AppFolder, val apps: List<InstalledApp>) : HomeEntry {
        override val key get() = HomeArrange.folderKey(folder.id)
    }
}

/** Transforme les clés rangées sur l'accueil en apps et dossiers à afficher. */
fun homeEntries(keys: List<String>, design: LauncherDesign, apps: Map<String, InstalledApp>): List<HomeEntry> = keys.mapNotNull { key ->
    val folderId = HomeArrange.folderId(key)
    if (folderId == null) return@mapNotNull apps[key]?.let { HomeEntry.App(it) }
    val folder = design.folders.firstOrNull { it.id == folderId } ?: return@mapNotNull null
    HomeEntry.Folder(folder, folder.apps.mapNotNull { apps[it] })
}

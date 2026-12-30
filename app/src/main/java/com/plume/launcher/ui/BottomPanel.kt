package com.plume.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Part de l'écran laissée à l'aperçu de l'accueil. */
const val PREVIEW_SHARE = 0.40f

/**
 * Panneau posé en bas de l'écran. L'accueil reste entièrement visible au-dessus, en
 * miniature (voir Stage dans HomeScreen). Pour le fermer : toucher la miniature,
 * tirer l'en-tête vers le bas, ou Retour.
 */
@Composable
fun BottomPanel(
    closeLabel: String,
    close: () -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val ui = LocalHomeUi.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    // Distance dont l'en-tête a été tiré vers le bas.
    val pull = remember { Animatable(0f) }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(PREVIEW_SHARE).onSizeChanged { ui?.previewHeight = it.height }
                .semantics { contentDescription = "Aperçu de l'accueil" }
                .clickable(interactionSource = null, indication = null, onClickLabel = closeLabel, onClick = close),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(1f - PREVIEW_SHARE)
                .graphicsLayer { translationY = pull.value }
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(cs.surface)
                .navigationBarsPadding(),
        ) {
            Column(
                Modifier.fillMaxWidth().draggable(
                    rememberDraggableState { dy -> scope.launch { pull.snapTo((pull.value + dy).coerceAtLeast(0f)) } },
                    Orientation.Vertical,
                    onDragStopped = { velocity -> if (pull.value > 90 * density || velocity > 900 * density) close() else pull.animateTo(0f) },
                ),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(36.dp, 4.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.25f)))
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, content = header)
            }
            content()
        }
    }
}

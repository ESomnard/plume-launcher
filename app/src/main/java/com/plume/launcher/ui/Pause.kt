package com.plume.launcher.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.LauncherDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val PAUSE_SECONDS = 5

/**
 * Courte respiration avant d'ouvrir une app que tu veux moins utiliser : le temps
 * de se demander si on en a vraiment envie. Rien n'est bloqué.
 */
@Composable
fun PauseScreen(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val name = design.labelOf(app)
    var left by remember(app.id) { mutableIntStateOf(PAUSE_SECONDS) }
    var question by remember(app.id) { mutableStateOf("Tu en as vraiment envie maintenant ?") }
    LaunchedEffect(app.id) { while (left > 0) { delay(1000); left-- } }
    LaunchedEffect(app.id) {
        if (!vm.hasUsagePermission) return@LaunchedEffect
        val ms = withContext(Dispatchers.IO) { vm.usageRepo.todayByApp()[app.pkg] ?: 0L }
        question = when {
            ms == 0L -> "Tu ne l'as pas encore ouverte aujourd'hui."
            ms < 60_000 -> "Moins d'une minute passée dessus aujourd'hui."
            else -> "Déjà ${DesignEngine.formatDuration(ms)} passées dessus aujourd'hui."
        }
    }
    val breath by rememberInfiniteTransition(label = "pause").animateFloat(
        0.72f, 1f, infiniteRepeatable(tween(3500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "respiration",
    )
    Column(
        Modifier.fillMaxSize().background(cs.background)
            // L'accueil, derrière, ne reçoit aucun toucher.
            .pointerInput(Unit) { detectTapGestures { } }
            .safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { scaleX = breath; scaleY = breath }
                    .background(Brush.radialGradient(listOf(Color(design.accent).copy(alpha = 0.55f), Color(design.accent).copy(alpha = 0.08f))), CircleShape),
            )
            ShapedIcon(app, design, 72.dp)
        }
        Spacer(Modifier.height(24.dp))
        Text("Respire un instant", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
        Text(question, fontSize = 16.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.weight(1f))
        Button(onClick = close, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Laisser tomber", fontSize = 16.sp) }
        TextButton(onClick = { close(); vm.apps.launch(app) }, enabled = left == 0, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(if (left > 0) "Ouvrir $name dans $left s" else "Ouvrir $name")
        }
    }
}

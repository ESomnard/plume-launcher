package com.plume.launcher.ui

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.DefaultHome
import com.plume.launcher.ui.fx.OnResume

/** Vrai si Plume est le launcher par défaut ; revérifié à chaque retour sur l'accueil. */
@Composable
fun rememberIsDefaultHome(): Boolean {
    val ctx = LocalContext.current
    var yes by remember { mutableStateOf(DefaultHome.isPlume(ctx)) }
    OnResume { yes = DefaultHome.isPlume(ctx) }
    return yes
}

/** Demande à Android de mettre Plume par défaut. */
@Composable
fun rememberAskDefaultHome(vm: LauncherViewModel): () -> Unit {
    val ctx = LocalContext.current
    var askedAt by remember { mutableLongStateOf(0L) }
    val window = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Réponse immédiate : refusée trop souvent, la fenêtre ne s'affiche plus. Il reste les réglages.
        if (SystemClock.elapsedRealtime() - askedAt < 700 && !DefaultHome.isPlume(ctx)) vm.apps.safeStart(DefaultHome.settings())
    }
    return {
        askedAt = SystemClock.elapsedRealtime()
        val request = DefaultHome.request(ctx)
        if (request == null || runCatching { window.launch(request) }.isFailure) vm.apps.safeStart(DefaultHome.settings())
    }
}

/** Rappel discret sur l'accueil tant que Plume n'est pas par défaut ; fermé, il ne revient plus. */
@Composable
fun DefaultHomeBanner(vm: LauncherViewModel) {
    var closed by remember { mutableStateOf(vm.prefs.defaultHomeAsked) }
    if (closed || rememberIsDefaultHome()) return
    val ask = rememberAskDefaultHome(vm)
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(cs.surface.copy(alpha = 0.92f)).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Pour que la touche Accueil ouvre Plume, mets-le par défaut.", fontSize = 13.sp, lineHeight = 17.sp, color = cs.onSurface, modifier = Modifier.weight(1f))
        TextButton(onClick = ask) { Text("Choisir") }
        IconButton(onClick = { vm.prefs.defaultHomeAsked = true; closed = true }) { Icon(PlumeIcons.Close, "Ne plus demander", tint = cs.onSurfaceVariant) }
    }
}

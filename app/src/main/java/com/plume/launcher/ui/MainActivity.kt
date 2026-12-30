package com.plume.launcher.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.plume.launcher.data.AppWidgetHosting
import com.plume.launcher.data.CrashGuard
import com.plume.launcher.engine.DesignEngine
import kotlinx.coroutines.delay

/** À partir de cette largeur, l'écran est celui d'une tablette. */
private const val TABLET_DP = 600

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    private enum class Screen { ONBOARDING, LOADING, HOME }

    /** L'accueil plante en boucle : l'écran de secours le remplace, et [vm] ne doit pas démarrer. */
    private var safe = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        CrashGuard.install(this)
        safe = CrashGuard.looping(this)
        if (safe) {
            setContent { PlumeTheme(null) { SafeScreen { CrashGuard.forget(this); recreate() } } }
            return
        }
        vm.onConfiguration(resources.configuration)
        val tablet = resources.configuration.smallestScreenWidthDp >= TABLET_DP
        setContent {
            LaunchedEffect(vm.custom.rotates) {
                requestedOrientation = if (vm.custom.rotates || tablet) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_NOSENSOR
            }
            val screen = when {
                !vm.onboarded -> Screen.ONBOARDING
                vm.design == null -> Screen.LOADING
                else -> Screen.HOME
            }
            AnimatedContent(
                screen,
                transitionSpec = {
                    // Passage questionnaire → accueil : zoom avant et fondu, comme une ouverture de rideau.
                    if (initialState == Screen.ONBOARDING) (fadeIn(tween(700)) + scaleIn(tween(900), initialScale = 1.25f)) togetherWith
                        (fadeOut(tween(500)) + scaleOut(tween(600), targetScale = 0.85f))
                    // Au démarrage du téléphone, l'accueil s'affiche sans attendre.
                    else EnterTransition.None togetherWith ExitTransition.None
                },
                label = "root",
            ) { s ->
                val night = isSystemInDarkTheme()
                val design = remember(vm.design, night, vm.wallpaperDark) {
                    vm.design?.let { DesignEngine.onPhoneWallpaper(it, night, vm.wallpaperDark) }
                }
                when {
                    s == Screen.ONBOARDING -> Onboarding(vm)
                    s == Screen.LOADING || design == null -> Loading()
                    else -> PlumeTheme(design) { HomeScreen(vm, design) }
                }
            }
        }
    }

    /** Appui sur le bouton Accueil alors que Plume est déjà ouvert. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!safe && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }

    override fun onStart() {
        super.onStart()
        if (safe) return
        vm.appWidgets.start()
        vm.onVisible()
    }

    override fun onResume() {
        super.onResume()
        if (!safe) vm.onResume()
    }

    override fun onStop() {
        super.onStop()
        if (safe) return
        vm.appWidgets.stop()
        vm.onHidden()
    }

    @Deprecated("Résultat de la configuration d'un widget d'appli")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (!safe && requestCode == AppWidgetHosting.REQUEST_CONFIGURE) vm.onConfigureResult(resultCode == RESULT_OK)
    }
}

/** Le rond n'apparaît que si le chargement traîne : il ne clignote pas à chaque démarrage. */
@Composable
private fun Loading() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(600); slow = true }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (slow) CircularProgressIndicator() }
}

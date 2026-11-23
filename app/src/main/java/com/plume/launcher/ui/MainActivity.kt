package com.plume.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    // Met à jour la liste quand une app est installée / désinstallée.
    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = vm.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        androidx.core.content.ContextCompat.registerReceiver(this, packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            val design = vm.design
            // Passage questionnaire → accueil : zoom avant et fondu, comme une ouverture de rideau.
            AnimatedContent(
                targetState = vm.onboarded && design != null,
                transitionSpec = {
                    (fadeIn(tween(700)) + scaleIn(tween(900), initialScale = 1.25f)) togetherWith
                        (fadeOut(tween(500)) + scaleOut(tween(600), targetScale = 0.85f))
                },
                label = "root",
            ) { home ->
                when {
                    !vm.onboarded -> Onboarding(vm)
                    !home || design == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else -> PlumeTheme(design) { HomeScreen(vm, design) }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.appWidgets.start()
    }

    override fun onStop() {
        super.onStop()
        vm.appWidgets.stop()
    }

    @Deprecated("Résultat de la configuration d'un widget d'appli")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == com.plume.launcher.data.AppWidgetHosting.REQUEST_CONFIGURE) {
            vm.onConfigureResult(resultCode == RESULT_OK)
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }
}

package com.plume.launcher.ui

import android.app.ActivityOptions
import android.graphics.Rect
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import com.plume.launcher.data.LaunchOrigin
import kotlin.math.roundToInt

/** Retient où se trouve une icône : l'app touchée s'ouvre en grandissant à partir d'elle. */
class LaunchSpot(private val view: View) {
    internal var place: LayoutCoordinates? = null

    /** null si l'icône n'est plus à l'écran : l'app s'ouvre alors avec l'animation d'Android. */
    fun origin(): LaunchOrigin? {
        val box = place?.takeIf { it.isAttached }?.boundsInRoot() ?: return null
        val r = Rect(box.left.roundToInt(), box.top.roundToInt(), box.right.roundToInt(), box.bottom.roundToInt())
        if (r.isEmpty) return null
        val animation = ActivityOptions.makeClipRevealAnimation(view, r.left, r.top, r.width(), r.height()).toBundle()
        val corner = IntArray(2).also(view::getLocationOnScreen)
        return LaunchOrigin(r.apply { offset(corner[0], corner[1]) }, animation)
    }
}

@Composable
fun rememberLaunchSpot(): LaunchSpot {
    val view = LocalView.current
    return remember(view) { LaunchSpot(view) }
}

fun Modifier.launchSpot(spot: LaunchSpot) = onGloballyPositioned { spot.place = it }

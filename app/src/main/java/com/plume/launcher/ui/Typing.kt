package com.plume.launcher.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// Écrire directement sur l'accueil : note rapide, recherche web.

/** Bords sûrs de l'écran (barres du système, encoche), sans compter le clavier. */
internal val WindowInsets.Companion.screenEdges: WindowInsets
    @Composable get() = safeDrawing.exclude(ime)

/** Vrai quand le clavier est ouvert ; ne prévient qu'au moment où il s'ouvre ou se ferme. */
@Composable
internal fun rememberKeyboardOpen(): State<Boolean> {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    return remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
}

/**
 * Marges de l'accueil. Il ne se pousse au-dessus du clavier que si l'on écrit dans l'un de ses champs, jamais
 * derrière un panneau ou une fenêtre. Ouvrir un panneau ou appuyer sur Accueil retire le curseur.
 */
@Composable
internal fun Modifier.homeInsets(vm: LauncherViewModel, ui: HomeUi, edges: WindowInsets): Modifier {
    var typing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(ui.anythingOpenButDrawer || ui.drawer.visible, vm.homePresses) { if (typing) focus.clearFocus() }
    return onFocusChanged { typing = it.hasFocus }.windowInsetsPadding(if (typing) edges.union(WindowInsets.ime) else edges)
}

/**
 * Quand on a fini d'écrire (clavier refermé, panneau ouvert), le curseur s'en va et la zone qui défile revient
 * où elle était. Après un appui sur Accueil, elle revient à son point de départ.
 */
@Composable
internal fun Modifier.backAfterTyping(vm: LauncherViewModel, scroll: ScrollState): Modifier {
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val before = remember(scroll) { BeforeTyping() }
    LaunchedEffect(before, density) {
        snapshotFlow { ime.getBottom(density) > 0 }.collect { open ->
            if (open) before.wrote = before.focused else if (before.wrote) focus.clearFocus()
        }
    }
    return onFocusChanged {
        if (it.hasFocus && !before.focused) {
            before.position = scroll.value
            before.homePresses = vm.homePresses
        } else if (!it.hasFocus && before.wrote) {
            before.wrote = false
            scope.launch {
                // D'abord, la zone retrouve sa hauteur sans clavier : le trajet se calcule sur la bonne taille.
                repeat(2) { withFrameNanos { } }
                scroll.animateScrollTo(if (vm.homePresses == before.homePresses) before.position else 0)
            }
        }
        before.focused = it.hasFocus
    }
}

/** Où en était l'accueil avant d'écrire. [wrote] : le clavier s'est vraiment ouvert. */
private class BeforeTyping {
    var focused = false
    var wrote = false
    var position = 0
    var homePresses = 0
}

/**
 * Champ de texte d'un widget. La ligne où l'on écrit reste visible pendant que le clavier monte, loin des bords
 * estompés de l'accueil. Demander le focus par [focus] (en touchant la carte) met le curseur à la fin.
 */
@Composable
internal fun HomeTextField(
    text: String, onChange: (String) -> Unit, hint: String, focus: FocusRequester, modifier: Modifier = Modifier,
    fontSize: TextUnit = 15.sp, onSearch: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val place = remember { BringIntoViewRequester() }
    var typed by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // Texte changé d'ailleurs (vidé après une recherche) : le curseur repart à la fin.
    val value = if (typed.text == text) typed else TextFieldValue(text, TextRange(text.length))
    var lines by remember { mutableStateOf<TextLayoutResult?>(null) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(typing, density) {
        if (typing) snapshotFlow { Triple(lines, typed.selection.end, ime.getBottom(density)) }.collectLatest { (lines, cursor, _) ->
            if (lines == null) return@collectLatest
            val line = lines.getCursorRect(cursor.coerceIn(0, lines.layoutInput.text.length))
            place.bringIntoView(with(density) { Rect(0f, line.top - 60.dp.toPx(), lines.size.width.toFloat(), line.bottom + 44.dp.toPx()) })
        }
    }
    BasicTextField(
        value, { typed = it; if (it.text != text) onChange(it.text) },
        modifier.fillMaxWidth().focusRequester(focus).bringIntoViewRequester(place).onFocusChanged { typing = it.isFocused },
        singleLine = onSearch != null,
        textStyle = TextStyle(color = cs.onSurface, fontSize = fontSize),
        cursorBrush = SolidColor(cs.primary),
        keyboardOptions = if (onSearch != null) KeyboardOptions(imeAction = ImeAction.Search) else KeyboardOptions.Default,
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        onTextLayout = { lines = it },
        // Dans le champ, l'invite est aussi lue par TalkBack.
        decorationBox = { field -> Box { if (value.text.isEmpty()) Text(hint, color = cs.onSurfaceVariant, fontSize = fontSize); field() } },
    )
}

package com.plume.launcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.Contact
import com.plume.launcher.data.Contacts
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.engine.AppSearch
import com.plume.launcher.engine.Calculator
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.engine.SystemPage
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.ui.fx.rememberTick
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Tiroir « toutes les apps ». En mode une main, la recherche, les catégories et les
 * suggestions sont en bas, et le meilleur résultat se place juste au-dessus du pouce.
 */
@Composable
fun AppDrawer(vm: LauncherViewModel, design: LauncherDesign, state: DrawerState, openPanel: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val searchFocus = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    val bottom = design.oneHanded
    val prefs = vm.custom.drawer
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<AppCategory?>(null) }
    val searching = query.isNotBlank()

    // Apps triées par le nom affiché, prêtes à être cherchées.
    val apps = remember(vm.installed, design.hidden, design.labels) {
        vm.installed.filter { it.id !in design.hidden }.map { AppSearch.normalize(design.labelOf(it)) to it }.sortedBy { it.first }.map { it.second }
    }
    val index = remember(apps) {
        AppSearch.Index(apps.map { AppSearch.Item(it.id, listOf(design.labelOf(it), it.entry.label).distinct(), it.entry.category.label) })
    }
    val rank = remember(design.ranking) { design.ranking.withIndex().associate { it.value to it.index } }
    val shown = remember(apps, query, category) {
        val base = if (searching) index.search(query, rank).mapNotNull { vm.byPackage[it] } else apps
        if (category == null) base else base.filter { it.entry.category == category }
    }
    val extras = if (searching) rememberExtras(query, vm) else emptyList()

    fun launch(app: InstalledApp) = vm.launch(app)
    fun openFirst() {
        shown.firstOrNull()?.let { launch(it); return }
        extras.firstOrNull()?.run?.invoke()
    }

    // Tiroir refermé : la prochaine ouverture repart de zéro.
    LaunchedEffect(state.visible) {
        if (!state.visible) { query = ""; category = null; grid.scrollToItem(0) }
    }
    LaunchedEffect(state.open) {
        if (state.open && (state.focusSearch || prefs.keyboard)) runCatching { searchFocus.requestFocus() }
        if (!state.open) focus.clearFocus()
    }
    LaunchedEffect(query, category) { grid.scrollToItem(0) }

    val pull = remember(state) { DrawerPull(state) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(cs.background.copy(alpha = 0.90f), cs.background.copy(alpha = 0.78f))))
            .draggable(rememberDraggableState { state.drag(it) }, Orientation.Vertical, onDragStopped = { state.release(it) })
            .nestedScroll(pull)
            .safeDrawingPadding()
            .padding(horizontal = 12.dp),
    ) {
        // Poignée : montre qu'on peut tirer le tiroir vers le bas.
        Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp).size(36.dp, 4.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.25f)))

        val search = @Composable {
            SearchField(
                query, { query = it }, "Rechercher parmi ${apps.size} apps", design,
                Modifier.focusRequester(searchFocus), openPanel, ::openFirst,
            )
        }
        val categories = @Composable {
            // Pendant une recherche, la place sert aux résultats (sauf si une catégorie filtre encore).
            if (!searching || category != null) Categories(design.drawerCategories, category) { category = it }
        }
        val suggestions = @Composable {
            if (prefs.suggestions && !searching && category == null) DrawerSuggestions(vm, design)
        }

        if (!bottom) { search(); categories(); suggestions() }
        Box(Modifier.weight(1f)) {
            // Place réservée à l'index A–Z, du côté du pouce.
            val side = if (!searching && apps.size > 25) 26.dp else 0.dp
            val padding = if (design.leftHanded) PaddingValues(start = side) else PaddingValues(end = side)
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (prefs.asList) 1 else design.columns),
                state = grid,
                reverseLayout = bottom && searching,
                contentPadding = padding,
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(shown, key = { _, a -> a.id }) { i, app ->
                    Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null).padding(vertical = if (prefs.asList) 2.dp else 8.dp), contentAlignment = Alignment.Center) {
                        if (prefs.asList) AppRow(app, vm, design, highlighted = searching && i == 0)
                        else AppIcon(app, vm, design, showLabel = true, entrance = false)
                    }
                }
                // Deux contacts peuvent porter le même nom : la place fait partie de la clé.
                itemsIndexed(extras, key = { i, e -> "$i ${e.title}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { _, e -> ExtraRow(e) }
            }
            if (side > 0.dp) LetterIndex(apps, design, Modifier.align(if (design.leftHanded) Alignment.CenterStart else Alignment.CenterEnd)) { i ->
                category = null
                grid.requestScrollToItem(i)
            }
        }
        if (bottom) { suggestions(); categories(); search() }
    }
}

/** Le tiroir se referme en tirant la liste vers le bas une fois arrivé en haut. */
private class DrawerPull(private val state: DrawerState) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // Tiroir tenu à moitié ouvert : le doigt le déplace avant de faire défiler la liste.
        if (source != NestedScrollSource.UserInput || !state.between || available.y == 0f) return Offset.Zero
        state.drag(available.y)
        return Offset(0f, available.y)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        state.drag(available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!state.between) return Velocity.Zero
        state.release(available.y)
        return available
    }
}

@Composable
private fun SearchField(
    query: String, onChange: (String) -> Unit, hint: String, design: LauncherDesign,
    modifier: Modifier, openPanel: () -> Unit, onGo: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(PlumeIcons.Search, null) },
        trailingIcon = {
            if (query.isEmpty()) IconButton(onClick = openPanel) { Icon(PlumeIcons.Settings, "Réglages de Plume") }
            else IconButton(onClick = { onChange("") }) { Icon(PlumeIcons.Close, "Effacer la recherche") }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(design.cornerRadius.dp.coerceAtLeast(12.dp)),
    )
}

@Composable
private fun Categories(all: List<AppCategory>, selected: AppCategory?, select: (AppCategory?) -> Unit) {
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { FilterChip(selected = selected == null, onClick = { select(null) }, label = { Text("Toutes") }) }
        items(all) { c -> FilterChip(selected = selected == c, onClick = { select(if (selected == c) null else c) }, label = { Text(c.label) }) }
    }
}

/** Les apps que tu ouvres d'habitude à cette heure-ci. */
@Composable
private fun DrawerSuggestions(vm: LauncherViewModel, design: LauncherDesign) {
    val hour = Calendar.getInstance().apply { timeInMillis = rememberTick(60_000) }.get(Calendar.HOUR_OF_DAY)
    val map = vm.byPackage
    val list = remember(hour, vm.usage, design.ranking, map) {
        DesignEngine.suggestionsFor(hour, vm.usage, design.ranking, design.columns.coerceAtMost(5)).mapNotNull { map[it] }
    }
    if (list.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        // Largeur partagée : même de grandes icônes tiennent toutes sur la ligne.
        list.forEach { app -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppIcon(app, vm, design, showLabel = false, entrance = false) } }
    }
}

/** Une app en ligne : icône et nom, plus facile à viser et à lire. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, highlighted: Boolean) {
    val cs = MaterialTheme.colorScheme
    val drag = LocalHomeDrag.current
    val spot = rememberLaunchSpot()
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) cs.primary.copy(alpha = 0.16f) else Color.Transparent)
            .combinedClickable(onLongClickLabel = "Options", onClick = { vm.launch(app, spot.origin()) }, onLongClick = { menu = true; drag?.arm(app.id) })
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShapedIcon(app, design, (40 * design.iconScale).dp, Modifier.launchSpot(spot))
        Spacer(Modifier.width(16.dp))
        Text(design.labelOf(app), color = cs.onSurface, fontFamily = LocalPlumeFont.current, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AppMenu(app, vm, design, menu) { menu = false }
    }
}

// ------------------------------------------------------------------------------- Index A–Z

/**
 * Bande de lettres : glisser dessus fait défiler jusqu'à la lettre. La lettre
 * visée s'affiche en grand à côté du doigt.
 */
@Composable
private fun LetterIndex(apps: List<InstalledApp>, design: LauncherDesign, modifier: Modifier, scrollTo: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val letters = remember(apps) {
        apps.withIndex().groupBy { AppSearch.indexLetter(design.labelOf(it.value)) }.map { (c, list) -> c to list.first().index }
    }
    val jump by rememberUpdatedState(scrollTo)
    var active by remember { mutableIntStateOf(-1) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    val row = 17.dp
    Box(
        modifier.width(26.dp).height(row * letters.size)
            // Le bord de l'écran sert aussi au geste « retour » : ici, le doigt choisit une lettre.
            .systemGestureExclusion()
            .pointerInput(letters) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    while (change.pressed) {
                        val i = (change.position.y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                        fingerY = change.position.y.coerceIn(0f, size.height.toFloat())
                        if (i != active) {
                            active = i
                            jump(letters[i].second)
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        }
                        change.consume()
                        change = awaitPointerEvent().changes.firstOrNull { it.id == change.id } ?: break
                    }
                    active = -1
                }
            }
            // TalkBack a déjà la liste complète et la recherche : cette bande l'encombrerait.
            .clearAndSetSemantics { },
    ) {
        Column(Modifier.fillMaxSize()) {
            letters.forEachIndexed { i, (c, _) ->
                // Hauteur partagée également : sur un petit écran, les lettres se serrent sans être coupées.
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        c.toString(), fontSize = 11.sp, lineHeight = 12.sp, textAlign = TextAlign.Center,
                        fontWeight = if (i == active) FontWeight.Bold else FontWeight.Medium,
                        color = if (i == active) cs.primary else cs.onSurface.copy(alpha = 0.6f),
                    )
                }
            }
        }
        if (active >= 0) Bubble(letters[active].first, design.leftHanded) { fingerY }
    }
}

@Composable
private fun BoxScope.Bubble(letter: Char, onLeft: Boolean, y: () -> Float) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.align(if (onLeft) Alignment.TopStart else Alignment.TopEnd)
            .offset { IntOffset((if (onLeft) 56 else -56).dp.roundToPx(), (y() - 32.dp.toPx()).toInt()) }
            .size(64.dp).clip(CircleShape).background(cs.primary),
        contentAlignment = Alignment.Center,
    ) { Text(letter.toString(), color = cs.onPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
}

// ------------------------------------------------------------------------------- Résultats en plus

/** Résultat qui n'est pas une app : calcul (sans icône), page de réglages, recherche sur le web… */
private class Extra(val icon: ImageVector?, val title: String, val detail: String, val run: () -> Unit)

@Composable
private fun rememberExtras(query: String, vm: LauncherViewModel): List<Extra> {
    val ctx = LocalContext.current
    val wanted = vm.custom.drawer.contacts
    val contacts by produceState(emptyList<Contact>(), query, wanted) {
        // On attend la fin de la frappe : chaque lettre relancerait une recherche.
        if (wanted) { delay(150); value = withContext(Dispatchers.IO) { Contacts.search(ctx, query.trim()) } }
    }
    return remember(query, contacts) {
        val q = query.trim()
        buildList {
            Calculator.evaluate(q)?.let { r ->
                add(Extra(null, r, "Toucher pour copier") {
                    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Résultat", r.replace("\u202F", "")))
                    Toast.makeText(ctx, "Résultat copié", Toast.LENGTH_SHORT).show()
                })
            }
            contacts.forEach { c -> add(Extra(PlumeIcons.Person, c.name, "Contact") { vm.apps.safeStart(Intent(Intent.ACTION_VIEW, c.uri)) }) }
            SystemPage.search(q).forEach { page ->
                add(Extra(PlumeIcons.Settings, page.label, "Réglages du téléphone") { vm.apps.safeStart(Intent(page.action)) })
            }
            add(Extra(PlumeIcons.Search, "Chercher « $q » sur le web", "Navigateur") {
                vm.apps.searchWeb(q)
            })
            add(Extra(PlumeIcons.Add, "Chercher « $q » sur le Play Store", "Trouver une app") {
                if (!vm.apps.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q))))) {
                    vm.apps.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?c=apps&q=" + Uri.encode(q))))
                }
            })
        }
    }
}

@Composable
private fun ExtraRow(e: Extra) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(cs.onSurface.copy(alpha = 0.06f))
            .clickable(onClick = e.run).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (e.icon != null) Icon(e.icon, null, tint = cs.primary) else Text("=", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.primary)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(e.title, color = cs.onSurface, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.detail, color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

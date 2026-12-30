package com.plume.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.ColorUtils
import com.plume.launcher.engine.FreeCanvasOps
import com.plume.launcher.engine.WidgetMath
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import kotlin.math.abs

/** Ce que l'éditeur de la création libre montre au-dessus de sa barre d'outils. */
enum class EditorSheet { ADD, WIDGETS, APP_WIDGETS, PROPERTIES, MORE }

@Stable
class EditorState {
    var sheet by mutableStateOf<EditorSheet?>(null)

    /** Un élément est tenu par le doigt : les repères d'alignement s'affichent. */
    var holding by mutableStateOf(false)
}

/** La poignée est posée un peu en dehors de l'élément, pour ne pas gêner le déplacement des petits. */
private val HANDLE_GAP = 14.dp
private val HANDLE_TOUCH = 26.dp

/** Réglages ouverts : l'écran est trop petit pour la poignée, les curseurs la remplacent. */
private fun HomeUi.showsHandle() = stage.value > 0.45f

private val FREE_SWATCHES = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF9E9EA8, 0xFFFF5C5C, 0xFFFF9F43, 0xFFFFD93D, 0xFF6BCB77,
    0xFF2EC4B6, 0xFF4D96FF, 0xFF7B5CFF, 0xFFC77DFF, 0xFFFF5CAA, 0xFF39FF14, 0xFFD71921,
).map { it.toInt() }

// ------------------------------------------------------------------------------- Sur la création

/**
 * Calque posé sur la création : il capte tous les gestes et dessine la grille, les repères et
 * la poignée. Comme il ne bouge pas, les déplacements sont mesurés exactement.
 * Un doigt déplace ; la poignée agrandit et tourne à une seule main ; deux doigts font tout à la fois.
 */
@Composable
fun EditorLayer(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi) {
    val editor = ui.editor
    val haptics = LocalHapticFeedback.current
    val accent = Color(design.accent)
    val cs = MaterialTheme.colorScheme
    val icon = rememberVectorPainter(PlumeIcons.Resize)
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false).position
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                // L'écran est affiché en plus petit : les distances du doigt sont agrandies d'autant.
                val k = 1f / ui.stage.value
                val grabbed = vm.canvas.find(vm.selected)?.takeIf { ui.showsHandle() }?.takeIf { e ->
                    val (x, y) = FreeCanvasOps.handle(e, w, h, HANDLE_GAP.toPx() * k)
                    (down - Offset(x, y)).getDistance() <= HANDLE_TOUCH.toPx() * k
                }
                val id = grabbed?.id ?: FreeCanvasOps.hitTest(vm.canvas, down.x, down.y, w, h, 6.dp.toPx() * k)
                vm.selected = id
                // Les réglages suivent l'élément choisi ; les autres feuilles se referment.
                if (id == null || editor.sheet != EditorSheet.PROPERTIES) editor.sheet = null
                var raw = vm.canvas.find(id) ?: return@awaitEachGesture
                var moved = false
                var waiting = Offset.Zero
                do {
                    val event = awaitPointerEvent()
                    var pan = event.calculatePan()
                    var zoom = event.calculateZoom()
                    var turn = event.calculateRotation()
                    if (grabbed != null && event.changes.size == 1) {
                        val c = event.changes[0]
                        val pull = FreeCanvasOps.pull(raw, c.previousPosition.x, c.previousPosition.y, c.position.x, c.position.y, w, h)
                        zoom = pull.first
                        turn = pull.second
                        waiting += pan
                        pan = Offset.Zero
                    } else waiting += pan
                    if (!moved) {
                        // Un simple toucher choisit l'élément sans le bouger.
                        if (waiting.getDistance() < viewConfiguration.touchSlop * k && event.changes.size == 1) continue
                        moved = true
                        editor.holding = true
                        vm.snapshot()
                        if (grabbed == null) pan = waiting
                    }
                    raw = FreeCanvasOps.transform(raw, pan.x, pan.y, zoom, turn, w, h, screenSpace = true)
                    val before = vm.canvas.find(id)
                    val shown = if (vm.snapGrid) FreeCanvasOps.snapElement(raw, h / w, position = grabbed == null) else raw
                    if (before != null && (centered(shown.x, before.x) || centered(shown.y, before.y))) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.editCanvas(record = false, persist = false) { FreeCanvasOps.update(it, raw.id) { shown } }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                editor.holding = false
                if (moved) vm.saveCanvas()
            }
        },
    ) {
        if (vm.snapGrid) {
            // Grille d'aimantation, centrée : une ligne sur deux.
            val step = size.width * FreeCanvasOps.GRID * 2
            val line = cs.onSurface.copy(alpha = 0.08f)
            var x = size.width / 2 % step
            while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height)); x += step }
            var y = size.height / 2 % step
            while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y)); y += step }
        }
        val e = vm.canvas.find(vm.selected) ?: return@Canvas
        val k = 1f / ui.stage.value
        if (editor.holding) {
            if (abs(e.x - 0.5f) < 0.001f) drawLine(accent, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.5.dp.toPx() * k)
            if (abs(e.y - 0.5f) < 0.001f) drawLine(accent, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx() * k)
        }
        if (!ui.showsHandle()) return@Canvas
        val (hx, hy) = FreeCanvasOps.handle(e, size.width, size.height, HANDLE_GAP.toPx() * k)
        val r = 13.dp.toPx() * k
        drawCircle(cs.onSurface, r, Offset(hx, hy))
        translate(hx - r * 0.65f, hy - r * 0.65f) {
            with(icon) { draw(Size(r * 1.3f, r * 1.3f), colorFilter = ColorFilter.tint(cs.surface)) }
        }
    }
}

/** L'élément vient de se caler pile au milieu. */
private fun centered(now: Float, before: Float) = abs(now - 0.5f) < 0.001f && abs(before - 0.5f) >= 0.001f

// ------------------------------------------------------------------------------- Outils

/**
 * Outils de la création libre, tout en bas sous le pouce. L'écran reste entièrement visible
 * au-dessus, en miniature (voir Stage) : les outils ne cachent jamais ce qu'on modifie.
 */
@Composable
fun FreeEditor(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi, screen: IntSize) {
    val editor = ui.editor
    val e = vm.canvas.find(vm.selected)
    val cs = MaterialTheme.colorScheme
    var pickingApps by remember { mutableStateOf(false) }
    val images = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.addImage(it) } }
    fun toggle(s: EditorSheet) { editor.sheet = if (editor.sheet == s) null else s }

    fun add(kind: ElementKind?) {
        editor.sheet = null
        when (kind) {
            ElementKind.APP -> pickingApps = true
            ElementKind.WIDGET -> editor.sheet = EditorSheet.WIDGETS
            ElementKind.APPWIDGET -> editor.sheet = EditorSheet.APP_WIDGETS
            ElementKind.IMAGE -> images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            else -> {
                vm.placeElement(newElement(kind, design, vm.ink))
                if (kind == ElementKind.TEXT) editor.sheet = EditorSheet.PROPERTIES
            }
        }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .onGloballyPositioned { if (screen.height > 0) ui.previewHeight = it.positionInRoot().y.toInt() }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(cs.surface).navigationBarsPadding(),
        ) {
            when (editor.sheet) {
                EditorSheet.ADD -> Sheet("Ajouter", editor) { AddGrid(::add) }
                EditorSheet.WIDGETS -> Sheet("Quel widget ?", editor) {
                    Pairs(WidgetType.entries) { w ->
                        Tile(w.label) { vm.placeElement(FreeElement(FreeCanvasOps.newId(), ElementKind.WIDGET, 0.5f, 0.5f, 0.9f, 0.3f, widget = w)); editor.sheet = null }
                    }
                }
                EditorSheet.APP_WIDGETS -> AppWidgetPicker(vm, onAdded = { vm.addAppWidgetToCanvas(it) }, Modifier.atMost(0.6f), close = { editor.sheet = null })
                EditorSheet.PROPERTIES -> if (e != null) Sheet("${e.kind.emoji}  ${e.kind.label}", editor) { Properties(vm, design, e) }
                EditorSheet.MORE -> Sheet("Options", editor) { More(vm, editor) }
                null -> if (!vm.canUndo) Text(
                    if (e == null) "Touche un élément pour le choisir, glisse pour le déplacer." else "Tire la poignée ronde pour l'agrandir et le tourner.",
                    color = cs.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
                )
            }
            val tools = listOf(
                Tool(PlumeIcons.Check, "Fini", cs.primary) { editor.sheet = null; vm.editMode(false) },
                Tool(PlumeIcons.Undo, "Annuler", cs.onSurface, enabled = vm.canUndo) { vm.undo() },
            ) + if (e == null) listOf(
                Tool(PlumeIcons.Add, "Ajouter", cs.primary, on = editor.sheet == EditorSheet.ADD) { toggle(EditorSheet.ADD) },
                Tool(PlumeIcons.Palette, "Studio", cs.onSurface) { ui.panel = Panel.STUDIO },
                Tool(PlumeIcons.More, "Options", cs.onSurface, on = editor.sheet == EditorSheet.MORE) { toggle(EditorSheet.MORE) },
            ) else listOf(
                Tool(PlumeIcons.Tune, "Réglages", cs.primary, on = editor.sheet == EditorSheet.PROPERTIES) { toggle(EditorSheet.PROPERTIES) },
                // Android n'affiche un même widget d'appli qu'à un seul endroit.
                Tool(PlumeIcons.Copy, "Dupliquer", cs.onSurface, enabled = e.kind != ElementKind.APPWIDGET) { vm.duplicateSelected() },
                Tool(PlumeIcons.Delete, "Supprimer", cs.error) { vm.deleteSelected(); editor.sheet = null },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                // Le plus utile du côté du pouce.
                (if (design.leftHanded) tools else tools.reversed()).forEach { ToolButton(it) }
            }
        }
    }
    if (pickingApps) AppPickDialog("Quelles apps ?", vm, design, onDismiss = { pickingApps = false }) { vm.placeApps(it); pickingApps = false }
}

private fun newElement(kind: ElementKind?, design: LauncherDesign, ink: Int): FreeElement {
    val id = FreeCanvasOps.newId()
    return when (kind) {
        ElementKind.CLOCK -> FreeElement(id, kind, 0.5f, 0.3f, 0.8f, 0.24f, color = design.accent)
        ElementKind.DATE -> FreeElement(id, kind, 0.5f, 0.4f, 0.7f, 0.08f, color = ink)
        ElementKind.SHAPE -> FreeElement(id, kind, 0.5f, 0.5f, 0.6f, 0.4f, color = design.accent, color2 = design.palette.getOrNull(1), alpha = 0.6f, corner = 0.15f)
        ElementKind.CIRCLE -> FreeElement(id, kind, 0.5f, 0.5f, 0.4f, 0.4f, color = design.accent, alpha = 0.7f)
        // Un emoji est un texte tout prêt.
        null -> FreeElement(id, ElementKind.TEXT, 0.5f, 0.5f, 0.3f, 0.3f, text = "✨")
        else -> FreeElement(id, ElementKind.TEXT, 0.5f, 0.5f, 0.7f, 0.12f, color = ink, bold = true)
    }
}

/** Au plus [share] de la hauteur disponible. */
private fun Modifier.atMost(share: Float) = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = (c.maxHeight * share).toInt()))
    layout(p.width, p.height) { p.place(0, 0) }
}

@Composable
private fun Sheet(title: String, editor: EditorState, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().atMost(0.47f)) {
    Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        IconButton(onClick = { editor.sheet = null }) { Icon(PlumeIcons.Close, "Fermer", tint = MaterialTheme.colorScheme.onSurface) }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 8.dp)) { content() }
}

private class Tool(
    val icon: ImageVector, val label: String, val tint: Color, val enabled: Boolean = true, val on: Boolean = false, val onClick: () -> Unit,
)

@Composable
private fun RowScope.ToolButton(t: Tool) = Column(
    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (t.on) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else Color.Transparent)
        .clickable(enabled = t.enabled, role = Role.Button, onClick = t.onClick).alpha(if (t.enabled) 1f else 0.35f).padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Icon(t.icon, null, Modifier.size(24.dp), tint = t.tint)
    Text(t.label, color = t.tint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun AddGrid(add: (ElementKind?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val cs = MaterialTheme.colorScheme
    // Le dernier (null) est l'emoji.
    (ElementKind.entries + null).chunked(5).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { k ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(cs.onSurface.copy(alpha = 0.07f))
                        .clickable(role = Role.Button) { add(k) }.padding(vertical = 10.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(k?.emoji ?: "😀", fontSize = 24.sp)
                    Text(k?.label ?: "Emoji", color = cs.onSurface, fontSize = 11.sp, lineHeight = 13.sp, minLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Grille de deux colonnes. */
@Composable
private fun <T> Pairs(items: List<T>, cell: @Composable RowScope.(T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { cell(it) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun RowScope.Tile(label: String, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) = Text(
    label, color = color, fontSize = 14.sp, textAlign = TextAlign.Center,
    modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 14.dp),
)

@Composable
private fun More(vm: LauncherViewModel, editor: EditorState) {
    Toggle("Aimanter à la grille", vm.snapGrid) { vm.snapGrid = it }
    Spacer(Modifier.height(8.dp))
    Pairs(listOf("Repartir de mon accueil", "Tout effacer")) { label ->
        Tile(label) { editor.sheet = null; if (label == "Tout effacer") vm.clearCanvas() else vm.restartFromDesign() }
    }
    Spacer(Modifier.height(8.dp))
    Row {
        Tile("Quitter la création libre", MaterialTheme.colorScheme.error) { editor.sheet = null; vm.editMode(false); vm.customize { it.copy(layout = null) } }
    }
}

// ------------------------------------------------------------------------------- Réglages d'un élément

@Composable
private fun Properties(vm: LauncherViewModel, design: LauncherDesign, e: FreeElement) {
    fun edit(change: (FreeElement) -> FreeElement) = vm.editCanvas { FreeCanvasOps.update(it, e.id, change) }
    fun live(change: (FreeElement) -> FreeElement) = vm.editCanvas(record = false, persist = false) { FreeCanvasOps.update(it, e.id, change) }

    @Composable
    fun EditSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (FreeElement, Float) -> FreeElement) {
        // Tout un glissement compte pour une seule étape d'« Annuler ».
        var sliding by remember(e.id) { mutableStateOf(false) }
        Label(label)
        Slider(
            value.coerceIn(range), { v -> if (!sliding) { sliding = true; vm.snapshot() }; live { change(it, v) } }, valueRange = range,
            onValueChangeFinished = { sliding = false; vm.saveCanvas() },
        )
    }

    if (e.kind == ElementKind.TEXT) {
        var typing by remember(e.id) { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        // Un nouveau texte se tape tout de suite.
        LaunchedEffect(e.id) { if (e.text.isEmpty()) focus.requestFocus() }
        OutlinedTextField(
            e.text, { t -> if (!typing) { typing = true; vm.snapshot() }; live { it.copy(text = t) } },
            Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { if (!it.isFocused && typing) { typing = false; vm.saveCanvas() } },
            placeholder = { Text("Ton texte, emojis bienvenus") },
        )
        Label("Infos en direct : touche pour les insérer")
        Strip { WidgetMath.VARIABLES.forEach { v -> Action("{$v}") { edit { it.copy(text = (it.text + " {$v}").trim()) } } } }
    }
    if (e.kind !in setOf(ElementKind.IMAGE, ElementKind.WIDGET, ElementKind.APPWIDGET)) {
        Label("Couleur")
        Swatches(e.color) { c -> edit { it.copy(color = c) } }
        EditSlider("Teinte sur mesure", ColorUtils.toHsv(e.color)[0], 0f..359f) { it, h -> it.copy(color = ColorUtils.fromHsv(h, 0.8f, 1f)) }
        Toggle("Dégradé", e.color2 != null) { on -> edit { it.copy(color2 = if (on) design.palette.getOrElse(1) { 0xFFFF5CAA.toInt() } else null) } }
        if (e.color2 != null) Swatches(e.color2) { c -> edit { it.copy(color2 = c) } }
    }
    if (e.kind == ElementKind.CLOCK) {
        Label("Style d'horloge")
        Strip { ClockStyle.entries.forEach { s -> FilterChip(e.clock == s, { edit { it.copy(clock = s) } }, { Text(s.label) }) } }
    }
    if (e.kind in setOf(ElementKind.TEXT, ElementKind.DATE, ElementKind.APP)) {
        Label("Police")
        Strip { FontStyle.entries.forEach { f -> FilterChip(e.font == f, { edit { it.copy(font = f) } }, { Text(f.label) }) } }
        Toggle("Gras", e.bold) { on -> edit { it.copy(bold = on) } }
        Toggle("Lueur néon", e.glow) { on -> edit { it.copy(glow = on) } }
    }
    if (e.kind == ElementKind.APP) Toggle("Afficher le nom", e.showLabel) { on -> edit { it.copy(showLabel = on) } }
    if (e.kind == ElementKind.SHAPE || e.kind == ElementKind.CIRCLE) Toggle("Effet verre", e.glass) { on -> edit { it.copy(glass = on) } }
    EditSlider("Opacité ${(e.alpha * 100).toInt()} %", e.alpha, 0.05f..1f) { it, a -> it.copy(alpha = a) }
    EditSlider("Taille", e.w, 0.04f..1.5f) { it, w -> it.copy(w = w, h = it.h * (w / it.w)) }
    if (e.kind in setOf(ElementKind.SHAPE, ElementKind.IMAGE, ElementKind.TEXT, ElementKind.DATE, ElementKind.APPWIDGET)) {
        EditSlider("Hauteur", e.h / e.w, 0.05f..3f) { it, r -> it.copy(h = it.w * r) }
    }
    EditSlider("Rotation ${e.rotation.toInt()}°", e.rotation, -180f..180f) { it, r -> it.copy(rotation = r) }
    if (e.kind in setOf(ElementKind.SHAPE, ElementKind.IMAGE, ElementKind.APPWIDGET)) {
        EditSlider("Arrondi", e.corner, 0f..0.5f) { it, c -> it.copy(corner = c) }
    }
    Label("Position")
    Strip {
        Action("Devant") { vm.editCanvas { FreeCanvasOps.bringToFront(it, e.id) } }
        Action("Derrière") { vm.editCanvas { FreeCanvasOps.sendToBack(it, e.id) } }
        Action("Centrer") { edit { it.copy(x = 0.5f) } }
        Action("Remettre droit") { edit { it.copy(rotation = 0f) } }
    }
}

@Composable
private fun Strip(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
private fun Action(label: String, onClick: () -> Unit) = Text(
    label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp,
    modifier = Modifier.padding(vertical = 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp),
)

@Composable
private fun Label(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

@Composable
private fun Swatches(current: Int?, pick: (Int) -> Unit) = Strip {
    val edge = MaterialTheme.colorScheme.onSurface
    FREE_SWATCHES.forEach { c ->
        val on = c == current
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { pick(c) }
                .semantics { contentDescription = "Couleur #%06X".format(c and 0xFFFFFF) },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(if (on) 36.dp else 30.dp).clip(CircleShape).background(Color(c)).border(if (on) 3.dp else 1.dp, edge.copy(alpha = if (on) 1f else 0.3f), CircleShape))
        }
    }
}

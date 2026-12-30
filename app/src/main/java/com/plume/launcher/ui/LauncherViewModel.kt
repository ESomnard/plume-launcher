package com.plume.launcher.ui

import android.app.Application
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.UserHandle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.plume.launcher.data.AppCache
import com.plume.launcher.data.AppRepository
import com.plume.launcher.data.FreeCanvasStore
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.data.LaunchOrigin
import com.plume.launcher.data.OwnIcons
import com.plume.launcher.data.PhotoRepository
import com.plume.launcher.data.Place
import com.plume.launcher.data.Prefs
import com.plume.launcher.data.UsageRepository
import com.plume.launcher.data.sortedForDisplay
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.engine.DockChoice
import com.plume.launcher.engine.FolderOps
import com.plume.launcher.engine.FreeCanvasOps
import com.plume.launcher.engine.Freshness
import com.plume.launcher.engine.HomeArrange
import com.plume.launcher.engine.WorldCity
import com.plume.launcher.model.Answers
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.PhotoAnalysis
import com.plume.launcher.model.UsageSnapshot
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Préfixe d'un widget d'appli en attente dans [Prefs.toPlace]. */
const val PIN_WIDGET = "widget:"

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val apps = AppRepository(app)
    val usageRepo = UsageRepository(app)
    val photos = PhotoRepository(app)

    /** Augmente à chaque appui sur le bouton Accueil : l'écran se referme sur l'accueil. */
    var homePresses by mutableIntStateOf(0)
        private set

    /** Le dernier appui sur Accueil ramène d'une page ouverte par Plume (réglages, compte Claude…). */
    var backFromPage = false
        private set

    /** Plume n'est plus à l'écran. */
    private var away = false

    fun onHomePressed() {
        if (editing) editMode(false)
        pausing = null
        backFromPage = away && apps.pageOpened
        homePresses++
    }

    /** App distrayante en attente : l'écran de pause est affiché (voir PauseScreen). */
    var pausing by mutableStateOf<InstalledApp?>(null)

    /** Ouvre une app depuis Plume, avec une pause d'abord si elle a été choisie pour ça. */
    fun launch(app: InstalledApp, from: LaunchOrigin? = null) { if (app.id in custom.paused) pausing = app else apps.launch(app, from) }

    fun togglePaused(id: String) = customize { it.copy(paused = if (id in it.paused) it.paused - id else it.paused + id) }

    /** Photo perso choisie comme fond d'écran, et son analyse. */
    var photo by mutableStateOf<ImageBitmap?>(null)
        private set
    var photoAnalysis by mutableStateOf(PhotoAnalysis.parse(prefs.photoAnalysis))
        private set
    var importingPhoto by mutableStateOf(false)
        private set

    // ---------------------------------------------------------------- Création libre
    val freeStore = FreeCanvasStore(app)
    var canvas by mutableStateOf(freeStore.load() ?: FreeCanvas())
        private set
    var editing by mutableStateOf(false)
        private set
    var selected by mutableStateOf<String?>(null)
    var snapGrid by mutableStateOf(true)
    private val history = ArrayDeque<FreeCanvas>()
    var canUndo by mutableStateOf(false)
        private set

    /** Hauteur / largeur de l'écran, et couleur lisible sur le fond : donnés par l'accueil. */
    var screenAspect = 2.2f
    var ink = 0xFFFFFFFF.toInt()
    /** Images collées dans la création libre, par id d'élément. */
    val images = androidx.compose.runtime.mutableStateMapOf<String, ImageBitmap>()

    /** Passe en création libre ; la première fois, on part de l'accueil actuel. */
    fun startFreeMode() {
        if (canvas.elements.isEmpty()) design?.let {
            canvas = FreeCanvasOps.starter(it, screenAspect, ink)
            prefs.canvasDark = ink == 0xFFFFFFFF.toInt()
            saveCanvas()
        }
        loadImages()
        customize { it.copy(layout = com.plume.launcher.model.HomeLayout.FREE) }
        editing = true
    }

    fun editMode(on: Boolean) {
        editing = on
        if (!on) { selected = null; saveCanvas() }
    }

    fun saveCanvas() = freeStore.save(canvas)

    /** Le fond affiché est clair ou sombre. S'il vient de changer, les textes de la création libre changent avec lui. */
    fun onBackground(dark: Boolean) {
        val before = prefs.canvasDark
        if (dark == before) return
        prefs.canvasDark = dark
        if (before == null || canvas.elements.isEmpty()) return
        canvas = FreeCanvasOps.invertInk(canvas)
        history.clear()
        canUndo = false
        saveCanvas()
    }

    private fun loadImages() {
        viewModelScope.launch {
            canvas.elements.filter { it.kind == com.plume.launcher.model.ElementKind.IMAGE && it.id !in images }.forEach { e ->
                withContext(Dispatchers.IO) { freeStore.loadImage(e.id) }?.let { images[e.id] = it.asImageBitmap() }
            }
        }
    }

    /** Sauvegarde l'état actuel pour pouvoir annuler. */
    fun snapshot() {
        if (history.lastOrNull() == canvas) return
        history.addLast(canvas)
        while (history.size > 40) history.removeFirst()
        canUndo = true
    }

    fun undo() {
        // Un geste sans effet n'est pas une étape : on remonte jusqu'à un vrai changement.
        while (history.isNotEmpty()) {
            val before = history.removeLast()
            if (before == canvas) continue
            canvas = before
            saveCanvas()
            break
        }
        canUndo = history.isNotEmpty()
    }

    /** Modifie la création ; [record] = mémoriser pour « annuler ». */
    fun editCanvas(record: Boolean = true, persist: Boolean = true, change: (FreeCanvas) -> FreeCanvas) {
        if (record) snapshot()
        canvas = change(canvas)
        if (persist) saveCanvas()
    }

    /** Ajoute un élément à la place libre la plus proche du milieu, et le choisit. */
    fun placeElement(e: FreeElement) {
        editCanvas {
            val (x, y) = FreeCanvasOps.freeSpot(it, e.w, e.h, screenAspect)
            FreeCanvasOps.add(it, e.copy(x = x, y = y))
        }
        selected = e.id
    }

    /** Ajoute des apps, rangées par lignes de quatre. */
    fun placeApps(ids: List<String>) {
        if (ids.isEmpty()) return
        editCanvas { start ->
            ids.fold(start) { c, id ->
                val e = FreeElement(FreeCanvasOps.newId(), com.plume.launcher.model.ElementKind.APP, 0.5f, 0.5f, 0.18f, 0.22f, color = ink, packageName = id)
                val (x, y) = FreeCanvasOps.freeSpot(c, e.w, e.h, screenAspect, columns = 4)
                FreeCanvasOps.add(c, e.copy(x = x, y = y))
            }
        }
        selected = canvas.elements.last().id.takeIf { ids.size == 1 }
    }

    fun addImage(uri: android.net.Uri) {
        val id = FreeCanvasOps.newId()
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { runCatching { freeStore.importImage(uri, id) }.getOrNull() } ?: return@launch
            images[id] = bmp.asImageBitmap()
            val ratio = bmp.height.toFloat() / bmp.width
            placeElement(FreeElement(id, com.plume.launcher.model.ElementKind.IMAGE, 0.5f, 0.5f, 0.5f, 0.5f * ratio, corner = 0.08f))
        }
    }

    fun duplicateSelected() {
        val id = selected ?: return
        snapshot()
        val (c, newId) = FreeCanvasOps.duplicate(canvas, id)
        canvas = c
        if (newId != null) {
            freeStore.copyImage(id, newId)
            images[id]?.let { images[newId] = it }
        }
        selected = newId
        saveCanvas()
    }

    // ---------------------------------------------------------------- Widgets d'applis
    val appWidgets = com.plume.launcher.data.AppWidgetHosting(app)
    /** Widget en attente de configuration par son appli, et quoi faire une fois prêt. */
    private var pendingWidget: Pair<Int, (Int) -> Unit>? = null

    fun beginConfigure(activity: android.app.Activity, id: Int, onReady: (Int) -> Unit) {
        if (appWidgets.needsConfigure(id)) {
            pendingWidget = id to onReady
            runCatching { appWidgets.startConfigure(activity, id) }.onFailure { pendingWidget = null; onReady(id) }
        } else onReady(id)
    }

    fun onConfigureResult(ok: Boolean) {
        val (id, ready) = pendingWidget ?: return
        pendingWidget = null
        if (ok) ready(id) else appWidgets.delete(id)
    }

    fun addAppWidgetToHome(id: Int) = customize { it.copy(appWidgets = it.appWidgets + id) }

    fun removeAppWidgetFromHome(id: Int) {
        appWidgets.delete(id)
        customize { it.copy(appWidgets = it.appWidgets - id, appWidgetHeights = it.appWidgetHeights - id) }
    }

    fun resizeAppWidget(id: Int, height: Int) = customize { it.copy(appWidgetHeights = it.appWidgetHeights + (id to height)) }

    /** Monte ([step] = -1) ou descend (+1) un widget d'appli sur l'accueil. */
    fun moveAppWidget(id: Int, step: Int) = customize { it.copy(appWidgets = it.appWidgets.moved(id, step)) }

    fun addAppWidgetToCanvas(id: Int) {
        val info = appWidgets.info(id)
        val ratio = info?.let { (it.minHeight.toFloat() / it.minWidth.coerceAtLeast(1)).coerceIn(0.2f, 2f) } ?: 0.5f
        // Largeur habituelle du widget, sur une grille de quatre cases.
        val w = info?.let { appWidgets.cells(it.minWidth) / 4f }?.coerceIn(0.45f, 0.92f) ?: 0.92f
        placeElement(FreeElement(FreeCanvasOps.newId(), com.plume.launcher.model.ElementKind.APPWIDGET, 0.5f, 0.5f, w, w * ratio, appWidgetId = id))
    }

    fun deleteSelected() {
        val id = selected ?: return
        // Le widget d'appli éventuel est rendu à Android au prochain démarrage : « Annuler » doit pouvoir le remettre.
        editCanvas { FreeCanvasOps.remove(it, id) }
        selected = null
    }

    fun clearCanvas() = editCanvas { FreeCanvas() }

    fun restartFromDesign() {
        val d = design ?: return
        editCanvas { FreeCanvasOps.starter(d, screenAspect, ink) }
    }

    /** Réglages manuels du Studio. */
    var custom by mutableStateOf(prefs.loadCustom())
        private set

    private var saveJob: Job? = null

    /** Change un réglage : visible tout de suite, écrit sur le disque dès que le doigt s'arrête. */
    fun customize(change: (Customization) -> Customization) {
        val next = change(custom)
        if (next == custom) return
        custom = next
        saveJob?.cancel()
        saveJob = viewModelScope.launch { delay(400); saveNow() }
        rebuildDesign()
    }

    /** Écrit les réglages en attente (à la sortie de l'accueil aussi, au cas où Android ferme Plume). */
    fun saveNow() {
        saveJob?.cancel()
        saveJob = null
        prefs.saveCustom(custom)
    }

    /** Look automatique ; les apps rangées, les dossiers, les gestes et les widgets restent. */
    fun resetLook() {
        lookBefore = custom to answers
        customize { it.withoutLook() }
    }

    fun resetCustom() {
        lookBefore = null
        val otherIcons = custom.iconPack != null || custom.icons.isNotEmpty()
        custom.appWidgets.forEach { appWidgets.delete(it) }
        customize { Customization() }
        if (otherIcons) reloadApps()
    }

    // ---------------------------------------------------------------- Packs d'icônes
    val iconPacks = com.plume.launcher.data.IconPacks(app)
    var installedPacks by mutableStateOf<List<com.plume.launcher.data.IconPackInfo>>(emptyList())
        private set

    fun loadIconPacks() {
        viewModelScope.launch { installedPacks = withContext(Dispatchers.IO) { iconPacks.installed() } }
    }

    /** Applique un pack d'icônes (null = icônes d'origine) et recharge les icônes. */
    fun setIconPack(pkg: String?) {
        if (pkg == custom.iconPack) return
        customize { it.copy(iconPack = pkg) }
        reloadApps()
    }

    private val ownIcons = OwnIcons(app, apps.iconPx)

    /** Icônes choisies à la main, par nom d'image. */
    private var ownImages: Map<String, ImageBitmap> = emptyMap()

    private suspend fun loadOwnIcons() {
        ownImages = withContext(Dispatchers.IO) { ownIcons.load(custom.icons.values) }.mapValues { it.value.asImageBitmap() }
    }

    /** L'app avec l'icône choisie à la main, s'il y en a une. */
    private fun dressed(a: InstalledApp): InstalledApp {
        val icon = ownImages[custom.icons[a.id]] ?: return a
        return if (a.icon === icon) a else apps.withIcon(a, icon)
    }

    /** Donne cette icône à l'app ; null = elle reprend la sienne. */
    fun setIcon(a: InstalledApp, icon: Bitmap?) {
        viewModelScope.launch {
            if (icon == null) {
                customize { it.copy(icons = it.icons - a.id) }
                updatePackage(a.pkg, a.user)
                return@launch
            }
            val name = withContext(Dispatchers.IO) { runCatching { ownIcons.save(icon) }.onFailure { android.util.Log.w("Plume", "icône", it) }.getOrNull() } ?: return@launch
            ownImages = ownImages + (name to icon.asImageBitmap())
            customize { it.copy(icons = it.icons + (a.id to name)) }
            show(installed)
            saveCache()
        }
    }

    /** Image du téléphone recadrée comme une icône ; null si elle est illisible. */
    suspend fun readIcon(uri: android.net.Uri): Bitmap? = withContext(Dispatchers.IO) { runCatching { ownIcons.read(uri) }.getOrNull() }

    /** Toutes les apps reprennent leur icône d'origine, ou celle du pack. */
    fun resetIcons() {
        customize { it.copy(icons = emptyMap()) }
        reloadApps()
    }

    private var appsJob: Job? = null

    /** Recharge toutes les icônes, par exemple avec un autre pack (le dernier appel gagne). */
    private fun reloadApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            show(apps.loadApps(pack()))
            saveCache()
            // Une app a changé pendant la lecture : sa liste date peut-être d'avant.
            if (refreshAgain && !loading) { refreshAgain = false; refresh(reuse = true) }
        }
    }

    private suspend fun pack() = custom.iconPack?.let { p -> withContext(Dispatchers.IO) { iconPacks.load(p) } }

    private fun show(list: List<InstalledApp>) {
        installed = list.map(::dressed)
        rebuildDesign()
        placePending()
    }

    /** Pose sur l'accueil ce qu'une autre app vient d'y ajouter (voir PinActivity). */
    private fun placePending() {
        val waiting = prefs.toPlace
        if (waiting.isEmpty() || !onboarded) return
        val free = custom.layout == com.plume.launcher.model.HomeLayout.FREE
        val left = waiting.filterNot { key ->
            val widget = key.removePrefix(PIN_WIDGET).takeIf { it != key }?.toIntOrNull()
            when {
                widget != null -> { if (free) addAppWidgetToCanvas(widget) else addAppWidgetToHome(widget); true }
                // Pas encore dans la liste : on réessaiera à son prochain chargement.
                key !in byPackage -> false
                free -> { placeApps(listOf(key)); true }
                else -> { arrangement().let { a -> if (key !in a.all) arrange(a.toHome(key, a.home.size)) }; true }
            }
        }
        if (left != waiting) prefs.toPlace = left
    }

    fun unpinShortcut(app: InstalledApp) {
        apps.unpin(app, installed)
        if (app.id in arrangement().all) arrange(arrangement().without(app.id))
        show(installed - app)
    }

    private var cacheJob: Job? = null

    /** Écrit le cache une fois le calme revenu : le Play Store met souvent beaucoup d'apps à jour d'affilée. */
    private fun saveCache() {
        cacheJob?.cancel()
        cacheJob = viewModelScope.launch {
            delay(1500)
            withContext(Dispatchers.IO) { cache.save(custom.iconPack, installed, usage) }
        }
    }

    /** Android prévient à chaque installation, mise à jour ou désinstallation : on ne touche qu'à cette app. */
    private val packageWatcher = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = updatePackage(packageName, user)
        override fun onPackageChanged(packageName: String, user: UserHandle) = updatePackage(packageName, user)
        override fun onPackageRemoved(packageName: String, user: UserHandle) = updatePackage(packageName, user)
        override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<android.content.pm.ShortcutInfo>, user: UserHandle) {
            // Les messageries changent sans arrêt leurs raccourcis : seuls les épinglés nous intéressent.
            viewModelScope.launch {
                val before = installed.filter { it.shortcutId != null && apps.belongsTo(it, packageName, user) }
                val now = apps.pinnedShortcuts(packageName, user)
                if (before.map { it.id to it.entry.label }.toSet() != now.map { it.id to it.entry.label }.toSet()) {
                    show((installed - before.toSet() + now).sortedForDisplay())
                    saveCache()
                }
            }
        }
        override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) =
            packageNames.forEach { updatePackage(it, user) }
        override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
            // Simple mise à jour : l'app revient tout de suite, inutile de la faire clignoter.
            if (!replacing) packageNames.forEach { updatePackage(it, user) }
        }
    }

    private fun updatePackage(pkg: String, user: UserHandle) {
        // Le pack d'icônes lui-même a changé : toutes les icônes sont à refaire.
        if (pkg == custom.iconPack) { reloadApps(); return }
        // La liste en cours de lecture date peut-être d'avant ce changement : elle sera relue.
        if (loading || appsJob?.isActive == true) refreshAgain = true
        viewModelScope.launch {
            val fresh = apps.loadPackage(pkg, user, pack())
            show((installed.filterNot { apps.belongsTo(it, pkg, user) } + fresh).sortedForDisplay())
            saveCache()
        }
    }

    // ---------------------------------------------------------------- Chat de design IA
    val chat = androidx.compose.runtime.mutableStateListOf<com.plume.launcher.data.ChatMessage>()
    var chatBusy by mutableStateOf(false)
        private set
    /** Déchiffrée en arrière-plan au démarrage (voir init). */
    var aiKey by mutableStateOf("")
        private set
    /** Connecté = clé présente ET vérifiée auprès de Claude. */
    var claudeConnected by mutableStateOf(false)
        private set
    /** Look d'avant le dernier thème ou la dernière demande au chat, pour « Annuler ». */
    private var lookBefore by mutableStateOf<Pair<Customization, Answers>?>(null)
    val canUndoLook get() = lookBefore != null

    private suspend fun updateAiKey(k: String) {
        withContext(Dispatchers.IO) { prefs.aiKey = k }
        aiKey = k.trim()
        claudeConnected = false
    }

    /** Gardé d'une demande à l'autre : la connexion reste ouverte, la réponse arrive plus vite. */
    private var assistant: com.plume.launcher.data.DesignAssistant? = null
    private fun assistant(key: String) = assistant?.takeIf { it.apiKey == key } ?: com.plume.launcher.data.DesignAssistant(key).also { assistant = it }
    private var chatJob: kotlinx.coroutines.Job? = null

    /** État de la connexion au compte Claude : null = pas vérifié, sinon message à afficher. */
    var claudeStatus by mutableStateOf<String?>(null)
        private set
    var claudeChecking by mutableStateOf(false)
        private set

    /** Vérifie la clé auprès de Claude puis l'enregistre si elle marche. */
    fun connectClaude(key: String, onOk: () -> Unit = {}) {
        val k = key.trim()
        if (k.isEmpty() || claudeChecking) return
        claudeChecking = true
        claudeStatus = null
        viewModelScope.launch {
            val claude = assistant(k)
            val res = withContext(Dispatchers.IO) { runCatching { claude.check() } }
            claudeChecking = false
            res.onSuccess { model ->
                updateAiKey(k)
                prefs.aiKeyVerified = true
                claudeConnected = true
                claudeStatus = "✅ Connecté à ton compte Claude ($model)"
                chat += com.plume.launcher.data.ChatMessage(false, "✅ C'est bon, je suis connecté à ton compte Claude ! Décris-moi n'importe quel design.")
                onOk()
            }.onFailure { e ->
                claudeStatus = "⚠️ " + ((e as? com.plume.launcher.data.DesignAssistant.AssistantException)?.message ?: "Connexion impossible : ${e.message}")
            }
        }
    }

    fun disconnectClaude() {
        claudeConnected = false
        claudeStatus = null
        viewModelScope.launch { updateAiKey("") }
    }

    fun sendDesignRequest(text: String) {
        val request = text.trim()
        if (request.isEmpty() || chatBusy) return
        val history = chat.toList()
        chat += com.plume.launcher.data.ChatMessage(true, request)
        val key = aiKey
        if (key.isBlank() || !claudeConnected) { applyPatch(interpretLocally(request), null); return }
        chatBusy = true
        val current = com.plume.launcher.engine.describeCurrent(custom, answers.wallpaper, answers.leftHanded)
        chatJob = viewModelScope.launch {
            val claude = assistant(key)
            // Interruptible : « Arrêter » coupe vraiment la requête.
            val res = kotlinx.coroutines.runInterruptible(Dispatchers.IO) { runCatching { claude.ask(history, request, current) } }
            chatBusy = false
            res.onSuccess { applyPatch(it, it.bounded().raw()) }.onFailure { e ->
                android.util.Log.w("Plume", "chat IA", e)
                // Clé révoquée ou invalide : on se déconnecte pour ne pas afficher « Connecté » à tort.
                if ((e as? com.plume.launcher.data.DesignAssistant.AssistantException)?.unauthorized == true) disconnectClaude()
                val msg = (e as? com.plume.launcher.data.DesignAssistant.AssistantException)?.message ?: "Erreur inattendue : ${e.message}"
                // Hors-ligne ou clé invalide : on tente quand même l'interprète local.
                val local = interpretLocally(request)
                if (local.isEmpty) chat += com.plume.launcher.data.ChatMessage(false, "⚠️ $msg")
                else applyPatch(local.copy(reply = "⚠️ $msg Je me suis débrouillé sans l'IA avec les mots-clés."), null)
            }
        }
    }

    /** Mots-clés hors-ligne ; les tailles actuelles servent à comprendre « plus grand » ou « moins opaque ». */
    private fun interpretLocally(request: String): com.plume.launcher.engine.DesignPatch {
        val d = design ?: return com.plume.launcher.engine.DesignChat.interpret(request)
        val now = com.plume.launcher.engine.DesignChat.Now(d.iconScale, d.clockScale, d.cardOpacity, d.cornerRadius, d.columns)
        return com.plume.launcher.engine.DesignChat.interpret(request, now)
    }

    private fun com.plume.launcher.engine.DesignPatch.raw(): String = org.json.JSONObject().apply {
        put("reply", reply)
        summary().takeIf { it.isNotEmpty() }?.let { put("applied", it.joinToString("; ")) }
    }.toString()

    private fun applyPatch(asked: com.plume.launcher.engine.DesignPatch, raw: String?) {
        val p = asked.bounded()
        if (!p.isEmpty) applyLook(p)
        chat += com.plume.launcher.data.ChatMessage(false, p.reply.ifBlank { "C'est fait ✨" }, p.summary(), raw)
    }

    private fun applyLook(p: com.plume.launcher.engine.DesignPatch) {
        lookBefore = custom to answers
        answers = answers.copy(wallpaper = p.wallpaper ?: answers.wallpaper, leftHanded = p.leftHanded ?: answers.leftHanded)
        prefs.saveAnswers(answers)
        // Un look règle le style « classique » : on quitte la création libre si besoin.
        customize { c -> p.applyTo(if (c.layout == com.plume.launcher.model.HomeLayout.FREE && p.layout == null) c.copy(layout = null) else c) }
        // Fond changé sans autre réglage : [customize] n'a rien vu bouger.
        rebuildDesign()
    }

    /** Remet le look d'avant ; le rangement des apps fait depuis n'est pas touché. */
    fun undoLook() {
        val (c, a) = lookBefore ?: return
        lookBefore = null
        answers = answers.copy(wallpaper = a.wallpaper, leftHanded = a.leftHanded)
        prefs.saveAnswers(answers)
        customize { now ->
            now.copy(
                layout = c.layout, accent = c.accent, font = c.font, iconShape = c.iconShape, iconSize = c.iconSize, showLabels = c.showLabels,
                iconColors = c.iconColors, columns = c.columns, clock = c.clock, clockSize = c.clockSize, dock = c.dock, glass = c.glass,
                corner = c.corner, effects = c.effects,
            )
        }
        rebuildDesign()
        if (chat.isNotEmpty()) chat += com.plume.launcher.data.ChatMessage(false, "↩️ J'ai remis le design d'avant.")
    }

    /** Abandonne la demande en cours (réseau lent, message envoyé trop vite). */
    fun stopChat() { chatJob?.cancel(); chatBusy = false }

    fun clearChat() { stopChat(); chat.clear() }

    // ---------------------------------------------------------------- Thèmes
    private val themeStore = com.plume.launcher.data.ThemeStore(app)
    /** Thèmes enregistrés par l'utilisateur, le plus récent d'abord. */
    var themes by mutableStateOf(themeStore.load())
        private set

    /** Applique un look complet, sans toucher aux apps, aux widgets ni aux gestes. */
    fun applyTheme(t: com.plume.launcher.engine.Theme) {
        // Les cartes « auto » du thème doivent le redevenir : null y veut dire « ne change rien ».
        val glass = custom.glass
        applyLook(t.patch.bounded())
        if (t.patch.glass == null && glass != null) customize { it.copy(glass = null) }
    }

    /** Enregistre le look affiché sous ce nom (remplace le thème du même nom). */
    fun saveTheme(name: String) {
        val d = design ?: return
        val label = name.trim().ifEmpty { "Mon thème" }
        storeThemes(listOf(com.plume.launcher.engine.Theme(label, "🎨", com.plume.launcher.data.lookOf(d))) + themes.filter { it.label != label })
    }

    fun deleteTheme(t: com.plume.launcher.engine.Theme) = storeThemes(themes - t)

    /** Annule la suppression : le thème reprend sa place. */
    fun restoreTheme(t: com.plume.launcher.engine.Theme, at: Int) =
        storeThemes(themes.toMutableList().apply { add(at.coerceIn(0, size), t) })

    /** Thème reçu par message ; null si le texte n'en contient pas. */
    fun importTheme(text: String): com.plume.launcher.engine.Theme? = com.plume.launcher.data.ThemeCodec.find(text)?.also { t ->
        storeThemes(listOf(t) + themes.filter { it.label != t.label })
        applyTheme(t)
    }

    private fun storeThemes(list: List<com.plume.launcher.engine.Theme>) { themes = list; themeStore.save(list) }

    // ---------------------------------------------------------------- Sauvegarde complète
    private val backup = com.plume.launcher.data.Backup(app)
    var backupMessage by mutableStateOf<String?>(null)
        private set

    /** Écrit tous les réglages dans le fichier choisi. */
    fun exportTo(uri: android.net.Uri) {
        saveNow()
        if (freeStore.readable) freeStore.save(canvas)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                freeStore.flush()
                runCatching { getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { backup.export(it) } }
                    .onFailure { android.util.Log.w("Plume", "sauvegarde", it) }.isSuccess
            }
            backupMessage = if (ok) "✅ Sauvegarde enregistrée" else "⚠️ Impossible d'écrire ce fichier"
        }
    }

    /** Remplace tous les réglages par ceux du fichier, puis relit tout. */
    fun importFrom(uri: android.net.Uri) {
        saveNow()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                freeStore.flush()
                runCatching { getApplication<Application>().contentResolver.openInputStream(uri)!!.use { backup.import(it) } }
                    .onFailure { android.util.Log.w("Plume", "restauration", it) }.getOrDefault(false)
            }
            backupMessage = if (ok) "✅ Tout est revenu comme dans la sauvegarde" else "⚠️ Ce fichier n'est pas une sauvegarde Plume"
            if (ok) reloadAll()
        }
    }

    private suspend fun reloadAll() {
        lookBefore = null
        history.clear()
        canUndo = false
        selected = null
        editing = false
        val c = prefs.loadCustom()
        // Un widget d'appli n'existe que sur le téléphone où il a été posé.
        val widgets = c.appWidgets.filter { appWidgets.info(it) != null }
        custom = c.copy(appWidgets = widgets, appWidgetHeights = c.appWidgetHeights.filterKeys { it in widgets })
        loadOwnIcons()
        answers = prefs.loadAnswers()
        themes = themeStore.load()
        weatherCity = prefs.weatherCity
        note = prefs.note
        stepGoal = prefs.stepGoal
        worldClocks = prefs.worldClocks
        canvas = (withContext(Dispatchers.IO) { freeStore.load() } ?: FreeCanvas()).let { c ->
            c.copy(elements = c.elements.filter { e -> e.appWidgetId == null || appWidgets.info(e.appWidgetId) != null })
        }
        if (freeStore.readable) freeStore.save(canvas)
        images.clear()
        loadImages()
        photoAnalysis = PhotoAnalysis.parse(prefs.photoAnalysis)
        photo = withContext(Dispatchers.IO) { photos.load() }?.asImageBitmap()
        prefs.saveCustom(custom)
        rebuildDesign()
        // Restauré depuis le questionnaire : l'accueil retrouvé s'ouvre aussitôt.
        draft = answers
        beforeOnboarding = null
        unsavedPhoto = null
        onboarded = prefs.hasAnswers
        reloadApps()
    }

    // ---------------------------------------------------------------- Ranger l'accueil et le dock
    /** Ce qui est affiché en ce moment, prêt à être réarrangé. */
    fun arrangement(): HomeArrange = design.let { d ->
        HomeArrange(d?.homeItems.orEmpty(), if (d == null || d.dock == DockStyle.NONE) emptyList() else d.dockApps)
    }

    /** Enregistre un rangement fait à la main : plus rien ne bougera tout seul. */
    fun arrange(a: HomeArrange) = customize { it.arranged(a) }

    private fun Customization.arranged(a: HomeArrange) = copy(
        pinned = a.home, homeManual = true,
        // Style sans dock : ses apps sont sur l'accueil. On retient quand même lesquelles, pour les autres styles.
        dockPinned = if (design?.dock == DockStyle.NONE) design?.dockApps.orEmpty().filter { it in a.home } else a.dock,
        dockManual = true,
    )

    /** Fin d'un glisser-déposer : l'app quitte son dossier si elle en venait. */
    fun drop(key: String, a: HomeArrange) = customize { it.copy(folders = FolderOps.remove(it.folders, key)).arranged(a) }

    fun togglePinned(pkg: String) = arrangement().let { a -> if (pkg in a.home) arrange(a.without(pkg)) else drop(pkg, a.toHome(pkg, a.home.size)) }

    /** Met l'app dans le dock ou l'en retire ; false si le dock est déjà plein. */
    fun toggleDock(pkg: String): Boolean {
        val a = arrangement()
        if (design?.dock == DockStyle.NONE) {
            // Dock invisible : on prépare celui des autres styles, l'app reste sur l'accueil.
            val next = DockChoice.toggle(design?.dockApps.orEmpty(), pkg)
            if (next == design?.dockApps) return false
            customize { it.copy(folders = FolderOps.remove(it.folders, pkg), dockPinned = next, dockManual = true) }
            return true
        }
        if (pkg in a.dock) arrange(a.without(pkg)) else drop(pkg, a.toDock(pkg, a.dock.size) ?: return false)
        return true
    }

    /** Dock choisi à la main (vide = suggestions automatiques). */
    fun setDock(pkgs: List<String>) = customize {
        it.copy(dockPinned = pkgs.distinct().take(DockChoice.MAX), dockManual = pkgs.isNotEmpty())
    }

    /** Oublie le rangement fait à la main : Plume choisit de nouveau les apps. */
    fun autoArrange() = customize { it.copy(pinned = emptyList(), homeManual = false, dockPinned = emptyList(), dockManual = false) }

    // ---------------------------------------------------------------- Dossiers
    /** Crée un dossier avec ces apps ; elles quittent l'accueil et le dock pour lui, à la place de la première. */
    fun createFolder(name: String, pkgs: List<String>) {
        val id = FolderOps.newId()
        val a = arrangement().grouped(pkgs, HomeArrange.folderKey(id))
        customize { c -> c.copy(folders = FolderOps.create(c.folders, name, pkgs, id)).arranged(a) }
    }

    fun addToFolder(id: String, pkg: String) = addToFolder(id, listOf(pkg))

    fun addToFolder(id: String, pkgs: List<String>) {
        val a = pkgs.fold(arrangement()) { acc, p -> acc.without(p) }
        customize { c -> c.copy(folders = pkgs.fold(c.folders) { f, p -> FolderOps.add(f, id, p) }).arranged(a) }
    }

    /** Sort l'app de son dossier ; elle revient sur l'accueil, juste après lui. */
    fun removeFromFolder(pkg: String) {
        val a = arrangement()
        val folder = FolderOps.folderOf(custom.folders, pkg) ?: return
        val at = a.home.indexOf(HomeArrange.folderKey(folder.id)).let { if (it < 0) a.home.size else it + 1 }
        customize { c -> c.copy(folders = FolderOps.remove(c.folders, pkg)).arranged(a.toHome(pkg, at)) }
    }

    fun renameFolder(id: String, name: String) = customize { c -> c.copy(folders = FolderOps.rename(c.folders, id, name)) }

    /** Défait le dossier ; ses apps prennent sa place sur l'accueil. */
    fun deleteFolder(id: String) {
        val a = arrangement()
        val inside = design?.folders?.firstOrNull { it.id == id }?.apps.orEmpty()
        val at = a.home.indexOf(HomeArrange.folderKey(id)).let { if (it < 0) a.home.size else it }
        val home = a.home.take(at) + inside + a.home.drop(at)
        customize { c -> c.copy(folders = FolderOps.delete(c.folders, id)).arranged(a.copy(home = (home - HomeArrange.folderKey(id)).distinct())) }
    }

    // ---------------------------------------------------------------- Gestes
    fun setGesture(g: com.plume.launcher.model.Gesture, a: com.plume.launcher.model.GestureAction, app: String? = null) = customize { c ->
        c.copy(
            gestures = c.gestures + (g to a),
            gestureApps = if (app != null) c.gestureApps + (g to app) else c.gestureApps,
        )
    }

    fun hideApp(pkg: String, hide: Boolean = true) = customize { c ->
        c.copy(hidden = if (hide) c.hidden + pkg else c.hidden - pkg)
    }

    fun rename(pkg: String, name: String) = customize { c ->
        c.copy(renamed = if (name.isBlank()) c.renamed - pkg else c.renamed + (pkg to name.trim()))
    }

    var onboarded by mutableStateOf(prefs.hasAnswers)
        private set
    var answers by mutableStateOf(prefs.loadAnswers())
        private set

    /** Réponses en cours dans le questionnaire : elles survivent à une rotation ou au passage en mode nuit. */
    var draft by mutableStateOf(answers)

    /** L'accueil d'avant un questionnaire refait (null = tout premier questionnaire, qu'on ne peut pas abandonner). */
    private class Before(val custom: Customization, val photo: ImageBitmap?, val analysis: PhotoAnalysis?)
    private var beforeOnboarding: Before? = null
    val canCancelOnboarding get() = beforeOnboarding != null

    /** Photo choisie dans le questionnaire : elle ne remplace l'ancienne qu'à la fin. */
    private var unsavedPhoto: Bitmap? = null

    var installed by mutableStateOf<List<InstalledApp>>(emptyList())
        private set
    var usage by mutableStateOf(UsageSnapshot())
        private set
    var design by mutableStateOf<LauncherDesign?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var hasUsagePermission by mutableStateOf(usageRepo.hasPermission())
        private set

    /** Apps par identifiant ; recalculé seulement quand la liste change. */
    val byPackage: Map<String, InstalledApp> by derivedStateOf { installed.associateBy { it.id } }

    private val cache = AppCache(app, apps)

    /** La note rapide, partagée par tous les widgets qui la montrent. */
    var note by mutableStateOf(prefs.note)
        private set

    fun writeNote(text: String) { note = text; prefs.note = text }

    var stepGoal by mutableIntStateOf(prefs.stepGoal)
        private set

    fun chooseStepGoal(steps: Int) { prefs.stepGoal = steps; stepGoal = steps }

    var worldClocks by mutableStateOf(prefs.worldClocks)
        private set

    fun chooseWorldClocks(cities: List<WorldCity>) { prefs.worldClocks = cities; worldClocks = cities }

    /** Ville choisie pour la météo (null = là où se trouve le téléphone). */
    var weatherCity by mutableStateOf(prefs.weatherCity)
        private set

    fun chooseCity(p: Place?) { prefs.weatherCity = p; weatherCity = p }

    /** Le fond du téléphone est-il sombre ? (null = inconnu) */
    var wallpaperDark by mutableStateOf(prefs.wallpaperDark)
        private set

    private var screenHeight = app.resources.configuration.screenHeightDp
    private var languages = app.resources.configuration.locales.toLanguageTags()

    /** Dernière lecture complète des apps et des statistiques. */
    private var readAt = 0L
    private var laterRefresh: Job? = null

    init {
        loadImages()
        // Images et widgets d'applis supprimés lors d'une session passée (création illisible : on ne touche à rien).
        if (freeStore.readable) {
            freeStore.cleanImages(canvas.elements.map { it.id }.toSet())
            val waiting = prefs.toPlace.mapNotNull { it.removePrefix(PIN_WIDGET).toIntOrNull() }
            appWidgets.clean((custom.appWidgets + canvas.elements.mapNotNull { it.appWidgetId } + waiting).toSet())
        }
        apps.watch(packageWatcher)
        viewModelScope.launch {
            com.plume.launcher.data.phoneWallpaperDark(getApplication()).collect { dark ->
                if (dark != wallpaperDark) { wallpaperDark = dark; prefs.wallpaperDark = dark }
            }
        }
        viewModelScope.launch {
            aiKey = withContext(Dispatchers.IO) { prefs.aiKey }
            claudeConnected = aiKey.isNotBlank() && prefs.aiKeyVerified
        }
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { photos.load() }
            photo = bmp?.asImageBitmap()
            // Ancienne analyse sans carte de saillance : on ré-analyse la photo une fois.
            if (bmp != null && photoAnalysis?.saliency.isNullOrEmpty()) {
                val a = withContext(Dispatchers.Default) { photos.analyze(bmp) }
                photoAnalysis = a
                prefs.photoAnalysis = a.serialize()
                rebuildDesign()
            }
        }
        viewModelScope.launch {
            loadOwnIcons()
            // Dernier état connu affiché tout de suite, puis vérification en arrière-plan.
            val saved = withContext(Dispatchers.IO) { cache.load(custom.iconPack) }
            if (saved != null) {
                usage = saved.usage
                show(saved.apps)
            }
            withContext(Dispatchers.IO) { ownIcons.clean(custom.icons.values) }
            // Le premier démarrage du jour recharge tout : l'icône de l'agenda affiche la date.
            refresh(reuse = saved?.fresh == true)
        }
    }

    private var refreshAgain = false

    /**
     * Relit les apps et les statistiques, puis régénère le design.
     * [reuse] = garder les icônes des apps qui n'ont pas changé.
     */
    fun refresh(reuse: Boolean = false) {
        if (loading) { refreshAgain = true; return }
        loading = true
        readAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                // Icône choisie à la main : on relit la vraie, au cas où elle serait remise entre-temps.
                val known = if (reuse) byPackage.filterKeys { it !in custom.icons } else emptyMap()
                val iconPack = custom.iconPack
                val snap = withContext(Dispatchers.IO) { usageRepo.snapshot() }
                val list = apps.loadApps(pack(), known)
                usage = snap
                hasUsagePermission = usageRepo.hasPermission()
                // Pack changé pendant la lecture : ces icônes ne sont plus les bonnes, [reloadApps] apporte les nouvelles.
                show(if (custom.iconPack == iconPack) list else installed)
                saveCache()
            } finally {
                loading = false
            }
            if (refreshAgain) { refreshAgain = false; refresh(reuse = true) }
        }
    }

    /**
     * L'accueil n'est plus à l'écran : le bon moment pour relire ce qui a vieilli, rien ne bouge sous le doigt.
     * On laisse d'abord s'ouvrir l'app qui prend sa place.
     */
    fun onHidden() {
        away = true
        saveNow()
        laterRefresh?.cancel()
        laterRefresh = viewModelScope.launch {
            delay(5000)
            when (Freshness.of(readAt, System.currentTimeMillis())) {
                Freshness.FRESH -> Unit
                Freshness.OLD_USAGE -> refresh(reuse = true)
                Freshness.NEW_DAY -> refresh()
            }
        }
    }

    fun onVisible() { laterRefresh?.cancel() }

    override fun onCleared() {
        apps.unwatch(packageWatcher)
        saveNow()
    }

    fun onResume() {
        away = false
        apps.pageOpened = false
        placePending()
        val had = hasUsagePermission
        hasUsagePermission = usageRepo.hasPermission()
        if (had != hasUsagePermission) refresh(reuse = true)
    }

    fun saveAnswers(a: Answers) {
        answers = a
        prefs.saveAnswers(a)
        onboarded = true
        beforeOnboarding = null
        keepPhoto()
        rebuildDesign()
    }

    /** Affiche ou enlève un widget Plume. Enlevé à la main, il ne revient plus tout seul. */
    fun showWidget(w: WidgetType, on: Boolean) {
        customize { it.copy(widgetsOff = if (on) it.widgetsOff - w else it.widgetsOff + w) }
        saveAnswers(answers.copy(widgets = if (on) answers.widgets + w else answers.widgets - w))
    }

    /** Avance ([step] = -1) ou recule (+1) un widget Plume sur l'accueil. */
    fun moveWidget(w: WidgetType, step: Int) {
        val list = design?.widgets.orEmpty() - WidgetType.CLOCK
        customize { it.copy(widgetOrder = list.moved(w, step)) }
    }

    private fun <T> List<T>.moved(item: T, step: Int): List<T> {
        val from = indexOf(item)
        val to = from + step
        return if (from < 0 || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }
    }

    fun setWallpaper(w: WallpaperStyle) = saveAnswers(answers.copy(wallpaper = w))

    /** Importe une photo, l'analyse et génère le design adapté. [persist] = false pendant le questionnaire. */
    fun importPhoto(uri: android.net.Uri, persist: Boolean = true, onDone: () -> Unit = {}) {
        importingPhoto = true
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { photos.read(uri)?.also { if (persist) photos.save(it.first) } }.onFailure { android.util.Log.e("Plume", "import photo", it) }.getOrNull()
            }
            // Questionnaire abandonné entre-temps : la photo n'est plus voulue.
            if (res != null && (persist || !onboarded)) {
                photo = res.first.asImageBitmap()
                photoAnalysis = res.second
                if (persist) {
                    prefs.photoAnalysis = res.second.serialize()
                    setWallpaper(WallpaperStyle.PHOTO)
                } else {
                    unsavedPhoto = res.first
                    rebuildDesign()
                }
                onDone()
            }
            importingPhoto = false
        }
    }

    fun setPhotoLayout(on: Boolean) = saveAnswers(answers.copy(photoLayout = on))

    fun restartOnboarding() {
        draft = answers
        beforeOnboarding = Before(custom, photo, photoAnalysis)
        onboarded = false
    }

    /** Abandonne un questionnaire refait : l'accueil d'avant revient, photo comprise. */
    fun cancelOnboarding() {
        val before = beforeOnboarding ?: return
        beforeOnboarding = null
        if (unsavedPhoto != null) {
            unsavedPhoto = null
            photo = before.photo
            photoAnalysis = before.analysis
        }
        customize { before.custom }
        rebuildDesign()
        onboarded = true
    }

    /** Fin du questionnaire : la photo choisie est gardée pour de bon. */
    private fun keepPhoto() {
        val bmp = unsavedPhoto ?: return
        unsavedPhoto = null
        prefs.photoAnalysis = photoAnalysis?.serialize()
        viewModelScope.launch(Dispatchers.IO) { runCatching { photos.save(bmp) } }
    }

    /** L'écran a tourné ou s'est déplié (sa hauteur décide du mode une main), ou Android a changé de langue (les apps changent de nom). */
    fun onConfiguration(c: android.content.res.Configuration) {
        if (c.screenHeightDp != screenHeight) {
            screenHeight = c.screenHeightDp
            if (design != null) rebuildDesign()
        }
        val tags = c.locales.toLanguageTags()
        if (tags != languages) { languages = tags; refresh() }
    }

    private fun rebuildDesign() {
        design = DesignEngine.build(answers, installed.map { it.entry }, usage, photoAnalysis, custom, screenHeight)
    }
}

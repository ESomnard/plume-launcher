package com.plume.launcher.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.plume.launcher.data.AppRepository
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.data.Prefs
import com.plume.launcher.data.FreeCanvasStore
import com.plume.launcher.engine.FreeCanvasOps
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.data.PhotoRepository
import androidx.compose.ui.graphics.asImageBitmap
import com.plume.launcher.data.UsageRepository
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.Answers
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.UsageSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val apps = AppRepository(app)
    val usageRepo = UsageRepository(app)
    val photos = PhotoRepository(app)

    /** Photo perso choisie comme fond d'écran, et son analyse. */
    var photo by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set
    var photoAnalysis by mutableStateOf(com.plume.launcher.model.PhotoAnalysis.parse(prefs.photoAnalysis))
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
    val canUndo get() = history.isNotEmpty()
    /** Images collées dans la création libre, par id d'élément. */
    val images = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()

    /** Passe en création libre ; la première fois, on part de l'accueil actuel. */
    fun startFreeMode(aspect: Float) {
        if (canvas.elements.isEmpty()) design?.let { canvas = FreeCanvasOps.starter(it, aspect); freeStore.save(canvas) }
        loadImages()
        customize { it.copy(layout = com.plume.launcher.model.HomeLayout.FREE) }
        editing = true
    }

    fun editMode(on: Boolean) {
        editing = on
        if (!on) { selected = null; freeStore.save(canvas) }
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
        history.addLast(canvas)
        while (history.size > 40) history.removeFirst()
    }

    fun undo() {
        history.removeLastOrNull()?.let { canvas = it; freeStore.save(canvas) }
    }

    /** Modifie la création ; [record] = mémoriser pour « annuler ». */
    fun editCanvas(record: Boolean = true, persist: Boolean = true, change: (FreeCanvas) -> FreeCanvas) {
        if (record) snapshot()
        canvas = change(canvas)
        if (persist) freeStore.save(canvas)
    }

    fun addElement(e: FreeElement) {
        editCanvas { FreeCanvasOps.add(it, e) }
        selected = e.id
    }

    fun addImage(uri: android.net.Uri) {
        val id = FreeCanvasOps.newId()
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { runCatching { freeStore.importImage(uri, id) }.getOrNull() } ?: return@launch
            images[id] = bmp.asImageBitmap()
            val ratio = bmp.height.toFloat() / bmp.width
            addElement(FreeElement(id, com.plume.launcher.model.ElementKind.IMAGE, 0.5f, 0.5f, 0.5f, 0.5f * ratio, corner = 0.08f))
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
        freeStore.save(canvas)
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
        customize { it.copy(appWidgets = it.appWidgets - id) }
    }

    fun addAppWidgetToCanvas(id: Int) {
        val info = appWidgets.info(id)
        val ratio = info?.let { (it.minHeight.toFloat() / it.minWidth.coerceAtLeast(1)).coerceIn(0.2f, 2f) } ?: 0.5f
        addElement(FreeElement(FreeCanvasOps.newId(), com.plume.launcher.model.ElementKind.APPWIDGET, 0.5f, 0.5f, 0.92f, 0.92f * ratio, appWidgetId = id))
    }

    fun deleteSelected() {
        val id = selected ?: return
        canvas.find(id)?.appWidgetId?.let { appWidgets.delete(it) }
        editCanvas { FreeCanvasOps.remove(it, id) }
        selected = null
    }

    fun clearCanvas() = editCanvas { FreeCanvas() }

    fun restartFromDesign(aspect: Float) {
        val d = design ?: return
        editCanvas { FreeCanvasOps.starter(d, aspect) }
    }

    /** Réglages manuels du Studio. */
    var custom by mutableStateOf(prefs.loadCustom())
        private set

    fun customize(change: (com.plume.launcher.model.Customization) -> com.plume.launcher.model.Customization) {
        custom = change(custom)
        prefs.saveCustom(custom)
        rebuildDesign()
    }

    fun resetCustom() {
        val hadPack = custom.iconPack != null
        customize { com.plume.launcher.model.Customization() }
        if (hadPack) reloadApps()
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

    private var appsJob: kotlinx.coroutines.Job? = null

    /** Recharge seulement les applis et leurs icônes (le dernier appel gagne). */
    private fun reloadApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            val list = withContext(Dispatchers.Default) { loadAppsWithPack() }
            installed = list
            rebuildDesign()
        }
    }

    private fun loadAppsWithPack(): List<InstalledApp> {
        val pack = custom.iconPack?.let { iconPacks.load(it) }
        return apps.loadApps(pack)
    }

    // ---------------------------------------------------------------- Chat de design IA
    val chat = androidx.compose.runtime.mutableStateListOf<com.plume.launcher.data.ChatMessage>()
    var chatBusy by mutableStateOf(false)
        private set
    var aiKey by mutableStateOf(prefs.aiKey)
        private set
    /** Connecté = clé présente ET vérifiée auprès de Claude. */
    var claudeConnected by mutableStateOf(prefs.aiKey.isNotBlank() && prefs.aiKeyVerified)
        private set
    /** Design d'avant la dernière modification du chat, pour « Annuler ». */
    private var chatUndo: Pair<com.plume.launcher.model.Customization, com.plume.launcher.model.Answers>? = null
    val canUndoChat get() = chatUndo != null

    fun updateAiKey(k: String) { prefs.aiKey = k; aiKey = prefs.aiKey; claudeConnected = false }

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
            val res = withContext(Dispatchers.IO) { runCatching { com.plume.launcher.data.DesignAssistant(k).check() } }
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

    fun disconnectClaude() { updateAiKey(""); claudeStatus = null }

    fun sendDesignRequest(text: String) {
        val request = text.trim()
        if (request.isEmpty() || chatBusy) return
        val history = chat.toList()
        chat += com.plume.launcher.data.ChatMessage(true, request)
        val key = aiKey
        if (key.isBlank() || !claudeConnected) { applyPatch(com.plume.launcher.engine.DesignChat.interpret(request), null); return }
        chatBusy = true
        val current = com.plume.launcher.engine.describeCurrent(custom, answers.wallpaper, answers.leftHanded)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { com.plume.launcher.data.DesignAssistant(key).ask(history, request, current) }
            }
            chatBusy = false
            res.onSuccess { applyPatch(it, it.raw()) }.onFailure { e ->
                android.util.Log.w("Plume", "chat IA", e)
                // Clé révoquée ou invalide : on se déconnecte pour ne pas afficher « Connecté » à tort.
                if ((e as? com.plume.launcher.data.DesignAssistant.AssistantException)?.unauthorized == true) disconnectClaude()
                val msg = (e as? com.plume.launcher.data.DesignAssistant.AssistantException)?.message ?: "Erreur inattendue : ${e.message}"
                // Hors-ligne ou clé invalide : on tente quand même l'interprète local.
                val local = com.plume.launcher.engine.DesignChat.interpret(request)
                if (local.isEmpty) chat += com.plume.launcher.data.ChatMessage(false, "⚠️ $msg")
                else applyPatch(local.copy(reply = "⚠️ $msg Je me suis débrouillé sans l'IA avec les mots-clés."), null)
            }
        }
    }

    private fun com.plume.launcher.engine.DesignPatch.raw(): String = org.json.JSONObject().apply {
        put("reply", reply)
        summary().takeIf { it.isNotEmpty() }?.let { put("applied", it.joinToString("; ")) }
    }.toString()

    private fun applyPatch(p: com.plume.launcher.engine.DesignPatch, raw: String?) {
        if (!p.isEmpty) {
            chatUndo = custom to answers
            val a = answers.copy(wallpaper = p.wallpaper ?: answers.wallpaper, leftHanded = p.leftHanded ?: answers.leftHanded)
            if (a != answers) { answers = a; prefs.saveAnswers(a) }
            // Le chat règle le style « classique » : on quitte la création libre si besoin.
            customize { c -> p.applyTo(if (c.layout == com.plume.launcher.model.HomeLayout.FREE && p.layout == null) c.copy(layout = null) else c) }
        }
        chat += com.plume.launcher.data.ChatMessage(false, p.reply.ifBlank { "C'est fait ✨" }, p.summary(), raw)
    }

    fun undoChat() {
        val (c, a) = chatUndo ?: return
        chatUndo = null
        answers = answers.copy(wallpaper = a.wallpaper, leftHanded = a.leftHanded); prefs.saveAnswers(answers)
        customize { c }
        chat += com.plume.launcher.data.ChatMessage(false, "↩️ J'ai remis le design d'avant.")
    }

    fun clearChat() { chat.clear(); chatUndo = null }

    fun togglePinned(pkg: String) = customize { c ->
        val base = c.pinned.ifEmpty { design?.homeApps ?: emptyList() }
        c.copy(pinned = if (pkg in base) base - pkg else base + pkg)
    }

    fun toggleDock(pkg: String) = customize { c ->
        val base = c.dockPinned.ifEmpty { design?.dockApps ?: emptyList() }
        c.copy(dockPinned = if (pkg in base) base - pkg else (base + pkg).takeLast(6))
    }

    /** Dock choisi à la main (vide = suggestions automatiques). */
    fun setDock(pkgs: List<String>) = customize { it.copy(dockPinned = pkgs.distinct().take(com.plume.launcher.engine.DockChoice.MAX)) }

    // ---------------------------------------------------------------- Dossiers
    /** Crée un dossier avec ces apps ; elles quittent l'accueil pour le dossier. */
    fun createFolder(name: String, pkgs: List<String>) = customize { c ->
        c.copy(folders = com.plume.launcher.engine.FolderOps.create(c.folders, name, pkgs), pinned = c.pinned - pkgs.toSet())
    }

    fun addToFolder(id: String, pkg: String) = customize { c ->
        c.copy(folders = com.plume.launcher.engine.FolderOps.add(c.folders, id, pkg), pinned = c.pinned - pkg)
    }

    /** Sort l'app de son dossier ; elle revient sur l'accueil. */
    fun removeFromFolder(pkg: String) = customize { c ->
        val base = c.pinned.ifEmpty { design?.homeApps ?: emptyList() }
        c.copy(folders = com.plume.launcher.engine.FolderOps.remove(c.folders, pkg), pinned = if (pkg in base) base else base + pkg)
    }

    fun renameFolder(id: String, name: String) = customize { c -> c.copy(folders = com.plume.launcher.engine.FolderOps.rename(c.folders, id, name)) }

    /** Supprime le dossier ; ses apps reviennent sur l'accueil. */
    fun deleteFolder(id: String) = customize { c ->
        val apps = c.folders.firstOrNull { it.id == id }?.apps.orEmpty()
        val base = c.pinned.ifEmpty { design?.homeApps ?: emptyList() }
        c.copy(folders = com.plume.launcher.engine.FolderOps.delete(c.folders, id), pinned = (base + apps).distinct())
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

    val byPackage: Map<String, InstalledApp> get() = installed.associateBy { it.entry.packageName }

    init {
        loadImages()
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
        refresh()
    }

    /** Recharge les apps, les statistiques et régénère le design. */
    fun refresh() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            val (list, snap) = withContext(Dispatchers.Default) {
                loadAppsWithPack() to usageRepo.snapshot()
            }
            installed = list
            usage = snap
            hasUsagePermission = usageRepo.hasPermission()
            rebuildDesign()
            loading = false
        }
    }

    fun onResume() {
        val had = hasUsagePermission
        hasUsagePermission = usageRepo.hasPermission()
        if (had != hasUsagePermission) refresh()
    }

    fun saveAnswers(a: Answers) {
        answers = a
        prefs.saveAnswers(a)
        onboarded = true
        rebuildDesign()
    }

    fun setWallpaper(w: com.plume.launcher.model.WallpaperStyle) = saveAnswers(answers.copy(wallpaper = w))

    /** Importe une photo, l'analyse et génère le design adapté. [persist] = false pendant le questionnaire. */
    fun importPhoto(uri: android.net.Uri, persist: Boolean = true, onDone: () -> Unit = {}) {
        importingPhoto = true
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { photos.import(uri) }.onFailure { android.util.Log.e("Plume", "import photo", it) }.getOrNull()
            }
            if (res != null) {
                photo = res.first.asImageBitmap()
                photoAnalysis = res.second
                prefs.photoAnalysis = res.second.serialize()
                if (persist) setWallpaper(com.plume.launcher.model.WallpaperStyle.PHOTO) else rebuildDesign()
                onDone()
            }
            importingPhoto = false
        }
    }

    fun setPhotoLayout(on: Boolean) = saveAnswers(answers.copy(photoLayout = on))

    fun restartOnboarding() {
        onboarded = false
    }

    private fun rebuildDesign() {
        design = DesignEngine.build(answers, installed.map { it.entry }, usage, photoAnalysis, custom)
    }
}

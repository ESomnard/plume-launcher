package com.plume.launcher.engine

import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppFolder

/** Opérations sur les dossiers de l'accueil. Une app n'est jamais dans deux dossiers. */
object FolderOps {
    fun newId(): String = "f" + java.lang.Long.toString(System.nanoTime(), 36)

    /** Crée un dossier avec ces apps (retirées de leurs anciens dossiers). */
    fun create(folders: List<AppFolder>, name: String, apps: List<String>, id: String = newId()): List<AppFolder> {
        val pkgs = apps.distinct()
        if (pkgs.isEmpty()) return folders
        return without(folders, pkgs.toSet()) + AppFolder(id, name.trim().ifEmpty { "Dossier" }, pkgs)
    }

    /** Ajoute une app à un dossier existant (et la retire des autres). */
    fun add(folders: List<AppFolder>, id: String, pkg: String): List<AppFolder> {
        if (folders.none { it.id == id }) return folders
        return without(folders, setOf(pkg), keep = id).map { f -> if (f.id == id && pkg !in f.apps) f.copy(apps = f.apps + pkg) else f }
    }

    /** Sort une app de son dossier ; un dossier vide disparaît. */
    fun remove(folders: List<AppFolder>, pkg: String): List<AppFolder> = without(folders, setOf(pkg))

    fun rename(folders: List<AppFolder>, id: String, name: String): List<AppFolder> =
        folders.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }

    /** Supprime le dossier : ses apps retournent simplement sur l'accueil / dans le tiroir. */
    fun delete(folders: List<AppFolder>, id: String): List<AppFolder> = folders.filter { it.id != id }

    fun folderOf(folders: List<AppFolder>, pkg: String): AppFolder? = folders.firstOrNull { pkg in it.apps }

    /** Nom proposé : la catégorie commune des apps, sinon « Dossier ». */
    fun suggestName(categories: List<AppCategory>): String {
        val c = categories.distinct().singleOrNull()
        return if (c == null || c == AppCategory.OTHER) "Dossier" else c.label
    }

    private fun without(folders: List<AppFolder>, pkgs: Set<String>, keep: String? = null): List<AppFolder> =
        folders.map { f -> if (f.id == keep) f else f.copy(apps = f.apps.filter { it !in pkgs }) }.filter { it.apps.isNotEmpty() }
}

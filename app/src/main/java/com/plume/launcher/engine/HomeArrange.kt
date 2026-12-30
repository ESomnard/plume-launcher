package com.plume.launcher.engine

import com.plume.launcher.model.AppFolder

/**
 * Ordre des éléments de l'accueil et du dock pendant un glisser-déposer.
 *
 * Chaque élément est désigné par sa clé : le paquet d'une app, ou
 * « folder:id » pour un dossier. Un élément n'est jamais à deux endroits.
 */
data class HomeArrange(val home: List<String>, val dock: List<String>) {

    /** Tout ce qui est posé sur l'écran, accueil et dock. */
    val all: List<String> get() = home + dock

    /** Pose [key] sur l'accueil à la place [index] (comptée sans l'élément déplacé). */
    fun toHome(key: String, index: Int): HomeArrange = HomeArrange(insert(home, key, index), dock - key)

    /** Pose [key] dans le dock ; null si le dock est plein ou si c'est un dossier. */
    fun toDock(key: String, index: Int, max: Int = DockChoice.MAX): HomeArrange? = when {
        isFolder(key) -> null
        (dock - key).size >= max -> null
        else -> HomeArrange(home - key, insert(dock, key, index))
    }

    fun without(key: String): HomeArrange = HomeArrange(home - key, dock - key)

    /** Réunit [apps] dans [folder], posé à la place de la première : celle sur laquelle on a lâché l'autre. */
    fun grouped(apps: List<String>, folder: String): HomeArrange {
        val others = apps.drop(1).toSet()
        val at = home.filter { it !in others }.indexOf(apps.firstOrNull())
        val rest = apps.fold(this) { a, app -> a.without(app) }
        return rest.toHome(folder, if (at < 0) rest.home.size else at)
    }

    /** Échange avec l'élément voisin ([step] = -1 avant, +1 après) : alternative au glisser pour TalkBack. */
    fun shift(key: String, step: Int): HomeArrange = when (key) {
        in home -> copy(home = insert(home, key, home.indexOf(key) + step))
        in dock -> copy(dock = insert(dock, key, dock.indexOf(key) + step))
        else -> this
    }

    companion object {
        private const val PREFIX = "folder:"

        fun folderKey(id: String): String = PREFIX + id
        fun isFolder(key: String): Boolean = key.startsWith(PREFIX)
        fun folderId(key: String): String? = if (isFolder(key)) key.removePrefix(PREFIX) else null

        private fun insert(list: List<String>, key: String, index: Int): List<String> {
            val rest = list - key
            val i = index.coerceIn(0, rest.size)
            return rest.take(i) + key + rest.drop(i)
        }

        /**
         * Éléments à afficher sur l'accueil, dans l'ordre.
         *
         * @param pinned choix fait à la main (peut contenir des dossiers) ; ignoré si [manual] est faux.
         * @param auto apps proposées quand l'utilisateur n'a rien choisi.
         * @param dock apps du dock ; [dockVisible] faux = le style n'a pas de dock, elles rejoignent l'accueil.
         */
        fun items(
            manual: Boolean,
            pinned: List<String>,
            auto: List<String>,
            dock: List<String>,
            dockVisible: Boolean,
            folders: List<AppFolder>,
            exists: (String) -> Boolean,
        ): List<String> {
            val inFolders = folders.flatMap { it.apps }.toSet()
            val folderKeys = folders.map { folderKey(it.id) }
            fun valid(key: String) = if (isFolder(key)) key in folderKeys else exists(key) && key !in inFolders
            val chosen = pinned.filter { valid(it) && (!dockVisible || it !in dock) }
            val apps = if (manual) chosen else chosen.filter { isFolder(it) } + auto.filter { valid(it) }
            val fromDock = if (dockVisible) emptyList() else dock.filter { valid(it) }
            // Un dossier jamais déplacé reste en tête, comme avant le glisser-déposer.
            val newFolders = folderKeys.filter { it !in chosen }
            return (newFolders + fromDock.filter { it !in chosen } + apps).distinct()
        }
    }
}

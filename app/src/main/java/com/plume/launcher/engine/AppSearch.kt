package com.plume.launcher.engine

import java.text.Normalizer

/**
 * Recherche du tiroir d'apps. Elle ignore les accents et les majuscules
 * (« meteo » trouve Météo), comprend les débuts de mots (« goo map »), les
 * initiales (« gm » → Google Maps) et tolère une faute de frappe.
 */
object AppSearch {

    /** Une app cherchable. [names] = nom affiché puis nom d'origine ; [category] = libellé de sa catégorie. */
    data class Item(val key: String, val names: List<String>, val category: String = "")

    private const val EXACT = 100
    private const val PREFIX = 90
    private const val WORD = 75
    private const val WORDS = 70
    private const val INITIALS = 65
    private const val INSIDE = 50
    private const val TYPO = 30
    private const val CATEGORY = 20

    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    /** Minuscules, sans accents ni ponctuation : « Télé-7 Jours » → « tele 7 jours ». */
    fun normalize(s: String): String {
        val plain = marks.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")
            .replace("œ", "oe").replace("æ", "ae")
        return separators.replace(plain, " ").trim()
    }

    /** Pertinence de [name] pour [query] ; 0 = ne correspond pas. */
    fun score(query: String, name: String): Int = scoreNormalized(normalize(query), normalize(name))

    /** Recherche ponctuelle dans [items] (voir [Index.search]). */
    fun search(query: String, items: List<Item>, usageRank: Map<String, Int> = emptyMap()): List<String> =
        Index(items).search(query, usageRank)

    /** Liste prête à chercher : les noms ne sont préparés qu'une fois, pas à chaque lettre tapée. */
    class Index(items: List<Item>) {
        private class Ready(val key: String, val names: List<String>, val categoryWords: List<String>)

        private val ready = items.map { Ready(it.key, it.names.map(::normalize), normalize(it.category).split(' ')) }

        /**
         * Clés correspondant à [query], de la plus pertinente à la moins pertinente.
         * À pertinence égale, la plus utilisée ([usageRank], 0 = la première) passe devant.
         */
        fun search(query: String, usageRank: Map<String, Int> = emptyMap()): List<String> {
            val q = normalize(query)
            if (q.isEmpty()) return ready.map { it.key }
            return ready.mapNotNull { r ->
                val byName = r.names.maxOfOrNull { scoreNormalized(q, it) } ?: 0
                val best = when {
                    byName > 0 -> byName
                    q.length >= 3 && r.categoryWords.any { it.startsWith(q) } -> CATEGORY
                    else -> 0
                }
                if (best == 0) null else Triple(r.key, best, usageRank[r.key] ?: Int.MAX_VALUE)
            }.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenBy { it.third }).map { it.first }
        }
    }

    private fun scoreNormalized(q: String, n: String): Int {
        if (q.isEmpty() || n.isEmpty()) return 0
        if (n == q) return EXACT
        if (n.startsWith(q)) return PREFIX
        val words = n.split(' ')
        if (words.any { it.startsWith(q) }) return WORD
        // « goo map » : chaque morceau commence un mot, dans l'ordre.
        val parts = q.split(' ')
        if (parts.size > 1 && startWordsInOrder(parts, words)) return WORDS
        if (q.length >= 2 && words.size >= 2 && words.joinToString("") { it.take(1) }.startsWith(q)) return INITIALS
        // Une seule lettre au milieu d'un mot ne dit rien : il en faut au moins deux.
        if (q.length >= 2 && (n.contains(q) || n.replace(" ", "").contains(q.replace(" ", "")))) return INSIDE
        // Moins il y a de fautes, plus l'app est probable.
        return typos(q, words)?.let { TYPO - it } ?: 0
    }

    private fun startWordsInOrder(parts: List<String>, words: List<String>): Boolean {
        var w = 0
        for (p in parts) {
            while (w < words.size && !words[w].startsWith(p)) w++
            if (w == words.size) return false
            w++
        }
        return true
    }

    /** Nombre de fautes au début du mot le plus proche : une permise dès 4 lettres, deux à partir de 8 ; `null` au-delà. */
    private fun typos(q: String, words: List<String>): Int? {
        if (q.length < 4 || ' ' in q) return null
        val max = if (q.length >= 8) 2 else 1
        // La première lettre est presque toujours juste : cela évite les résultats farfelus.
        return words.filter { it.length >= q.length - max && it[0] == q[0] }
            .flatMap { w -> (-max..max).map { d -> distance(q, w.take((q.length + d).coerceIn(1, w.length))) } }
            .filter { it <= max }.minOrNull()
    }

    /** Nombre de fautes entre deux mots (ajout, oubli, remplacement ou inversion de deux lettres voisines). */
    internal fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    /** Lettre de classement d'une app dans l'index A–Z (« # » pour les chiffres et symboles). */
    fun indexLetter(name: String): Char {
        val c = normalize(name).firstOrNull() ?: return '#'
        return if (c in 'a'..'z') c.uppercaseChar() else '#'
    }
}

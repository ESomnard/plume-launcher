package com.plume.launcher.engine

/**
 * Contenu de l'`appfilter.xml` d'un pack d'icônes (format ADW / Nova, celui de
 * presque tous les packs du Play Store) :
 *
 * ```xml
 * <item component="ComponentInfo{com.whatsapp/com.whatsapp.Main}" drawable="whatsapp"/>
 * <calendar component="ComponentInfo{com.agenda/com.agenda.Main}" prefix="agenda_"/>
 * <iconback img1="back"/> <iconmask img1="mask"/> <iconupon img1="upon"/> <scale factor="0.8"/>
 * ```
 *
 * [icons] associe « paquet/activité » au nom du dessin, et [calendars] au début du nom : le jour
 * du mois suit (« agenda_25 »). Les autres champs servent à habiller les applis que le pack ne connaît pas.
 */
data class IconPackFilter(
    val icons: Map<String, String> = emptyMap(),
    val backs: List<String> = emptyList(),
    val mask: String? = null,
    val upon: String? = null,
    val scale: Float = 1f,
    val calendars: Map<String, String> = emptyMap(),
) {
    /** Un pack connaît des milliers d'activités : on ne les parcourt qu'une fois. */
    private val byPackage by lazy { firstOfEachPackage(icons) }
    private val calendarByPackage by lazy { firstOfEachPackage(calendars) }

    private fun firstOfEachPackage(all: Map<String, String>) = HashMap<String, String>().apply {
        all.forEach { (component, value) -> putIfAbsent(component.substringBefore('/'), value) }
    }

    /** Dessin du pack pour cette activité, sinon pour une autre activité du même paquet. */
    fun drawableFor(pkg: String, cls: String): String? = icons["$pkg/$cls"] ?: byPackage[pkg]

    /** Dessin qui montre le jour du mois, si le pack en a un pour cet agenda. */
    fun calendarFor(pkg: String, cls: String, day: Int): String? = (calendars["$pkg/$cls"] ?: calendarByPackage[pkg])?.let { it + day }

    /** Le pack sait habiller les applis inconnues (fond, masque…). */
    val canWrap: Boolean get() = backs.isNotEmpty() || mask != null || upon != null

    companion object {
        /**
         * Construit le filtre à partir des balises lues dans le XML (nom de
         * balise + attributs), sans dépendre d'Android pour pouvoir le tester.
         */
        fun parse(tags: Sequence<Pair<String, Map<String, String>>>): IconPackFilter {
            val icons = LinkedHashMap<String, String>()
            val calendars = LinkedHashMap<String, String>()
            val backs = mutableListOf<String>()
            var mask: String? = null
            var upon: String? = null
            var scale = 1f
            for ((tag, attrs) in tags) {
                when (tag) {
                    "item" -> {
                        val key = componentKey(attrs["component"]) ?: continue
                        val drawable = attrs["drawable"]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                        icons.putIfAbsent(key, drawable)
                    }
                    "calendar" -> {
                        val key = componentKey(attrs["component"]) ?: continue
                        attrs["prefix"]?.trim()?.takeIf { it.isNotEmpty() }?.let { calendars.putIfAbsent(key, it) }
                    }
                    "iconback" -> backs += attrs.entries.filter { it.key.startsWith("img") }
                        .sortedBy { it.key.removePrefix("img").toIntOrNull() ?: 0 }
                        .map { it.value.trim() }.filter { it.isNotEmpty() }
                    "iconmask" -> mask = attrs["img1"]?.trim()?.takeIf { it.isNotEmpty() } ?: mask
                    "iconupon" -> upon = attrs["img1"]?.trim()?.takeIf { it.isNotEmpty() } ?: upon
                    "scale" -> scale = attrs["factor"]?.trim()?.toFloatOrNull()?.takeIf { it in 0.1f..2f } ?: scale
                }
            }
            return IconPackFilter(icons, backs, mask, upon, scale, calendars)
        }

        /**
         * « ComponentInfo{pkg/cls} » → « pkg/cls ». Une activité notée « .Main »
         * est relative à son paquet. Renvoie null si le format est invalide.
         */
        fun componentKey(raw: String?): String? {
            val inner = raw?.trim()?.removePrefix("ComponentInfo{")?.removeSuffix("}")?.trim() ?: return null
            val slash = inner.indexOf('/')
            if (slash <= 0 || slash == inner.length - 1) return null
            val pkg = inner.substring(0, slash).trim()
            var cls = inner.substring(slash + 1).trim()
            if (cls.startsWith(".")) cls = pkg + cls
            if (pkg.isEmpty() || cls.isEmpty()) return null
            return "$pkg/$cls"
        }
    }
}

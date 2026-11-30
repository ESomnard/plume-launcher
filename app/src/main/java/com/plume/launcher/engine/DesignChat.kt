package com.plume.launcher.engine

import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.WallpaperStyle
import java.text.Normalizer

/**
 * Modification de design proposée par le chat (IA ou interprète local).
 * `null` = ne pas toucher à ce réglage.
 */
data class DesignPatch(
    val reply: String = "",
    val layout: HomeLayout? = null,
    val wallpaper: WallpaperStyle? = null,
    val accent: Int? = null,
    val font: FontStyle? = null,
    val iconShape: IconShape? = null,
    val iconSize: Float? = null,
    val showLabels: Boolean? = null,
    val monochrome: Boolean? = null,
    val columns: Int? = null,
    val clock: ClockStyle? = null,
    val clockSize: Float? = null,
    val dock: DockStyle? = null,
    val glass: Float? = null,
    val corner: Int? = null,
    val effects: EffectLevel? = null,
    /** Main utilisée : rapproche horloge, apps et dock du bon pouce. */
    val leftHanded: Boolean? = null,
) {
    val isEmpty get() = copy(reply = "") == DesignPatch()

    /** Applique le patch aux réglages du Studio (valeurs bornées comme dans le Studio). */
    fun applyTo(c: Customization): Customization = c.copy(
        layout = layout ?: c.layout,
        accent = accent ?: c.accent,
        font = font ?: c.font,
        iconShape = iconShape ?: c.iconShape,
        iconSize = iconSize?.coerceIn(0.6f, 1.5f) ?: c.iconSize,
        showLabels = showLabels ?: c.showLabels,
        monochrome = monochrome ?: c.monochrome,
        columns = columns?.coerceIn(3, 7) ?: c.columns,
        clock = clock ?: c.clock,
        clockSize = clockSize?.coerceIn(0.5f, 1.6f) ?: c.clockSize,
        dock = dock ?: c.dock,
        glass = glass?.coerceIn(0.05f, 0.95f) ?: c.glass,
        corner = corner?.coerceIn(0, 40) ?: c.corner,
        effects = effects ?: c.effects,
    )

    /** Résumé lisible de ce qui change, affiché sous la réponse. */
    fun summary(): List<String> = buildList {
        layout?.let { add("Style : ${it.label}") }
        wallpaper?.let { add("Fond : ${it.label}") }
        accent?.let { add("Couleur : #%06X".format(it and 0xFFFFFF)) }
        font?.let { add("Police : ${it.label}") }
        iconShape?.let { add("Icônes : ${it.label}") }
        iconSize?.let { add("Taille icônes : ${(it * 100).toInt()} %") }
        showLabels?.let { add(if (it) "Noms affichés" else "Noms masqués") }
        monochrome?.let { add(if (it) "Monochrome" else "En couleurs") }
        columns?.let { add("$it colonnes") }
        clock?.let { add("Horloge : ${it.label}") }
        clockSize?.let { add("Taille horloge : ${(it * 100).toInt()} %") }
        dock?.let { add("Dock : ${it.label}") }
        glass?.let { add("Opacité cartes : ${(it * 100).toInt()} %") }
        corner?.let { add("Arrondi : $it dp") }
        effects?.let { add("Effets : ${it.label}") }
        leftHanded?.let { add(if (it) "Pour gaucher" else "Pour droitier") }
    }
}

/** Ce que le chat sait du design actuel, pour que l'IA puisse l'ajuster (« plus grand », « encore plus sombre »…). */
fun describeCurrent(c: Customization, wallpaper: WallpaperStyle?): String = buildString {
    append("layout=").append(c.layout?.name ?: "auto")
    append(", wallpaper=").append(wallpaper?.name ?: "auto")
    append(", accent=").append(c.accent?.let { "#%06X".format(it and 0xFFFFFF) } ?: "auto")
    append(", font=").append(c.font?.name ?: "auto")
    append(", iconShape=").append(c.iconShape?.name ?: "auto")
    append(", iconSize=").append(c.iconSize ?: "auto")
    append(", showLabels=").append(c.showLabels ?: "auto")
    append(", monochrome=").append(c.monochrome ?: "auto")
    append(", columns=").append(c.columns ?: "auto")
    append(", clock=").append(c.clock?.name ?: "auto")
    append(", clockSize=").append(c.clockSize ?: "auto")
    append(", dock=").append(c.dock?.name ?: "auto")
    append(", glass=").append(c.glass ?: "auto")
    append(", corner=").append(c.corner ?: "auto")
    append(", effects=").append(c.effects.name)
}

fun describeCurrent(c: Customization, wallpaper: WallpaperStyle?, leftHanded: Boolean): String =
    describeCurrent(c, wallpaper) + ", leftHanded=" + leftHanded

object DesignChat {
    /** Fonds que l'IA peut choisir (PHOTO demande une image, SYSTEM garde celui du téléphone). */
    val aiWallpapers = WallpaperStyle.entries.filter { it != WallpaperStyle.PHOTO }
    val aiLayouts = HomeLayout.entries.filter { it != HomeLayout.FREE }

    val systemPrompt: String = buildString {
        appendLine("Tu es le designer intégré de Plume, un launcher Android. L'utilisateur décrit en quelques mots l'accueil qu'il veut ; tu traduis sa description en réglages concrets, appliqués immédiatement sur son écran.")
        appendLine("Réponds uniquement avec l'objet JSON demandé. Le champ \"reply\" est une phrase courte, chaleureuse, en français et en tutoyant, qui dit ce que tu as changé et pourquoi. Mets null pour tout réglage que tu ne changes pas.")
        appendLine("Quand l'utilisateur demande un ajustement (« plus grand », « moins flashy »), pars du design actuel fourni et ne change que le nécessaire. Pour une nouvelle ambiance, règle tout ce qui contribue à un ensemble cohérent.")
        appendLine("Si la demande ne concerne pas le design de l'accueil, réponds gentiment dans \"reply\" et laisse tout à null.")
        appendLine()
        appendLine("Réglages disponibles :")
        appendLine("- layout : " + aiLayouts.joinToString { "${it.name} (${it.label} : ${it.description})" })
        appendLine("- wallpaper (fond animé) : " + aiWallpapers.joinToString { "${it.name} (${it.label} : ${it.description})" })
        appendLine("- accent : couleur principale au format \"#RRGGBB\"")
        appendLine("- font : " + FontStyle.entries.joinToString { "${it.name} (${it.label})" })
        appendLine("- iconShape : " + IconShape.entries.joinToString { "${it.name} (${it.label})" })
        appendLine("- iconSize : 0.6 à 1.5 (1 = normal)")
        appendLine("- showLabels : afficher le nom des apps (booléen)")
        appendLine("- monochrome : icônes en noir et blanc (booléen)")
        appendLine("- columns : 3 à 7")
        appendLine("- clock : " + ClockStyle.entries.joinToString { "${it.name} (${it.label})" })
        appendLine("- clockSize : 0.5 à 1.6 (1 = normal)")
        appendLine("- dock : " + DockStyle.entries.joinToString { "${it.name} (${it.label})" })
        appendLine("- glass : opacité des cartes, 0.05 (transparent) à 0.95 (opaque)")
        appendLine("- corner : arrondi des cartes en dp, 0 à 40")
        appendLine("- effects : " + EffectLevel.entries.joinToString { "${it.name} (${it.label})" })
        appendLine("- leftHanded : true pour un gaucher (horloge, apps et dock passent du côté du pouce gauche), false pour un droitier")
        appendLine()
        appendLine("Conseils : sur un grand téléphone utilisé à une main, préfère LIST ou TEXT (apps en liste, faciles à atteindre au pouce), des icônes un peu plus grandes, une horloge plus petite qui laisse la place aux apps, et pas de dock éloigné.")
    }

    fun parseColor(s: String?): Int? {
        val hex = s?.trim()?.removePrefix("#") ?: return null
        if (hex.length != 6 || hex.any { it.lowercaseChar() !in "0123456789abcdef" }) return null
        return (0xFF000000 or hex.toLong(16)).toInt()
    }

    inline fun <reified E : Enum<E>> parseEnum(s: String?): E? =
        s?.let { v -> enumValues<E>().firstOrNull { it.name.equals(v.trim(), ignoreCase = true) } }

    // ------------------------------------------------------------ Interprète local (sans IA, hors-ligne)

    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace('’', '\'').replace(Regex("[^a-z0-9']+"), " ")

    private val COLORS = linkedMapOf(
        "turquoise" to 0xFF2EC4B6, "cyan" to 0xFF00E5FF, "bleu" to 0xFF4D96FF, "marine" to 0xFF2952CC,
        "violet" to 0xFF7B5CFF, "mauve" to 0xFFC77DFF, "lavande" to 0xFFB8A6FF, "rose" to 0xFFFF5CAA,
        "rouge" to 0xFFFF4D4D, "orange" to 0xFFFF9F43, "jaune" to 0xFFFFD93D, " dore" to 0xFFE8B649,
        " vert" to 0xFF6BCB77, "fluo" to 0xFF39FF14, "menthe" to 0xFF64FFDA, "blanc" to 0xFFFFFFFF, "gris" to 0xFFB0B0B8,
        "marron" to 0xFFB5793F, "beige" to 0xFFD8C3A5,
    ).mapValues { it.value.toInt() }

    private fun has(t: String, vararg words: String) = words.any { t.contains(it) }

    /**
     * Comprend les descriptions les plus courantes par mots-clés, pour que le
     * chat marche même sans clé d'API ni internet.
     */
    fun interpret(text: String): DesignPatch {
        val t = " " + norm(text) + " "
        var p = DesignPatch()

        // Ambiances complètes d'abord, puis les réglages précis les affinent.
        when {
            has(t, "hacker", "terminal", "matrix", "geek", "code") -> p = p.copy(layout = HomeLayout.TERMINAL, font = FontStyle.MONO, clock = ClockStyle.TERMINAL, accent = 0xFF39FF14.toInt(), monochrome = true, wallpaper = WallpaperStyle.CONSTELLATION)
            has(t, "nothing", "dot matrix", "points") -> p = p.copy(layout = HomeLayout.DOTS, font = FontStyle.MONO, clock = ClockStyle.DOTS, accent = 0xFFFF3B30.toInt(), monochrome = true)
            has(t, "bento", "mosaique", "grille de cartes") -> p = p.copy(layout = HomeLayout.BENTO, iconShape = IconShape.SQUIRCLE, corner = 28)
            has(t, "tuile", "windows", "metro") -> p = p.copy(layout = HomeLayout.TILES, font = FontStyle.CONDENSED, corner = 0)
            has(t, "orbite", "planete", "tourne", "cercle") -> p = p.copy(layout = HomeLayout.ORBIT, clock = ClockStyle.ANALOG)
            has(t, "zen", "minimal", "epure", "sobre", "simple", "concentr", "sans distraction") -> p = p.copy(layout = if (has(t, "texte", "sans icone")) HomeLayout.TEXT else HomeLayout.LIST, clock = ClockStyle.MINIMAL, effects = EffectLevel.SUBTLE, dock = DockStyle.NONE)
            has(t, "neon", "cyber", "futur", "gamer", "flashy") -> p = p.copy(layout = HomeLayout.GLASS, clock = ClockStyle.NEON, effects = EffectLevel.MAX, wallpaper = WallpaperStyle.SYNTHWAVE)
        }
        if (has(t, "texte", "sans icone")) p = p.copy(layout = HomeLayout.TEXT)

        // Fonds animés
        when {
            has(t, "aurore", "boreal", "nord", "islande") -> p = p.copy(wallpaper = WallpaperStyle.AURORA)
            has(t, "espace", "galaxie", "nebuleuse", "cosmos", "spatial") -> p = p.copy(wallpaper = WallpaperStyle.NEBULA)
            has(t, "retro", "synthwave", "80", "annees 80", "vaporwave") -> p = p.copy(wallpaper = WallpaperStyle.SYNTHWAVE)
            has(t, "ocean", "mer ", "plage", " eau", "vague", "aquatique") -> p = p.copy(wallpaper = WallpaperStyle.OCEAN, accent = p.accent ?: 0xFF00E5FF.toInt())
            has(t, "lave", "feu", "volcan", "chaud", "flamme") -> p = p.copy(wallpaper = WallpaperStyle.LAVA, accent = p.accent ?: 0xFFFF6B35.toInt())
            has(t, "etoile", "constellation", "nuit") -> p = p.copy(wallpaper = WallpaperStyle.CONSTELLATION)
            has(t, "foret", "nature", "automne", "automnal", "bois", "jungle", "plante") -> p = p.copy(wallpaper = WallpaperStyle.AURORA, accent = p.accent ?: if (has(t, "automne", "automnal")) 0xFFE07A2E.toInt() else 0xFF6BCB77.toInt(), font = p.font ?: FontStyle.SERIF)
            has(t, "pastel", "doux", "mignon", "kawaii", "clair", "lumineux") -> p = p.copy(wallpaper = WallpaperStyle.PASTEL, effects = p.effects ?: EffectLevel.SUBTLE)
            has(t, "mon fond", "fond actuel", "fond du telephone") -> p = p.copy(wallpaper = WallpaperStyle.SYSTEM)
        }

        // Couleur
        COLORS.entries.firstOrNull { t.contains(it.key) }?.let { p = p.copy(accent = it.value) }
        if (has(t, "noir et blanc", "monochrome")) p = p.copy(monochrome = true, accent = p.accent ?: 0xFFFFFFFF.toInt())
        if (has(t, "en couleur", "colore", "multicolore")) p = p.copy(monochrome = false)

        // Police
        when {
            has(t, "elegant", "chic", "luxe", "classe", "serif") -> p = p.copy(font = FontStyle.SERIF)
            has(t, "manuscrit", "cursive", "ecrit a la main", "poetique") -> p = p.copy(font = FontStyle.CURSIVE)
            has(t, "machine a ecrire", " mono ", "monospace") -> p = p.copy(font = FontStyle.MONO)
            has(t, "condense", "etroit") -> p = p.copy(font = FontStyle.CONDENSED)
        }

        // Icônes
        when {
            has(t, "icones rondes", "icone ronde", " rond ", " ronds ", " rondes ") -> p = p.copy(iconShape = IconShape.CIRCLE)
            has(t, "carre") -> p = p.copy(iconShape = IconShape.SQUARE)
            has(t, "goutte") -> p = p.copy(iconShape = IconShape.DROP)
            has(t, "squircle", "arrondi") -> p = p.copy(iconShape = IconShape.SQUIRCLE)
        }
        if (has(t, "grosses icones", "grandes icones", "icones plus grandes", "plus gros", "plus grand")) p = p.copy(iconSize = 1.3f)
        if (has(t, "petites icones", "icones plus petites", "plus petit")) p = p.copy(iconSize = 0.8f)
        if (has(t, "sans nom", "sans les noms", "cache les noms", "pas de nom")) p = p.copy(showLabels = false)
        if (has(t, "avec les noms", "affiche les noms")) p = p.copy(showLabels = true)

        // Horloge
        when {
            has(t, "aiguille", "analogique") -> p = p.copy(clock = ClockStyle.ANALOG)
            has(t, "grosse horloge", "grande horloge", "horloge enorme") -> p = p.copy(clock = p.clock ?: ClockStyle.BOLD, clockSize = 1.4f)
            has(t, "petite horloge", "horloge discrete") -> p = p.copy(clock = ClockStyle.MINIMAL, clockSize = 0.7f)
        }

        // Dock, cartes, effets
        when {
            has(t, "sans dock", "pas de dock", "enleve le dock") -> p = p.copy(dock = DockStyle.NONE)
            has(t, "dock pilule") -> p = p.copy(dock = DockStyle.PILL)
            has(t, "dock en verre", "verre", "glass", "transparent") -> p = p.copy(dock = p.dock ?: DockStyle.GLASS, glass = 0.2f)
        }
        if (has(t, "opaque")) p = p.copy(glass = 0.85f)
        if (has(t, "angles droits", "anguleux", "carre ")) p = p.copy(corner = p.corner ?: 0)
        if (has(t, "tres arrondi", "tout rond")) p = p.copy(corner = 36)
        when {
            has(t, "aucun effet", "sans effet", "pas d'effet", "pas d'animation", "economie") -> p = p.copy(effects = EffectLevel.OFF)
            has(t, "calme", "discret", "subtil") -> p = p.copy(effects = EffectLevel.SUBTLE)
            has(t, "anime", "wow", "dynamique", "effets a fond") -> p = p.copy(effects = EffectLevel.MAX)
        }
        if (has(t, "gaucher", "gauchere", "main gauche")) p = p.copy(leftHanded = true)
        if (has(t, "droitier", "droitiere", "main droite")) p = p.copy(leftHanded = false)
        if (has(t, "grand telephone", "grand ecran", "une main", "un main", "pouce", "difficile a atteindre", "trop haut")) {
            p = p.copy(layout = p.layout ?: HomeLayout.LIST, iconSize = p.iconSize ?: 1.15f, clockSize = p.clockSize ?: 0.8f, columns = p.columns ?: 4)
        }
        Regex("(\\d)\\s*colonnes").find(t)?.let { p = p.copy(columns = it.groupValues[1].toInt()) }

        val reply = if (p.isEmpty)
            "Je n'ai pas bien compris 🤔 Essaie par exemple « style hacker vert », « zen et épuré », « océan avec icônes rondes » ou « néon rétro années 80 ». Pour des demandes plus libres, ajoute une clé d'API Claude (⚙ du chat)."
        else "C'est fait ✨ Regarde ton accueil ! Dis-moi si tu veux ajuster quelque chose."
        return p.copy(reply = reply)
    }
}

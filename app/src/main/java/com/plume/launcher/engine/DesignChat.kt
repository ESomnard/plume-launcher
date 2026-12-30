package com.plume.launcher.engine

import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconColors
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
    val iconColors: IconColors? = null,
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

    /** Valeurs ramenées dans les limites du Studio : ce qui est annoncé est exactement ce qui est appliqué. */
    fun bounded() = copy(
        iconSize = iconSize?.coerceIn(0.6f, 1.5f),
        columns = columns?.coerceIn(3, 7),
        clockSize = clockSize?.coerceIn(0.5f, 1.6f),
        glass = glass?.coerceIn(0.05f, 0.95f),
        corner = corner?.coerceIn(0, 40),
    )

    /** Pose le patch, déjà [bounded], sur les réglages du Studio. */
    fun applyTo(c: Customization): Customization = c.copy(
        layout = layout ?: c.layout,
        accent = accent ?: c.accent,
        font = font ?: c.font,
        iconShape = iconShape ?: c.iconShape,
        iconSize = iconSize ?: c.iconSize,
        showLabels = showLabels ?: c.showLabels,
        iconColors = iconColors ?: c.iconColors,
        columns = columns ?: c.columns,
        clock = clock ?: c.clock,
        clockSize = clockSize ?: c.clockSize,
        dock = dock ?: c.dock,
        glass = glass ?: c.glass,
        corner = corner ?: c.corner,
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
        iconColors?.let { add("Couleurs des icônes : ${it.label.lowercase()}") }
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
    append(", iconColors=").append(c.iconColors?.name ?: "auto")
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
        appendLine("- iconColors (couleurs des icônes) : " + IconColors.entries.joinToString { "${it.name} (${it.label})" })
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

    /** Minuscules, sans accents ni ponctuation ; les virgules et points deviennent « , » pour séparer les idées. */
    private fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[,;.!?:\n]+"), " , ").replace(Regex("[^a-z0-9,]+"), " ").trim()

    /**
     * Texte où l'on cherche des mots entiers (« aimer » ne contient pas « mer »).
     * Un motif fini par « * » accepte toutes les terminaisons (« epure* »).
     */
    private class Words(val text: String) {
        fun has(vararg patterns: String) = patterns.any { p -> if (p.endsWith("*")) " " + p.dropLast(1) in text else " $p " in text }
        fun find(regex: String) = Regex(regex).find(text)
        fun without(regex: String) = Words(text.replace(Regex(regex), " "))
    }

    /** « sans néon », « pas de bleu », « moins de couleurs »… : ce qui suit n'est pas demandé. */
    private const val NEGATION = "(?<= )(sans|pas|plus (?=d |de )|moins|trop|enleve|enlever|retire|retirer|supprime|supprimer|deteste|evite)\\s*(de |d |trop |du |des |le |la |les |l |mon |ma |mes )*[a-z0-9]+"

    private val COLORS = linkedMapOf(
        "turquoise*" to 0xFF2EC4B6, "cyan" to 0xFF00E5FF, "bleu marine" to 0xFF2952CC, "marine" to 0xFF2952CC, "bleu*" to 0xFF4D96FF,
        "violet*" to 0xFF7B5CFF, "mauve*" to 0xFFC77DFF, "lavande" to 0xFFB8A6FF, "rose*" to 0xFFFF5CAA,
        "bordeaux" to 0xFFB3364E, "rouge*" to 0xFFFF4D4D, "corail" to 0xFFFF7F6B, "saumon" to 0xFFFF9B85, "orange*" to 0xFFFF9F43, "jaune*" to 0xFFFFD93D,
        "dore*" to 0xFFE8B649, "or" to 0xFFE8B649, "vert fluo" to 0xFF39FF14, "fluo" to 0xFF39FF14, "menthe" to 0xFF64FFDA, "kaki" to 0xFF9AA35B,
        "vert" to 0xFF6BCB77, "verte" to 0xFF6BCB77, "verts" to 0xFF6BCB77, "vertes" to 0xFF6BCB77,
        "blanc*" to 0xFFFFFFFF, "gris*" to 0xFFB0B0B8, "marron" to 0xFFB5793F, "beige*" to 0xFFD8C3A5,
    ).mapValues { it.value.toInt() }

    /** Couleur demandée, éclaircie ou assombrie par « clair » ou « foncé ». */
    private fun color(w: Words): Int? {
        val (word, base) = COLORS.entries.firstOrNull { w.has(it.key) } ?: return null
        val stem = word.removeSuffix("*")
        val tone = w.find(" $stem[a-z]* (tres )?(clair|pale|pastel|fonce|sombre|nuit)")?.groupValues?.get(2) ?: return base
        val hsv = ColorUtils.toHsv(base)
        return if (tone == "clair" || tone == "pale" || tone == "pastel") ColorUtils.fromHsv(hsv[0], hsv[1] * 0.55f, 1f)
        else ColorUtils.fromHsv(hsv[0], minOf(1f, hsv[1] * 1.15f), hsv[2] * 0.65f)
    }

    private val COUNTS = mapOf("trois" to 3, "quatre" to 4, "cinq" to 5, "six" to 6, "sept" to 7)

    /** Réglages chiffrés affichés en ce moment, pour comprendre « plus grand » ou « moins opaque ». */
    data class Now(val iconSize: Float = 1f, val clockSize: Float = 1f, val glass: Float = 0.42f, val corner: Int = 18, val columns: Int = 4)

    /**
     * Comprend les descriptions les plus courantes par mots-clés, pour que le
     * chat marche même sans clé d'API ni internet.
     */
    fun interpret(text: String, now: Now = Now()): DesignPatch {
        val all = Words(" " + norm(text) + " ")
        // « plus grand », « moins opaque » se lisent dans [all] ; les envies dans [want], sans ce qui est refusé.
        val want = all.without(NEGATION)
        if (want.has("surprise*", "surprend*", "au hasard", "hasard", "etonne moi", "ce que tu veux", "comme tu veux")) {
            return Themes.all.random().let { it.patch.copy(reply = "Surprise ! Voilà « ${it.label} » ${it.emoji} Redemande-moi si tu en veux un autre.") }
        }
        var p = DesignPatch()

        // Ambiances complètes d'abord, puis les réglages précis les affinent.
        val iconsInCircle = all.find(" (icones?|applis?|apps?) [a-z ]{0,20}(cercles?|rondes?|ronds?) ") != null
        when {
            want.has("hacker*", "terminal", "matrix", "geek*", "codeur*", "codeuse*", "programmeur*", "developpeur*", "ligne de commande") ->
                p = p.copy(layout = HomeLayout.TERMINAL, font = FontStyle.MONO, clock = ClockStyle.TERMINAL, accent = 0xFF39FF14.toInt(), iconColors = IconColors.TINTED, wallpaper = WallpaperStyle.CONSTELLATION)
            want.has("nothing", "dot matrix", "en points", "a points", "matrice de points", "pointille*") ->
                p = p.copy(layout = HomeLayout.DOTS, font = FontStyle.MONO, clock = ClockStyle.DOTS, accent = 0xFFFF3B30.toInt(), iconColors = IconColors.GRAY)
            want.has("bento", "mosaique*", "grille de cartes") -> p = p.copy(layout = HomeLayout.BENTO, iconShape = IconShape.SQUIRCLE, corner = 28)
            want.has("tuile*", "windows", "metro") -> p = p.copy(layout = HomeLayout.TILES, font = FontStyle.CONDENSED, corner = 0)
            want.has("orbite*", "planete*", "tournent", "qui tourne*", "tourner", "autour de l horloge") || (!iconsInCircle && want.has("en cercle")) ->
                p = p.copy(layout = HomeLayout.ORBIT, clock = ClockStyle.ANALOG)
            want.has("zen", "minimal*", "epure*", "sobre*", "simple", "simples", "simplicite", "concentr*") || all.has("sans distraction*", "moins de distraction*") ->
                p = p.copy(layout = HomeLayout.LIST, clock = ClockStyle.MINIMAL, effects = EffectLevel.SUBTLE, dock = DockStyle.NONE)
            want.has("neon*", "cyber*", "futur*", "gamer*", "gaming", "flashy", "arcade") ->
                p = p.copy(layout = HomeLayout.GLASS, clock = ClockStyle.NEON, effects = EffectLevel.MAX, wallpaper = WallpaperStyle.SYNTHWAVE)
        }
        if (want.has("en liste", "une liste", "niagara")) p = p.copy(layout = HomeLayout.LIST)
        if (want.has("texte pur", "que du texte", "juste du texte", "seulement du texte", "uniquement du texte", "en texte", "mode texte") ||
            all.has("sans icone", "sans icones", "pas d icone", "pas d icones", "sans aucune icone")
        ) p = p.copy(layout = HomeLayout.TEXT)

        // Fonds animés
        when {
            want.has("aurore*", "boreal*", "nord", "islande") -> p = p.copy(wallpaper = WallpaperStyle.AURORA)
            want.has("espace", "galaxie*", "nebuleuse*", "cosmos", "cosmique", "spatial*", "univers") -> p = p.copy(wallpaper = WallpaperStyle.NEBULA)
            want.has("retro*", "synthwave", "80", "80s", "vaporwave") -> p = p.copy(wallpaper = WallpaperStyle.SYNTHWAVE)
            want.has("ocean*", "mer", "plage*", "eau", "vague", "vagues", "aquatique*", "marin", "sous marin") ->
                p = p.copy(wallpaper = WallpaperStyle.OCEAN, accent = p.accent ?: 0xFF00E5FF.toInt())
            want.has("lave", "feu", "volcan*", "chaud", "chaude", "chaudes", "chauds", "flamme*") ->
                p = p.copy(wallpaper = WallpaperStyle.LAVA, accent = p.accent ?: 0xFFFF6B35.toInt())
            want.has("etoile*", "constellation*", "nuit", "nocturne") && color(want) == null -> p = p.copy(wallpaper = WallpaperStyle.CONSTELLATION)
            want.has("foret*", "nature", "automne", "automnal*", "bois", "jungle", "plante*", "feuille*") -> p = p.copy(
                wallpaper = WallpaperStyle.AURORA,
                accent = p.accent ?: if (want.has("automne", "automnal*")) 0xFFE07A2E.toInt() else 0xFF6BCB77.toInt(),
                font = p.font ?: FontStyle.SERIF,
            )
            want.has("doux", "douce", "douces", "mignon*", "kawaii", "lumineux", "lumineuse") || (color(want) == null && want.has("pastel*", "clair", "claire", "clairs")) ->
                p = p.copy(wallpaper = WallpaperStyle.PASTEL, effects = p.effects ?: EffectLevel.SUBTLE)
            want.has("mon fond", "fond actuel", "fond du telephone") -> p = p.copy(wallpaper = WallpaperStyle.SYSTEM)
            p.wallpaper == null && color(want) == null && want.has("sombre", "sombres", "noir", "noire", "dark") && !want.has("noir et blanc") ->
                p = p.copy(wallpaper = WallpaperStyle.CONSTELLATION)
        }

        // Couleur
        if (!want.has("noir et blanc")) color(want)?.let { p = p.copy(accent = it) }
        if (want.has("noir et blanc", "monochrome*")) p = p.copy(iconColors = IconColors.GRAY, accent = p.accent ?: 0xFFFFFFFF.toInt())
        if (want.has("assorti*", "couleur du theme", "couleurs du theme") || want.find(" (icones?|applis?|apps?) [a-z ]{0,20}teinte(e|es|s)? ") != null) {
            p = p.copy(iconColors = IconColors.TINTED)
        }
        if (want.has("en couleur", "en couleurs", "colore*", "multicolore*")) p = p.copy(iconColors = IconColors.ORIGINAL)

        // Police
        when {
            want.has("elegant*", "chic", "luxe", "luxueux", "classe", "serif") -> p = p.copy(font = FontStyle.SERIF)
            want.has("manuscrit*", "cursive*", "ecrit a la main", "ecriture a la main", "poetique*") -> p = p.copy(font = FontStyle.CURSIVE)
            want.has("machine a ecrire", "mono", "monospace") -> p = p.copy(font = FontStyle.MONO)
            want.has("condense*", "etroit*") -> p = p.copy(font = FontStyle.CONDENSED)
        }

        // Icônes
        when {
            iconsInCircle || want.has("rond", "ronds", "ronde", "rondes") -> p = p.copy(iconShape = IconShape.CIRCLE)
            want.has("carre", "carres", "carree", "carrees") -> p = p.copy(iconShape = IconShape.SQUARE)
            want.has("goutte*") -> p = p.copy(iconShape = IconShape.DROP)
            want.has("squircle*") || want.find(" icones? [a-z ]{0,12}arrondi") != null -> p = p.copy(iconShape = IconShape.SQUIRCLE)
        }
        p = resize(p, all, now)
        if (all.has("sans nom", "sans noms", "sans les noms", "cache les noms", "masque les noms", "enleve les noms", "pas de nom", "pas de noms")) p = p.copy(showLabels = false)
        if (want.has("avec les noms", "affiche les noms", "montre les noms", "noms des applis", "noms des apps")) p = p.copy(showLabels = p.showLabels ?: true)

        // Horloge
        if (want.has("aiguille*", "analogique")) p = p.copy(clock = ClockStyle.ANALOG)
        else if (want.has("horloge discrete")) p = p.copy(clock = ClockStyle.MINIMAL, clockSize = 0.7f)

        // Dock, cartes, effets
        when {
            all.has("sans dock", "sans le dock", "pas de dock", "enleve le dock", "retire le dock", "supprime le dock") -> p = p.copy(dock = DockStyle.NONE)
            want.has("dock pilule", "dock en pilule") -> p = p.copy(dock = DockStyle.PILL)
            want.has("dock barre", "dock en barre") -> p = p.copy(dock = DockStyle.BAR)
            want.has("verre", "glass", "vitre") -> p = p.copy(dock = p.dock ?: DockStyle.GLASS, glass = 0.2f)
        }
        when {
            all.has("plus transparent*", "moins opaque*") -> p = p.copy(glass = now.glass - 0.15f)
            all.has("plus opaque*", "moins transparent*") -> p = p.copy(glass = now.glass + 0.2f)
            want.has("transparent*") -> p = p.copy(glass = 0.2f)
            want.has("opaque*") -> p = p.copy(glass = 0.85f)
        }
        when {
            want.has("angles droits", "anguleux", "anguleuse*") || want.find(" cartes? [a-z ]{0,12}carree?s?") != null -> p = p.copy(corner = p.corner ?: 0)
            want.has("tres arrondi*", "tout rond", "bien arrondi*") -> p = p.copy(corner = 36)
            all.has("plus arrondi*", "plus ronde", "plus rondes") -> p = p.copy(corner = now.corner + 10)
            all.has("moins arrondi*") -> p = p.copy(corner = now.corner - 10)
        }
        when {
            all.has("aucun effet", "sans effet", "sans effets", "sans les effets", "pas d effet", "pas d effets", "sans animation*", "pas d animation*", "aucune animation", "economie", "economiser la batterie") ->
                p = p.copy(effects = EffectLevel.OFF)
            want.has("calme*", "discret*", "discrete*", "subtil*") || all.has("moins d effet*", "moins d animation*", "moins flashy") -> p = p.copy(effects = EffectLevel.SUBTLE)
            want.has("anime", "animee", "animes", "animees", "animation*", "wow", "dynamique*", "effets a fond", "plein d effets") || all.has("plus d effets", "plus d animations") ->
                p = p.copy(effects = EffectLevel.MAX)
        }

        // Une main
        if (want.has("gaucher*", "main gauche", "pouce gauche")) p = p.copy(leftHanded = true)
        if (want.has("droitier*", "main droite", "pouce droit")) p = p.copy(leftHanded = false)
        if (want.has("grand telephone", "gros telephone", "grand ecran", "une main", "d une seule main", "une seule main", "pouce", "difficile a atteindre", "dur a atteindre", "trop haut")) {
            p = p.copy(layout = p.layout ?: HomeLayout.LIST, iconSize = p.iconSize ?: 1.15f, clockSize = p.clockSize ?: 0.8f, columns = p.columns ?: 4)
        }
        want.find(" ([3-7]|trois|quatre|cinq|six|sept) (colonnes|(icones|applis|apps|applications) par ligne) ")?.let { m ->
            p = p.copy(columns = m.groupValues[1].let { COUNTS[it] ?: it.toInt() })
        }
        if (all.find(" (plus de colonnes|colonnes? (de|en) plus|plus d (icones|applis|apps|applications) par ligne) ") != null) p = p.copy(columns = now.columns + 1)
        if (all.find(" (moins de colonnes|colonnes? (de|en) moins|moins d (icones|applis|apps|applications) par ligne) ") != null) p = p.copy(columns = now.columns - 1)

        val reply = if (p.isEmpty)
            "Je n'ai pas bien compris 🤔 Essaie par exemple « style hacker vert », « zen et épuré », « océan avec icônes rondes », « horloge plus grande » ou « surprends-moi ». Pour des demandes plus libres, ajoute une clé d'API Claude (⚙ du chat)."
        else "C'est fait ✨ Regarde ton accueil ! Dis-moi si tu veux ajuster quelque chose."
        return p.copy(reply = reply)
    }

    /** « Plus grand », « énorme », « petites »… : s'applique à l'horloge si on parle d'elle juste avant ou après, sinon aux icônes. */
    private fun resize(patch: DesignPatch, all: Words, now: Now): DesignPatch {
        var p = patch
        val size = Regex(" (beaucoup |un peu )?(plus |trop |moins )?(grande?s?|grosse?s?|gros|enormes?|geante?s?|petite?s?|agrandi[a-z]*|reduis|reduire|retreci[a-z]*) ")
        for (part in all.text.split(',')) for (idea in " $part ".split(" et ", " mais ", " avec ")) {
            val clause = " $idea "
            // « grand téléphone », « grand écran » : ce n'est pas une demande de taille.
            if (Regex(" (grande?|gros) (telephone|ecran) ").containsMatchIn(clause)) continue
            val m = size.find(clause) ?: continue
            val strong = m.groupValues[1].startsWith("beaucoup")
            val adjective = m.groupValues[3]
            val big = adjective.startsWith("grand") || adjective.startsWith("gros") || adjective.startsWith("enorme") || adjective.startsWith("geant") || adjective.startsWith("agrandi")
            // « trop grand » et « moins grand » veulent dire « plus petit ».
            val up = if (m.groupValues[2] == "trop " || m.groupValues[2] == "moins ") !big else big
            val relative = m.groupValues[2].isNotEmpty() || adjective.startsWith("agrandi") || adjective.startsWith("redui") || adjective.startsWith("retreci")
            val factor = if (up) (if (strong) 1.4f else 1.2f) else (if (strong) 0.65f else 0.8f)
            p = when {
                Regex(" (horloge|heure|montre) ").containsMatchIn(clause) -> p.copy(
                    clock = if (relative || !up) p.clock else p.clock ?: ClockStyle.BOLD,
                    clockSize = if (relative) now.clockSize * factor else if (up) 1.4f else 0.7f,
                )
                else -> p.copy(iconSize = if (relative) now.iconSize * factor else if (up) 1.3f else 0.8f)
            }
        }
        return p
    }
}

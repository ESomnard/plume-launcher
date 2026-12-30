package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconColors
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.Interest
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.PhotoAnalysis
import com.plume.launcher.model.Style
import com.plume.launcher.model.ThemeMode
import com.plume.launcher.model.UsageSnapshot
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType

/**
 * Le cœur « intelligent » du launcher : à partir des réponses au questionnaire,
 * de la liste des apps installées et des statistiques d'utilisation, il génère
 * le design (couleur, densité, dock, apps d'accueil, widgets) et explique ses choix.
 */
object DesignEngine {

    private val DISTRACTING = setOf(AppCategory.SOCIAL, AppCategory.GAME)
    private const val DEFAULT_ACCENT = 0xFF6C63FF.toInt()

    /** À partir de cette hauteur, le pouce n'atteint plus le haut de l'écran. */
    const val TALL_SCREEN_DP = 820

    /** Nombre d'apps choisies d'office dans le style texte. */
    private const val TEXT_APPS = 9

    fun build(
        answers: Answers,
        allApps: List<AppEntry>,
        usage: UsageSnapshot,
        photo: PhotoAnalysis? = null,
        custom: Customization = Customization(),
        /** Hauteur de l'écran en dp (0 = inconnue) : décide du mode une main. */
        screenHeightDp: Int = 0,
    ): LauncherDesign {
        val insights = mutableListOf<String>()
        // Les apps masquées à la main disparaissent de partout (accueil, dock, tiroir).
        val apps = allApps.filter { it.packageName !in custom.hidden }
        val byPkg = apps.associateBy { it.packageName }
        val ranking = rank(answers, apps, usage)

        // --- Style de launcher -------------------------------------------------------
        val (recLayout, layoutReason) = recommendLayout(answers)
        // Une photo avec icônes « selon l'image » appelle le style verre, qui sait les poser librement.
        val photoComposition = answers.wallpaper == WallpaperStyle.PHOTO && photo != null && answers.photoLayout
        val homeLayout = custom.layout ?: if (photoComposition) HomeLayout.GLASS else recLayout
        if (custom.layout == null || custom.layout == recLayout) {
            insights += "Style de launcher « ${recLayout.label} » (façon ${recLayout.inspiration}) : $layoutReason."
        } else {
            insights += "Style choisi : « ${homeLayout.label} », façon ${homeLayout.inspiration}."
        }

        // --- Analyse générale -------------------------------------------------
        val counts = apps.groupingBy { it.category }.eachCount()
        val topCats = counts.entries
            .filter { it.key != AppCategory.OTHER && it.key != AppCategory.TOOLS }
            .sortedByDescending { it.value }
            .take(3)
        if (apps.isNotEmpty()) {
            val detail = topCats.joinToString(", ") { "${it.key.label.lowercase()} (${it.value})" }
            insights += "J'ai trouvé ${apps.size} applications" +
                if (detail.isNotEmpty()) ", surtout : $detail." else "."
        }

        val hasUsage = !usage.isEmpty
        if (hasUsage) {
            val top = ranking.firstOrNull()?.let { byPkg[it] }
            val topMs = top?.let { usage.totalMs[it.packageName] } ?: 0L
            if (top != null && topMs > 0) {
                insights += "Ton app la plus utilisée : ${top.label} (${formatDuration(topMs / usage.days.coerceAtLeast(1))} par jour en moyenne)."
            }
            val dailyMs = dailyAverageMs(usage)
            if (dailyMs >= 60_000) insights += "Temps d'écran moyen : ${formatDuration(dailyMs)} par jour."
            peakHour(usage)?.let { h ->
                val moment = when (h) {
                    in 5..11 -> "plutôt du matin"
                    in 12..17 -> "plutôt de l'après-midi"
                    in 18..22 -> "plutôt du soir"
                    else -> "un oiseau de nuit"
                }
                insights += "Ton pic d'utilisation est vers ${h}h : tu es $moment."
            }
        } else {
            insights += "Sans accès aux statistiques d'utilisation, j'ai classé tes apps selon tes réponses. Autorise l'accès pour un résultat plus précis."
        }

        // --- Couleur ---------------------------------------------------------------
        val favourites = ranking.take(8).mapNotNull { byPkg[it] }
        val weighted = favourites.mapIndexedNotNull { i, app ->
            val c = app.iconColor ?: return@mapIndexedNotNull null
            val w = (usage.totalMs[app.packageName]?.toDouble() ?: 0.0) / 60_000.0 + (8 - i)
            c to w
        }
        val dominant = ColorUtils.weightedDominant(weighted)

        // --- Fond d'écran ----------------------------------------------------------
        val (recommended, reason) = recommendWallpaper(answers, apps, usage, dominant)
        // Une photo perso n'est utilisable que si elle a été analysée.
        val wallpaper = answers.wallpaper?.takeIf { it != WallpaperStyle.PHOTO || photo != null } ?: recommended
        val usePhoto = if (wallpaper == WallpaperStyle.PHOTO) photo else null
        if (usePhoto != null) {
            val p = usePhoto
            insights += "J'ai analysé ta photo : ambiance ${p.mood.label}, image ${if (p.isLight) "claire → texte foncé" else "sombre → texte clair"}, " +
                "${if (p.busyness > 0.4f) "très détaillée → cartes plus opaques" else "plutôt épurée → cartes transparentes"}."
            if (homeLayout.clockFollowsPhoto) insights += "Zone la plus calme en haut ${p.clockAlign.label} : j'y place l'horloge."
            insights += "Effet animé ajouté : ${p.mood.effect}."
        } else if (answers.wallpaper == null || answers.wallpaper == recommended) {
            insights += "Fond d'écran « ${recommended.label} » recommandé : $reason."
        } else {
            insights += "Fond d'écran choisi : « ${wallpaper.label} » (je t'aurais conseillé « ${recommended.label} »)."
        }
        val dark: Boolean? = if (usePhoto != null) !usePhoto.isLight else wallpaper.dark ?: when (answers.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> null
        }
        val wpPalette = usePhoto?.palette ?: wallpaper.palette
        val base = if (usePhoto != null) usePhoto.palette.first() else if (wallpaper.palette.isNotEmpty()) closestByHue(wallpaper.palette, dominant) else dominant ?: DEFAULT_ACCENT
        val styled = when (answers.style) {
            Style.AUTO -> base
            Style.COLORFUL, Style.ELEGANT -> if (wpPalette.isNotEmpty()) base else
                ColorUtils.withSaturation(base, if (answers.style == Style.COLORFUL) 0.85f else 0.35f)
            Style.MINIMAL -> ColorUtils.withSaturation(base, 0.08f)
        }
        // Certains styles ont leur couleur signature ; une couleur choisie à la main passe avant tout.
        val signature = when (homeLayout) {
            HomeLayout.DOTS -> 0xFFD71921.toInt()
            HomeLayout.TERMINAL -> 0xFF39FF14.toInt()
            else -> null
        }
        val accent = ColorUtils.readableOn(custom.accent ?: signature ?: styled, darkBackground = dark ?: true)
        if (dominant != null && answers.style != Style.MINIMAL && wpPalette.isEmpty()) {
            val src = favourites.firstOrNull { it.iconColor != null }?.label
            insights += "Couleur principale ${ColorUtils.toHex(accent)} inspirée de tes apps favorites" +
                (if (src != null) " (comme $src)." else ".")
        }

        // --- Dock & accueil --------------------------------------------------------
        val density = answers.density
        val columns = (custom.columns ?: density.columns).coerceIn(3, 7)
        val dockSize = if (columns >= 5) 5 else 4
        val eligible = ranking.filter { pkg ->
            !answers.focusMode || byPkg[pkg]?.category !in DISTRACTING
        }
        if (answers.focusMode) {
            insights += "Mode concentration : réseaux sociaux et jeux sont rangés dans le tiroir, pas sur l'accueil."
        }
        // Choix manuels : dock et accueil rangés à la main, sinon automatique.
        val dockPinned = custom.dockPinned.filter { it in byPkg }
        val dock = if (custom.dockManual) dockPinned else dockPinned.ifEmpty { eligible.filter { it !in custom.pinned }.take(dockSize) }
        val dockStyle = custom.dock ?: homeLayout.dock
        // Dossiers : les apps rangées dedans ne sont plus posées seules sur l'accueil.
        val folders = custom.folders.map { f -> f.copy(apps = f.apps.filter { it in byPkg }) }.filter { it.apps.isNotEmpty() }
        val inFolders = folders.flatMap { it.apps }.toSet()
        val homeManual = custom.homeManual || custom.pinned.any { it in byPkg }
        // Le style texte reste court : quelques mots, dock compris, sans rien à faire défiler.
        val room = if (homeLayout == HomeLayout.TEXT) TEXT_APPS - (if (dockStyle == DockStyle.NONE) dock.size else 0) else columns * 2
        val homeItems = HomeArrange.items(
            manual = homeManual,
            pinned = custom.pinned,
            auto = eligible.filter { it !in dock && it !in inFolders }.take((room - folders.size).coerceAtLeast(0)),
            dock = dock,
            dockVisible = dockStyle != DockStyle.NONE,
            folders = folders,
            exists = { it in byPkg },
        )
        val homeApps = homeItems.filter { !HomeArrange.isFolder(it) && it !in dock }

        // --- Une main ----------------------------------------------------------------
        val tall = screenHeightDp >= TALL_SCREEN_DP
        val oneHanded = custom.oneHanded ?: tall
        if (oneHanded && custom.oneHanded == null) {
            insights += "Ton écran est grand : les apps, la recherche et les réglages sont en bas, à portée de ton pouce " +
                (if (answers.leftHanded) "gauche" else "droit") + "."
        }

        // Sur une photo, les icônes peuvent être posées librement pour épouser l'image.
        val layout = if (usePhoto != null && answers.photoLayout && usePhoto.saliency.isNotEmpty() && homeLayout.placesOnPhoto) {
            // Accueil rangé à la main : on pose exactement ces apps-là, sans en ajouter.
            val extra = if (homeManual) emptyList() else eligible.filter { it !in dock && it !in homeApps && it !in inFolders }
            IconLayout.place(usePhoto.saliency, (homeApps + extra).take(10))
        } else null
        if (layout != null && layout.spots.isNotEmpty()) {
            insights += "J'ai posé ${layout.spots.size} icônes ${layout.strategy.label}. Glisse vers la gauche pour tes widgets."
        }

        // --- Widgets ---------------------------------------------------------------
        val widgets = WidgetType.entries.filter { it in answers.widgets }.toMutableList()
        // Ajout automatique : jamais un widget enlevé à la main, ni un que ce style n'affiche pas.
        fun canAdd(w: WidgetType) = w !in widgets && w !in custom.widgetsOff && homeLayout.shows(w)
        val musicApp = ranking.firstOrNull { byPkg[it]?.category == AppCategory.MEDIA }
        if (canAdd(WidgetType.MUSIC) && musicApp != null && ranking.indexOf(musicApp) in 0 until 10 &&
            (hasUsage || com.plume.launcher.model.Interest.MEDIA in answers.interests)
        ) {
            widgets += WidgetType.MUSIC
            insights += if (hasUsage) "Widget Musique ajouté : tu utilises souvent ${byPkg[musicApp]?.label}." else "Widget Musique ajouté, puisque tu aimes la musique."
        }
        val heavyUse = hasUsage && dailyAverageMs(usage) > 3 * 3_600_000L
        if (canAdd(WidgetType.SCREEN_TIME) && (answers.focusMode || heavyUse)) {
            widgets += WidgetType.SCREEN_TIME
            insights += "Widget Temps d'écran ajouté pour t'aider à garder un œil sur ton utilisation."
        }
        if (canAdd(WidgetType.SUGGESTIONS) && hasUsage && apps.size > 40) {
            widgets += WidgetType.SUGGESTIONS
            insights += "Tu as beaucoup d'apps : j'ajoute des suggestions selon l'heure."
        }
        // L'horloge en tête, puis l'ordre choisi à la main, puis l'ordre habituel.
        val ordered = WidgetType.entries.filter { it in widgets }.sortedBy { w ->
            if (w == WidgetType.CLOCK) -1 else custom.widgetOrder.indexOf(w).takeIf { it >= 0 } ?: custom.widgetOrder.size
        }

        val drawerCats = counts.entries
            .sortedWith(compareBy<Map.Entry<AppCategory, Int>> { it.key == AppCategory.OTHER }.thenByDescending { it.value })
            .map { it.key }

        return LauncherDesign(
            accent = accent,
            dark = dark,
            columns = columns,
            iconScale = custom.iconSize ?: density.iconScale,
            leftHanded = answers.leftHanded,
            cornerRadius = custom.corner ?: when (answers.style) {
                Style.MINIMAL -> 8
                Style.ELEGANT -> 28
                Style.COLORFUL -> 22
                Style.AUTO -> 18
            },
            colorfulBackground = answers.style == Style.COLORFUL || answers.style == Style.AUTO,
            dockApps = dock,
            homeApps = homeApps,
            homeItems = homeItems,
            oneHanded = oneHanded,
            folders = folders,
            badges = custom.badges,
            widgets = ordered,
            musicApp = musicApp,
            drawerCategories = drawerCats,
            ranking = ranking,
            insights = insights,
            wallpaper = wallpaper,
            recommendedWallpaper = recommended,
            photo = usePhoto,
            iconSpots = layout?.spots ?: emptyList(),
            palette = when {
                custom.accent != null || signature != null -> derivedPalette(accent)
                wpPalette.isNotEmpty() && answers.style != Style.MINIMAL -> listOf(accent) + wpPalette.filter { it != base }.take(2)
                else -> derivedPalette(accent)
            },
            layout = homeLayout,
            recommendedLayout = recLayout,
            font = custom.font ?: homeLayout.font,
            // Un pack d'icônes a son propre dessin : en auto, on ne le recoupe pas.
            iconShape = custom.iconShape ?: if (custom.iconPack != null) IconShape.ORIGINAL else homeLayout.iconShape,
            showLabels = custom.showLabels ?: homeLayout.showLabels,
            iconColors = custom.iconColors ?: if (homeLayout.monochrome) IconColors.GRAY else IconColors.ORIGINAL,
            clock = custom.clock ?: homeLayout.clock,
            clockScale = custom.clockSize ?: 1f,
            dock = dockStyle,
            glass = custom.glass,
            effects = custom.effects,
            labels = custom.renamed,
            hidden = custom.hidden,
        )
    }

    /**
     * « Mon fond actuel » : Plume n'a pas choisi l'image, il s'y adapte. Fond sombre → texte clair, même si le
     * téléphone est en mode clair ; fond clair → comme le téléphone. Les couleurs restent lisibles dans les deux cas.
     */
    fun onPhoneWallpaper(design: LauncherDesign, night: Boolean, wallpaperDark: Boolean?): LauncherDesign {
        if (design.wallpaper != WallpaperStyle.SYSTEM) return design
        val dark = design.dark ?: (night || wallpaperDark == true)
        val veiled = wallpaperDark == !dark
        // Sous un voile, le fond reste moyennement clair : les couleurs doivent s'en détacher davantage.
        fun fit(color: Int) = ColorUtils.readableOn(color, dark, if (veiled) 7.0 else 4.5)
        return design.copy(dark = dark, accent = fit(design.accent), palette = design.palette.map(::fit), veiled = veiled)
    }

    /** Style de launcher conseillé d'après les réponses au questionnaire. */
    fun recommendLayout(answers: Answers): Pair<HomeLayout, String> {
        if (answers.focusMode) return HomeLayout.TEXT to "tu veux moins de distractions, rien de mieux que du texte"
        val score = HashMap<HomeLayout, Int>()
        val why = HashMap<HomeLayout, String>()
        fun add(l: HomeLayout, n: Int, reason: String) {
            score[l] = (score[l] ?: 0) + n
            if (why[l] == null || n >= 3) why[l] = reason
        }
        add(HomeLayout.GLASS, 1, "il en met plein la vue")
        when (answers.style) {
            Style.MINIMAL -> add(HomeLayout.LIST, 3, "tu aimes ce qui est épuré")
            Style.ELEGANT -> { add(HomeLayout.LIST, 2, "sobre et élégant"); add(HomeLayout.DOTS, 1, "graphique et élégant") }
            Style.COLORFUL -> { add(HomeLayout.TILES, 2, "tu veux de la couleur"); add(HomeLayout.GLASS, 1, "tu veux de la couleur") }
            Style.AUTO -> Unit
        }
        for (i in answers.interests) when (i) {
            Interest.WORK -> add(HomeLayout.BENTO, 3, "une mosaïque de cartes, idéale pour s'organiser")
            Interest.GAMES -> add(HomeLayout.GLASS, 2, "ambiance gaming, néons et effets")
            Interest.MEDIA -> add(HomeLayout.ORBIT, 2, "tu vis en musique, place au mouvement")
            Interest.CREATIVE -> add(HomeLayout.TILES, 2, "ton côté créatif aime les grandes tuiles colorées")
            Interest.READING -> add(HomeLayout.TEXT, 2, "tu aimes les mots plus que les icônes")
            Interest.SOCIAL -> add(HomeLayout.GLASS, 1, "tu es très connecté")
            Interest.SPORT -> add(HomeLayout.BENTO, 1, "tes stats d'un coup d'œil")
            Interest.TRAVEL -> add(HomeLayout.ORBIT, 1, "l'esprit voyageur")
        }
        if (answers.density == com.plume.launcher.model.Density.LARGE) add(HomeLayout.LIST, 2, "une grande lisibilité")
        val best = score.entries.sortedWith(compareByDescending<Map.Entry<HomeLayout, Int>> { it.value }.thenBy { it.key.ordinal }).first().key
        return best to (why[best] ?: "il te va bien")
    }

    /** Couleur de la palette la plus proche (en teinte) de la couleur dominante des apps. */
    fun closestByHue(palette: List<Int>, target: Int?): Int {
        if (target == null) return palette.first()
        val th = ColorUtils.toHsv(target)[0]
        return palette.minBy { c ->
            val d = kotlin.math.abs(ColorUtils.toHsv(c)[0] - th)
            minOf(d, 360f - d)
        }
    }

    private fun derivedPalette(accent: Int): List<Int> {
        val hsv = ColorUtils.toHsv(accent)
        return listOf(
            accent,
            ColorUtils.fromHsv(hsv[0] + 40f, hsv[1], hsv[2]),
            ColorUtils.fromHsv(hsv[0] - 40f, hsv[1], hsv[2]),
        )
    }

    /**
     * Choisit le fond d'écran animé qui colle le mieux au profil :
     * centres d'intérêt, style, thème, heure de pointe, apps installées, couleur dominante.
     */
    fun recommendWallpaper(
        answers: Answers,
        apps: List<AppEntry>,
        usage: UsageSnapshot,
        dominant: Int? = null,
    ): Pair<WallpaperStyle, String> {
        if (answers.themeMode == ThemeMode.LIGHT) return WallpaperStyle.PASTEL to "tu préfères les thèmes clairs"
        val score = HashMap<WallpaperStyle, Int>()
        val why = HashMap<WallpaperStyle, String>()
        fun add(w: WallpaperStyle, n: Int, reason: String) {
            score[w] = (score[w] ?: 0) + n
            if ((why[w] == null) || n >= 3) why[w] = reason
        }
        add(WallpaperStyle.AURORA, 1, "il va avec tout")
        for (i in answers.interests) when (i) {
            Interest.GAMES -> add(WallpaperStyle.SYNTHWAVE, 3, "tu aimes les jeux, ambiance arcade")
            Interest.MEDIA -> { add(WallpaperStyle.SYNTHWAVE, 2, "tu vis en musique"); add(WallpaperStyle.LAVA, 1, "tu vis en musique") }
            Interest.CREATIVE -> add(WallpaperStyle.LAVA, 3, "ton côté créatif mérite des couleurs vives")
            Interest.SPORT -> add(WallpaperStyle.OCEAN, 3, "tu es sportif, place à l'énergie de l'océan")
            Interest.TRAVEL -> { add(WallpaperStyle.OCEAN, 2, "tu aimes voyager"); add(WallpaperStyle.AURORA, 1, "tu aimes voyager") }
            Interest.READING -> add(WallpaperStyle.NEBULA, 2, "tu aimes lire et rêver")
            Interest.WORK -> add(WallpaperStyle.CONSTELLATION, 3, "un fond sobre et connecté pour bosser")
            Interest.SOCIAL -> { add(WallpaperStyle.AURORA, 2, "tu es très connecté aux autres"); add(WallpaperStyle.LAVA, 1, "tu es très sociable") }
        }
        when (answers.style) {
            Style.MINIMAL -> add(WallpaperStyle.CONSTELLATION, 2, "tu aimes le minimalisme")
            Style.COLORFUL -> { add(WallpaperStyle.LAVA, 2, "tu veux de la couleur"); add(WallpaperStyle.SYNTHWAVE, 1, "tu veux de la couleur") }
            Style.ELEGANT -> { add(WallpaperStyle.AURORA, 2, "tu aimes l'élégance"); add(WallpaperStyle.NEBULA, 1, "tu aimes l'élégance") }
            Style.AUTO -> if (dominant != null) {
                val match = WallpaperStyle.entries.filter { it.palette.isNotEmpty() && it.dark != false }
                    .minBy { w ->
                        val c = closestByHue(w.palette, dominant)
                        val d = kotlin.math.abs(ColorUtils.toHsv(c)[0] - ColorUtils.toHsv(dominant)[0])
                        minOf(d, 360f - d)
                    }
                add(match, 2, "ses couleurs rappellent celles de tes apps favorites")
            }
        }
        val peak = peakHour(usage)
        if (peak != null && (peak >= 22 || peak < 5)) add(WallpaperStyle.NEBULA, 3, "tu es un oiseau de nuit")
        if (apps.count { it.category == AppCategory.GAME } >= 5) add(WallpaperStyle.SYNTHWAVE, 1, "tu as plein de jeux")
        val best = score.entries.sortedWith(compareByDescending<Map.Entry<WallpaperStyle, Int>> { it.value }.thenBy { it.key.ordinal }).first().key
        return best to (why[best] ?: "il te va bien")
    }

    /** Classe les apps de la plus utile à la moins utile pour cet utilisateur. */
    fun rank(answers: Answers, apps: List<AppEntry>, usage: UsageSnapshot): List<String> {
        val interestCats = answers.interests.flatMap { it.categories }.toSet()
        val hasUsage = !usage.isEmpty
        fun score(app: AppEntry): Double {
            val interest = app.category in interestCats
            val essential = AppCategorizer.essentialRank(app.packageName, app.label)
            return if (hasUsage) {
                val minutes = (usage.totalMs[app.packageName] ?: 0L) / 60_000.0
                minutes + 3.0 * usage.launches(app.packageName) +
                    (if (interest) 10.0 else 0.0) + (if (essential != null) 15.0 else 0.0)
            } else {
                (if (essential != null) 100.0 - essential * 5 else 0.0) + (if (interest) 30.0 else 0.0) +
                    (if (app.category == AppCategory.OTHER || app.category == AppCategory.TOOLS) -5.0 else 0.0)
            }
        }
        // Note calculée une seule fois par app, pas à chaque comparaison du tri.
        return apps.map { it to score(it) }
            .sortedWith(compareByDescending<Pair<AppEntry, Double>> { it.second }.thenBy { it.first.label.lowercase() })
            .map { it.first.packageName }
    }

    /** Apps à suggérer pour une heure donnée (pondère l'heure courante et ses voisines). */
    fun suggestionsFor(
        hour: Int,
        usage: UsageSnapshot,
        ranking: List<String>,
        count: Int = 4,
        exclude: Set<String> = emptySet(),
    ): List<String> {
        val scored = usage.launchesByHour.mapValues { (_, hours) ->
            2 * hours[hour.mod(24)] + hours[(hour - 1).mod(24)] + hours[(hour + 1).mod(24)]
        }.filterValues { it > 0 }
        val byTime = scored.entries.sortedByDescending { it.value }.map { it.key }.filter { it in ranking }
        return (byTime + ranking).distinct().filter { it !in exclude }.take(count)
    }

    fun dailyAverageMs(usage: UsageSnapshot): Long =
        usage.totalMs.values.sum() / usage.days.coerceAtLeast(1)

    fun peakHour(usage: UsageSnapshot): Int? {
        val total = IntArray(24)
        usage.launchesByHour.values.forEach { arr -> for (h in 0 until 24) total[h] += arr[h] }
        val max = total.maxOrNull() ?: 0
        return if (max == 0) null else total.indexOfFirst { it == max }
    }

    fun formatDuration(ms: Long): String {
        val totalMin = ms / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h == 0L -> "$m min"
            m == 0L -> "${h} h"
            else -> "${h} h ${m.toString().padStart(2, '0')}"
        }
    }
}

package com.plume.launcher.model

/** Catégories d'applications détectées sur le téléphone. */
enum class AppCategory(val label: String) {
    COMMUNICATION("Messages & appels"),
    SOCIAL("Réseaux sociaux"),
    GAME("Jeux"),
    MEDIA("Musique & vidéo"),
    PHOTO("Photo & création"),
    TRAVEL("Voyages & cartes"),
    HEALTH("Sport & santé"),
    NEWS("Lecture & infos"),
    SHOPPING("Achats"),
    FINANCE("Finance"),
    PRODUCTIVITY("Travail"),
    TOOLS("Outils"),
    OTHER("Autres"),
}

/** Centres d'intérêt déclarés par l'utilisateur dans le questionnaire. */
enum class Interest(val label: String, val categories: Set<AppCategory>) {
    WORK("Travail & études", setOf(AppCategory.PRODUCTIVITY)),
    SOCIAL("Réseaux sociaux", setOf(AppCategory.SOCIAL, AppCategory.COMMUNICATION)),
    GAMES("Jeux", setOf(AppCategory.GAME)),
    MEDIA("Musique & vidéo", setOf(AppCategory.MEDIA)),
    CREATIVE("Photo & création", setOf(AppCategory.PHOTO)),
    SPORT("Sport & santé", setOf(AppCategory.HEALTH)),
    READING("Lecture & infos", setOf(AppCategory.NEWS)),
    TRAVEL("Voyages & sorties", setOf(AppCategory.TRAVEL)),
}

enum class Style(val label: String, val description: String) {
    AUTO("Automatique", "Couleurs tirées de tes apps préférées"),
    MINIMAL("Minimaliste", "Sobre, peu de couleurs, l'essentiel"),
    COLORFUL("Coloré", "Vif et plein d'énergie"),
    ELEGANT("Élégant", "Tons doux et raffinés"),
}

enum class ThemeMode(val label: String) { SYSTEM("Comme le système"), DARK("Sombre"), LIGHT("Clair") }

enum class Density(val label: String, val columns: Int, val iconScale: Float) {
    LARGE("Grande lisibilité", 3, 1.3f),
    AIRY("Aérée", 4, 1.1f),
    NORMAL("Normale", 5, 1.0f),
    COMPACT("Compacte", 6, 0.85f),
}

enum class WidgetType(val label: String, val description: String) {
    CLOCK("Horloge & date", "L'heure en grand, la date du jour"),
    SUGGESTIONS("Suggestions", "Les apps que tu utilises à cette heure-ci"),
    SCREEN_TIME("Temps d'écran", "Combien de temps tu passes sur ton téléphone aujourd'hui"),
    BATTERY("Batterie", "Niveau et charge"),
    MUSIC("Musique", "Contrôles lecture / pause de ton app musicale"),
    NOTE("Note rapide", "Un pense-bête toujours visible"),
    CALENDAR("Agenda", "Tes prochains rendez-vous"),
    WEATHER("Météo", "Température et ciel du moment, prévisions du jour"),
    NOTIFICATIONS("Notifications", "Messages non lus par appli (Gmail, WhatsApp…)"),
    STEPS("Pas du jour", "Ton compteur de pas"),
    WORLD_CLOCK("Horloges du monde", "L'heure dans les villes de ton choix"),
    PROGRESS("Progression", "Où en est la journée, la semaine, le mois, l'année"),
    MOON("Lune", "Phase de la lune ce soir"),
    QUOTE("Citation du jour", "Une phrase inspirante chaque jour"),
    STORAGE("Stockage", "Espace libre sur le téléphone"),
    FLASHLIGHT("Lampe torche", "Allumer / éteindre d'un geste"),
    SEARCH("Recherche web", "Une barre pour chercher sur internet"),
}

/**
 * Fonds d'écran animés dessinés par le launcher. Chacun impose sa palette :
 * tout le design (accent, horloge, bordures) en découle.
 */
enum class WallpaperStyle(
    val label: String,
    val description: String,
    /** null = suivre le thème choisi. */
    val dark: Boolean?,
    val palette: List<Int>,
    val background: List<Int>,
) {
    AURORA(
        "Aurore boréale", "Rubans de lumière qui ondulent dans un ciel étoilé", true,
        listOf(0xFF3DFFB4.toInt(), 0xFF7B5CFF.toInt(), 0xFF00D1FF.toInt()),
        listOf(0xFF020A1A.toInt(), 0xFF0B1636.toInt(), 0xFF071F2E.toInt()),
    ),
    NEBULA(
        "Nébuleuse", "Galaxie scintillante et étoiles filantes", true,
        listOf(0xFFFF5CAA.toInt(), 0xFF8A5CFF.toInt(), 0xFF4FC3FF.toInt()),
        listOf(0xFF05030F.toInt(), 0xFF140A2E.toInt(), 0xFF0A0418.toInt()),
    ),
    SYNTHWAVE(
        "Synthwave", "Soleil rétro et grille néon à l'infini", true,
        listOf(0xFFFF2BD6.toInt(), 0xFFFFB13B.toInt(), 0xFF2BF5FF.toInt()),
        listOf(0xFF0D0221.toInt(), 0xFF2A0845.toInt(), 0xFF6A0F5B.toInt()),
    ),
    OCEAN(
        "Océan", "Vagues profondes, rayons de lumière et bulles", true,
        listOf(0xFF00E5FF.toInt(), 0xFF2979FF.toInt(), 0xFF64FFDA.toInt()),
        listOf(0xFF00101F.toInt(), 0xFF002A45.toInt(), 0xFF004466.toInt()),
    ),
    LAVA(
        "Lave liquide", "Blobs de couleur qui fusionnent", true,
        listOf(0xFFFF6B35.toInt(), 0xFFFF2E63.toInt(), 0xFFFFD23F.toInt()),
        listOf(0xFF140306.toInt(), 0xFF2D0A1F.toInt(), 0xFF1A0505.toInt()),
    ),
    CONSTELLATION(
        "Constellation", "Particules reliées qui fuient ton doigt", true,
        listOf(0xFF8FB8FF.toInt(), 0xFFB8A6FF.toInt(), 0xFF7FFFD4.toInt()),
        listOf(0xFF070B16.toInt(), 0xFF111827.toInt(), 0xFF0B1220.toInt()),
    ),
    PASTEL(
        "Pastel", "Bulles douces sur fond clair", false,
        listOf(0xFFFF6FA0.toInt(), 0xFF5A9BFF.toInt(), 0xFF9C7CFF.toInt()),
        listOf(0xFFFFF1F6.toInt(), 0xFFEAF2FF.toInt(), 0xFFF3ECFF.toInt()),
    ),
    PHOTO("Ta photo", "Choisis une image : je crée un design sur mesure", null, emptyList(), emptyList()),
    SYSTEM("Mon fond actuel", "Garder le fond d'écran du téléphone", null, emptyList(), emptyList()),
}

enum class Zone(val label: String) { START("à gauche"), CENTER("au centre"), END("à droite") }

/** Ambiance d'une photo : elle choisit l'effet animé posé par-dessus. */
enum class Mood(val label: String, val effect: String) {
    WARM("chaude", "des braises qui s'envolent"),
    COOL("fraîche", "une neige légère"),
    NIGHT("nocturne", "des étoiles qui scintillent"),
    SOFT("douce", "des bulles de lumière"),
    VIVID("vive", "des paillettes"),
}

/** Résultat de l'analyse d'une photo de fond d'écran. */
data class PhotoAnalysis(
    val palette: List<Int>,
    /** Luminosité moyenne 0..1. */
    val luminance: Float,
    /** Quantité de détails 0..1 : plus c'est chargé, plus les cartes sont opaques. */
    val busyness: Float,
    /** Zone la plus calme en haut de l'image, où placer l'horloge. */
    val clockAlign: Zone,
    val mood: Mood,
    /**
     * Carte de « ce qui attire l'œil » (sujet, contrastes), grille [GRID_W]×[GRID_H]
     * couvrant l'écran, valeurs 0..1. Sert à placer les icônes sans cacher le sujet.
     */
    val saliency: List<Float> = emptyList(),
) {
    val isLight: Boolean get() = luminance > 0.45f

    fun serialize(): String = listOf(
        palette.joinToString(","), luminance, busyness, clockAlign.name, mood.name,
        saliency.joinToString(",") { "%.2f".format(java.util.Locale.US, it) },
    ).joinToString(";")

    companion object {
        const val GRID_W = 12
        const val GRID_H = 26

        fun parse(s: String?): PhotoAnalysis? = runCatching {
            val p = s!!.split(';')
            PhotoAnalysis(
                p[0].split(',').map { it.toInt() }, p[1].toFloat(), p[2].toFloat(),
                Zone.valueOf(p[3]), Mood.valueOf(p[4]),
                p.getOrNull(5)?.takeIf { it.isNotBlank() }?.split(',')?.map { it.toFloat() } ?: emptyList(),
            )
        }.getOrNull()
    }
}

/** Réponses au questionnaire d'accueil. */
data class Answers(
    val name: String = "",
    val interests: Set<Interest> = emptySet(),
    val style: Style = Style.AUTO,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val leftHanded: Boolean = false,
    val density: Density = Density.AIRY,
    val widgets: Set<WidgetType> = setOf(WidgetType.CLOCK, WidgetType.SUGGESTIONS),
    val focusMode: Boolean = false,
    /** null = laisser Plume choisir. */
    val wallpaper: WallpaperStyle? = null,
    /** Sur une photo : placer les icônes selon l'image plutôt qu'en grille. */
    val photoLayout: Boolean = true,
)

/** Une application installée, sans dépendance Android (testable). */
data class AppEntry(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    /** Couleur dominante de l'icône (ARGB), null si inconnue. */
    val iconColor: Int?,
)

/** Statistiques d'utilisation sur une période. */
data class UsageSnapshot(
    /** Temps au premier plan par package, en millisecondes. */
    val totalMs: Map<String, Long> = emptyMap(),
    /** Nombre d'ouvertures par package et par heure de la journée (tableau de 24). */
    val launchesByHour: Map<String, IntArray> = emptyMap(),
    /** Nombre de jours couverts par les statistiques. */
    val days: Int = 14,
) {
    val isEmpty: Boolean get() = totalMs.isEmpty() && launchesByHour.isEmpty()
    fun launches(pkg: String): Int = launchesByHour[pkg]?.sum() ?: 0
}

/** Le design généré pour l'utilisateur. */
data class LauncherDesign(
    val accent: Int,
    /** null = suivre le système. */
    val dark: Boolean?,
    val columns: Int,
    val iconScale: Float,
    val leftHanded: Boolean,
    val cornerRadius: Int,
    val colorfulBackground: Boolean,
    val dockApps: List<String>,
    val homeApps: List<String>,
    val widgets: List<WidgetType>,
    val musicApp: String?,
    val drawerCategories: List<AppCategory>,
    val ranking: List<String>,
    val insights: List<String>,
    val wallpaper: WallpaperStyle = WallpaperStyle.SYSTEM,
    val recommendedWallpaper: WallpaperStyle = WallpaperStyle.SYSTEM,
    /** 3 couleurs utilisées pour les dégradés (horloge, bordures, effets). */
    val palette: List<Int> = listOf(accent),
    /** Analyse de la photo si le fond est une photo perso. */
    val photo: PhotoAnalysis? = null,
    /** Icônes posées librement sur la photo (vide = grille classique). */
    val iconSpots: List<IconSpot> = emptyList(),
    val layout: HomeLayout = HomeLayout.GLASS,
    val recommendedLayout: HomeLayout = HomeLayout.GLASS,
    val font: FontStyle = FontStyle.DEFAULT,
    val iconShape: IconShape = IconShape.ORIGINAL,
    val showLabels: Boolean = true,
    val iconColors: IconColors = IconColors.ORIGINAL,
    val clock: ClockStyle = ClockStyle.NEON,
    val clockScale: Float = 1f,
    val dock: DockStyle = DockStyle.GLASS,
    /** Opacité des cartes choisie à la main (null = automatique). */
    val glass: Float? = null,
    val effects: EffectLevel = EffectLevel.MAX,
    /** Noms personnalisés des apps. */
    val labels: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    /** Dossiers de l'accueil (seulement les apps encore installées). */
    val folders: List<AppFolder> = emptyList(),
    val badges: BadgeStyle = BadgeStyle.DOT,
    /**
     * Tout ce qui est posé sur l'accueil, dans l'ordre : apps et dossiers
     * (« folder:id »), et les apps du dock quand le style n'en a pas.
     */
    val homeItems: List<String> = homeApps,
    /** Apps, recherche et réglages en bas de l'écran, à portée de pouce. */
    val oneHanded: Boolean = false,
    /** Fond du téléphone clair alors que le texte l'est aussi (mode nuit), ou l'inverse : un voile garde tout lisible. */
    val veiled: Boolean = false,
) {
    /**
     * L'accueil s'immobilise quand on n'y touche plus, pour la batterie : effets subtils, ou fond fixe
     * (il ne resterait que des bordures à animer, sauf en Orbite et en Tuiles où ce sont les apps qui bougent).
     */
    val sleeps: Boolean
        get() = effects == EffectLevel.SUBTLE ||
            (wallpaper == WallpaperStyle.SYSTEM && layout != HomeLayout.ORBIT && layout != HomeLayout.TILES)

    /** Opacité des cartes : celle choisie à la main, sinon plus dense sur un fond clair ou chargé. */
    val cardOpacity: Float
        get() = glass ?: photo?.let { 0.30f + it.busyness * 0.45f } ?: when (wallpaper) {
            WallpaperStyle.SYSTEM -> 0.78f
            // Grandes zones claires : soleil, lave, aurore.
            WallpaperStyle.SYNTHWAVE, WallpaperStyle.LAVA, WallpaperStyle.AURORA -> 0.6f
            else -> 0.42f
        }
}

/** Position libre d'une icône, en fraction de l'écran (centre de l'icône). */
data class IconSpot(val packageName: String, val x: Float, val y: Float)

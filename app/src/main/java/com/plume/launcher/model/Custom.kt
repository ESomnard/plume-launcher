package com.plume.launcher.model

/**
 * Styles de launcher, inspirés de ce que la communauté crée avec d'autres
 * launchers (Niagara, Olauncher, Nothing OS, setups KWGT « bento », tuiles
 * Metro, thèmes terminal…). Chaque style fixe des valeurs par défaut que
 * l'utilisateur peut ensuite modifier une par une dans le Studio.
 */
enum class HomeLayout(
    val label: String,
    val description: String,
    val inspiration: String,
    val font: FontStyle,
    val clock: ClockStyle,
    val dock: DockStyle,
    val iconShape: IconShape,
    val showLabels: Boolean,
    val monochrome: Boolean,
) {
    GLASS(
        "Verre & néon", "Cartes en verre, bordures lumineuses, effets à fond", "le style Plume",
        FontStyle.DEFAULT, ClockStyle.NEON, DockStyle.GLASS, IconShape.ORIGINAL, true, false,
    ),
    LIST(
        "Liste épurée", "Grosse horloge et apps favorites en liste, à une main", "Niagara Launcher",
        FontStyle.DEFAULT, ClockStyle.BOLD, DockStyle.NONE, IconShape.CIRCLE, true, false,
    ),
    TEXT(
        "Texte pur", "Aucune icône, juste les noms : zéro distraction", "Olauncher, µLauncher",
        FontStyle.DEFAULT, ClockStyle.MINIMAL, DockStyle.NONE, IconShape.ORIGINAL, true, true,
    ),
    DOTS(
        "Dot matrix", "Noir, blanc, une touche de rouge et des points partout", "Nothing OS",
        FontStyle.MONO, ClockStyle.DOTS, DockStyle.PILL, IconShape.CIRCLE, false, true,
    ),
    TERMINAL(
        "Terminal", "Ligne de commande verte, curseur qui clignote", "les setups « hacker » de r/androidthemes",
        FontStyle.MONO, ClockStyle.TERMINAL, DockStyle.NONE, IconShape.ORIGINAL, true, true,
    ),
    BENTO(
        "Bento", "Mosaïque de cartes arrondies de tailles différentes", "les grilles de widgets KWGT",
        FontStyle.DEFAULT, ClockStyle.BOLD, DockStyle.PILL, IconShape.SQUIRCLE, false, false,
    ),
    TILES(
        "Tuiles", "Grandes tuiles colorées, certaines doubles", "Windows Phone / Square Home",
        FontStyle.CONDENSED, ClockStyle.MINIMAL, DockStyle.NONE, IconShape.ORIGINAL, true, false,
    ),
    ORBIT(
        "Orbite", "Les apps tournent lentement autour de l'horloge", "les thèmes KLWP animés",
        FontStyle.DEFAULT, ClockStyle.ANALOG, DockStyle.GLASS, IconShape.CIRCLE, false, false,
    ),
    FREE(
        "Création libre", "Toile vierge : place ce que tu veux, où tu veux, comme tu veux", "Kustom (KLWP)",
        FontStyle.DEFAULT, ClockStyle.NEON, DockStyle.NONE, IconShape.ORIGINAL, true, false,
    ),
}

enum class FontStyle(val label: String) {
    DEFAULT("Moderne"), SERIF("Élégante"), MONO("Machine à écrire"), CONDENSED("Condensée"), CURSIVE("Manuscrite"),
}

enum class ClockStyle(val label: String) {
    NEON("Néon"), BOLD("Grasse"), MINIMAL("Discrète"), DOTS("Points"), TERMINAL("Terminal"), ANALOG("Aiguilles"),
}

enum class DockStyle(val label: String) { GLASS("Verre"), PILL("Pilule"), BAR("Barre"), NONE("Aucun") }

enum class IconShape(val label: String) {
    ORIGINAL("D'origine"), CIRCLE("Rond"), SQUIRCLE("Arrondi"), SQUARE("Carré"), DROP("Goutte"),
}

enum class EffectLevel(val label: String) { OFF("Aucun"), SUBTLE("Subtils"), MAX("Maximum") }

/** Pastilles de notification sur les icônes. */
enum class BadgeStyle(val label: String) { OFF("Aucune"), DOT("Point"), COUNT("Nombre") }

/** Un dossier d'apps sur l'accueil. */
data class AppFolder(val id: String, val name: String, val apps: List<String>)

/** Gestes sur le fond de l'accueil. */
enum class Gesture(val label: String, val default: GestureAction) {
    SWIPE_UP("Glisser vers le haut", GestureAction.DRAWER),
    SWIPE_DOWN("Glisser vers le bas", GestureAction.NOTIFICATIONS),
    DOUBLE_TAP("Double appui", GestureAction.LOCK),
    PINCH("Pincer", GestureAction.STUDIO),
}

/** Ce que fait un geste. */
enum class GestureAction(val label: String) {
    NONE("Rien"),
    DRAWER("Toutes les apps"),
    NOTIFICATIONS("Notifications"),
    QUICK_SETTINGS("Réglages rapides"),
    LOCK("Verrouiller l'écran"),
    SEARCH("Rechercher"),
    STUDIO("Studio"),
    APP("Ouvrir une app"),
    ;

    /** Actions qui passent par le service d'accessibilité de Plume. */
    val needsAccessibility: Boolean get() = this == LOCK
}

/**
 * Tout ce que l'utilisateur peut régler à la main. `null` = valeur automatique
 * (choisie par le style de launcher ou par l'analyse).
 */
data class Customization(
    val layout: HomeLayout? = null,
    val accent: Int? = null,
    val font: FontStyle? = null,
    val iconShape: IconShape? = null,
    /** Paquet du pack d'icônes choisi (null = icônes d'origine). */
    val iconPack: String? = null,
    val iconSize: Float? = null,
    val showLabels: Boolean? = null,
    val monochrome: Boolean? = null,
    val columns: Int? = null,
    val clock: ClockStyle? = null,
    val clockSize: Float? = null,
    val dock: DockStyle? = null,
    val glass: Float? = null,
    val corner: Int? = null,
    val effects: EffectLevel = EffectLevel.MAX,
    /** Apps choisies à la main pour l'accueil (vide = automatique). */
    val pinned: List<String> = emptyList(),
    /** Apps choisies à la main pour le dock (vide = automatique). */
    val dockPinned: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val renamed: Map<String, String> = emptyMap(),
    /** Widgets Android des autres applis ajoutés à l'accueil (identifiants). */
    val appWidgets: List<Int> = emptyList(),
    val folders: List<AppFolder> = emptyList(),
    val badges: BadgeStyle = BadgeStyle.DOT,
    /** Gestes réglés à la main (les autres gardent leur action par défaut). */
    val gestures: Map<Gesture, GestureAction> = emptyMap(),
    /** App ouverte par un geste réglé sur « Ouvrir une app ». */
    val gestureApps: Map<Gesture, String> = emptyMap(),
) {
    fun actionFor(g: Gesture): GestureAction = gestures[g] ?: g.default
}

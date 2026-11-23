package com.plume.launcher.model

/** Types d'éléments posables librement sur l'écran en mode création libre. */
enum class ElementKind(val label: String, val emoji: String) {
    APP("Appli", "📱"),
    CLOCK("Horloge", "🕐"),
    DATE("Date", "📅"),
    TEXT("Texte", "🔤"),
    SHAPE("Forme", "⬛"),
    CIRCLE("Cercle", "⚪"),
    WIDGET("Widget", "🧩"),
    IMAGE("Image", "🖼"),
    APPWIDGET("Widget d'appli", "🔌"),
}

/**
 * Un élément de la création libre.
 * Position : centre en fraction de l'écran (x de la largeur, y de la hauteur).
 * Taille : [w] et [h] en fraction de la LARGEUR de l'écran (pour garder les proportions).
 */
data class FreeElement(
    val id: String,
    val kind: ElementKind,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val z: Int = 0,
    val color: Int = 0xFFFFFFFF.toInt(),
    /** Seconde couleur pour un dégradé (null = couleur unie). */
    val color2: Int? = null,
    val alpha: Float = 1f,
    /** Arrondi des formes, 0..0.5 de la plus petite dimension. */
    val corner: Float = 0.2f,
    val text: String = "",
    val font: FontStyle = FontStyle.DEFAULT,
    val bold: Boolean = false,
    val glow: Boolean = false,
    /** Effet verre (semi-transparent + bordure) pour les formes. */
    val glass: Boolean = false,
    val packageName: String? = null,
    val widget: WidgetType? = null,
    val clock: ClockStyle = ClockStyle.NEON,
    val showLabel: Boolean = true,
    /** Identifiant du widget Android hébergé (Gmail, Spotify…). */
    val appWidgetId: Int? = null,
)

/** La création libre complète de l'utilisateur. */
data class FreeCanvas(val elements: List<FreeElement> = emptyList()) {
    val sorted: List<FreeElement> get() = elements.sortedBy { it.z }
    fun find(id: String?) = elements.firstOrNull { it.id == id }
}

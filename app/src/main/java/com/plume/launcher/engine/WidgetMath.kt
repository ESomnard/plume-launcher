package com.plume.launcher.engine

import kotlin.math.cos
import kotlin.math.floor

/** Calculs des widgets Plume (purs, testables). */
object WidgetMath {

    data class MoonPhase(val emoji: String, val name: String, val illumination: Int, val age: Double)

    private const val SYNODIC = 29.530588853
    /** Nouvelle lune de référence : 6 janvier 2000 à 18 h 14 UTC. */
    private const val REF_NEW_MOON_MS = 947182440000L

    fun moonPhase(timeMs: Long): MoonPhase {
        val days = (timeMs - REF_NEW_MOON_MS) / 86_400_000.0
        val age = ((days % SYNODIC) + SYNODIC) % SYNODIC
        val illum = ((1 - cos(2 * Math.PI * age / SYNODIC)) / 2 * 100).toInt()
        val idx = floor(age / SYNODIC * 8 + 0.5).toInt() % 8
        val (emoji, name) = listOf(
            "🌑" to "Nouvelle lune", "🌒" to "Premier croissant", "🌓" to "Premier quartier", "🌔" to "Gibbeuse croissante",
            "🌕" to "Pleine lune", "🌖" to "Gibbeuse décroissante", "🌗" to "Dernier quartier", "🌘" to "Dernier croissant",
        )[idx]
        return MoonPhase(emoji, name, illum, age)
    }

    /** Avancement 0..1 de la journée, de la semaine (lundi→dimanche), du mois et de l'année. */
    data class Progress(val day: Float, val week: Float, val month: Float, val year: Float)

    fun progress(cal: java.util.Calendar): Progress {
        val secOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY) * 3600 + cal.get(java.util.Calendar.MINUTE) * 60 + cal.get(java.util.Calendar.SECOND)
        val day = secOfDay / 86400f
        val dow = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 // lundi = 0
        val week = (dow + day) / 7f
        val dim = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        val month = (cal.get(java.util.Calendar.DAY_OF_MONTH) - 1 + day) / dim
        val diy = cal.getActualMaximum(java.util.Calendar.DAY_OF_YEAR)
        val year = (cal.get(java.util.Calendar.DAY_OF_YEAR) - 1 + day) / diy
        return Progress(day, week, month, year)
    }

    private val QUOTES = listOf(
        "La simplicité est la sophistication suprême." to "Léonard de Vinci",
        "Le bonheur est parfois caché dans l'inconnu." to "Victor Hugo",
        "Il faut cultiver notre jardin." to "Voltaire",
        "On ne voit bien qu'avec le cœur." to "Antoine de Saint-Exupéry",
        "La vie est un mystère qu'il faut vivre, et non un problème à résoudre." to "Gandhi",
        "Celui qui déplace une montagne commence par déplacer de petites pierres." to "Confucius",
        "Le plus grand risque est de ne prendre aucun risque." to "Mark Zuckerberg",
        "Ce qui ne me tue pas me rend plus fort." to "Friedrich Nietzsche",
        "Rien n'est impossible à un cœur vaillant." to "Jacques Cœur",
        "Fais de ta vie un rêve, et d'un rêve, une réalité." to "Antoine de Saint-Exupéry",
        "La créativité, c'est l'intelligence qui s'amuse." to "Albert Einstein",
        "Le doute est le commencement de la sagesse." to "Aristote",
        "Choisis un travail que tu aimes et tu n'auras pas à travailler un seul jour." to "Confucius",
        "Ils ne savaient pas que c'était impossible, alors ils l'ont fait." to "Mark Twain",
        "La patience est amère, mais son fruit est doux." to "Jean-Jacques Rousseau",
        "L'imagination est plus importante que le savoir." to "Albert Einstein",
        "Chaque jour est une petite vie." to "Arthur Schopenhauer",
        "Le meilleur moyen de prédire l'avenir, c'est de le créer." to "Peter Drucker",
        "Agis avec gentillesse, mais n'attends pas de la reconnaissance." to "Confucius",
        "Là où il y a une volonté, il y a un chemin." to "Proverbe",
        "Petit à petit, l'oiseau fait son nid." to "Proverbe",
        "Le voyage de mille lieues commence par un pas." to "Lao Tseu",
        "La musique donne une âme à nos cœurs et des ailes à la pensée." to "Platon",
        "Sois le changement que tu veux voir dans le monde." to "Gandhi",
        "Tout ce que tu peux imaginer est réel." to "Pablo Picasso",
        "La joie est en tout ; il faut savoir l'extraire." to "Confucius",
        "Vivre, c'est l'art de bien faire les choses simples." to "Proverbe",
        "Il n'y a pas de vent favorable pour celui qui ne sait pas où il va." to "Sénèque",
        "L'action est la clé fondamentale de tout succès." to "Pablo Picasso",
        "On n'est jamais si bien servi que par soi-même." to "Proverbe",
    )

    /** Une citation différente chaque jour de l'année. */
    fun quoteOfDay(dayOfYear: Int): Pair<String, String> = QUOTES[((dayOfYear % QUOTES.size) + QUOTES.size) % QUOTES.size]

    /** Il pleut, neige ou bruine déjà. */
    fun isWet(code: Int): Boolean = code >= 51

    /** Codes météo WMO (Open-Meteo) → emoji + libellé. */
    fun weather(code: Int, night: Boolean = false): Pair<String, String> = when (code) {
        0 -> (if (night) "🌙" else "☀️") to "Ciel dégagé"
        1, 2 -> (if (night) "☁️" else "🌤") to "Peu nuageux"
        3 -> "☁️" to "Couvert"
        45, 48 -> "🌫" to "Brouillard"
        51, 53, 55, 56, 57 -> "🌦" to "Bruine"
        61, 63, 65, 66, 67, 80, 81, 82 -> "🌧" to "Pluie"
        71, 73, 75, 77, 85, 86 -> "❄️" to "Neige"
        95, 96, 99 -> "⛈" to "Orage"
        else -> "🌡" to "—"
    }

    /**
     * Remplace les variables {nom} d'un texte par leur valeur en direct
     * (ex. « Batterie : {batterie} »). Les variables inconnues restent telles quelles.
     */
    fun resolve(template: String, values: Map<String, String>): String =
        Regex("\\{([^{}]+)\\}").replace(template) { m ->
            val key = m.groupValues[1].trim().lowercase()
            values[key] ?: m.value
        }

    /** Variables proposées dans l'éditeur de texte libre. */
    val VARIABLES = listOf(
        "heure", "minute", "seconde", "jour", "date", "mois", "annee", "batterie", "charge",
        "pas", "notifs", "temp", "meteo", "ecran", "stockage", "jour%", "annee%", "lune", "citation", "prenom",
    )
}

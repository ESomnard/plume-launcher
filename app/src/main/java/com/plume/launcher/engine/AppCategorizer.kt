package com.plume.launcher.engine

import com.plume.launcher.model.AppCategory

/**
 * Classe une application dans une catégorie à partir de son nom de package,
 * de son nom affiché et de la catégorie déclarée au Play Store (ApplicationInfo.category).
 */
object AppCategorizer {

    // L'ordre compte : la première catégorie qui correspond l'emporte.
    private val rules: List<Pair<AppCategory, List<String>>> = listOf(
        AppCategory.COMMUNICATION to listOf(
            "whatsapp", "telegram", "signal", "messag", "messenger", "facebook.orca", "mms", "sms", "dialer", ".phone", " phone",
            "contacts", "gmail", "mail", "outlook", "skype", "viber", "téléphone", "telephone",
        ),
        AppCategory.SOCIAL to listOf(
            "facebook", "instagram", "twitter", "tiktok", "musically", "snapchat", "reddit",
            "linkedin", "pinterest", "threads", "barcelona", "bereal", "discord", "mastodon",
            "bluesky", "tumblr", "twitch",
        ),
        AppCategory.GAME to listOf(
            // « com.king. » et pas « king. » : Booking.com et les banques (« banking.… ») ne sont pas des jeux.
            "game", "supercell", "com.king.", "rovio", "mojang", "minecraft", "roblox", "epicgames",
            "gameloft", "mihoyo", "chess", "puzzle", "clash", "candy crush", "pokemon", "nintendo", "sudoku", "solitaire",
        ),
        AppCategory.MEDIA to listOf(
            "spotify", "deezer", "music", "musique", "youtube", "netflix", "vlc", "podcast",
            "primevideo", "avod", "disney", "soundcloud", "radio", "player", "tidal", "molotov",
            "canalplus", "audible", "shazam",
        ),
        AppCategory.PHOTO to listOf(
            "camera", "caméra", "photo", "gallery", "galerie", "snapseed", "lightroom", "canva",
            "picsart", "capcut", "vsco", "draw", "paint", "sketch", "inshot",
        ),
        AppCategory.TRAVEL to listOf(
            "maps", "waze", "uber", "bolt", "sncf", "airbnb", "booking", "citymapper", "trainline",
            "tripadvisor", "blablacar", "navigation", "transport", "ratp", "idfm", "flight", "gps", "passport", "passeport",
            "parking", "paybyphone",
        ),
        AppCategory.HEALTH to listOf(
            "fitness", "fitbit", "health", "santé", "strava", "sport", "runtastic", "running",
            "workout", "sleep", "garmin", "decathlon", "shealth", "doctolib", "yoga", "meditat",
        ),
        AppCategory.NEWS to listOf(
            "news", "lemonde", "figaro", "liberation", "kindle", "medium", "feedly", "rss",
            "wikipedia", "books", "livres", "weather", "météo", "meteo", "franceinfo", "ouest",
        ),
        AppCategory.SHOPPING to listOf(
            "amazon", "shop", "ebay", "vinted", "leboncoin", "aliexpress", "zalando", "shein",
            "temu", "cdiscount", "fnac", "ikea", "carrefour", "lidl",
        ),
        AppCategory.FINANCE to listOf(
            "bank", "banque", "paypal", "revolut", "lydia", "boursorama", "creditagricole",
            "societegenerale", "bnpparibas", "n26", "wallet", "crypto", "binance", "lcl",
            "caisse", "fortuneo", "sumeria",
        ),
        AppCategory.PRODUCTIVITY to listOf(
            "docs", "sheets", "slides", "drive", "office", "powerpoint", "notion",
            "calendar", "agenda", "keep", "todo", "trello", "slack", "teams", "zoom", "evernote",
            "onenote", "notes", "dropbox", "pdf", "obsidian", "chatgpt", "claude",
        ),
        AppCategory.TOOLS to listOf(
            "settings", "paramètres", "calculat", "clock", "horloge", "files", "fichiers",
            "filemanager", "flashlight", "vpn", "browser", "chrome", "firefox", "brave", "opera",
            "vending", "store", "authenticator", "recorder", "scanner", "password",
        ),
    )

    fun categorize(packageName: String, label: String, androidCategory: Int = -1): AppCategory {
        // Un jeu se déclare toujours comme tel : son nom, lui, peut tromper (« Word Puzzle », « Idle Bank »…).
        if (androidCategory == ANDROID_GAME) return AppCategory.GAME
        val haystack = (packageName + " " + label).lowercase()
        for ((category, keywords) in rules) {
            if (keywords.any { haystack.contains(it) }) return category
        }
        return fromAndroidCategory(androidCategory)
    }

    private const val ANDROID_GAME = 0

    /** Valeurs de ApplicationInfo.CATEGORY_*. */
    fun fromAndroidCategory(c: Int): AppCategory = when (c) {
        ANDROID_GAME -> AppCategory.GAME
        1, 2 -> AppCategory.MEDIA
        3 -> AppCategory.PHOTO
        4 -> AppCategory.SOCIAL
        5 -> AppCategory.NEWS
        6 -> AppCategory.TRAVEL
        7 -> AppCategory.PRODUCTIVITY
        8 -> AppCategory.TOOLS
        else -> AppCategory.OTHER
    }

    /**
     * Rang « essentiel » d'une app pour le dock quand on n'a pas de statistiques :
     * 0 = téléphone, 1 = messages, 2 = navigateur, 3 = appareil photo ; null sinon.
     */
    fun essentialRank(packageName: String, label: String): Int? {
        val h = (packageName + " " + label).lowercase()
        return when {
            h.contains("dialer") || h.contains("téléphone") || h.contains(".phone") || label.equals("phone", true) -> 0
            h.contains("messaging") || h.contains("mms") || label.equals("messages", true) -> 1
            h.contains("chrome") || h.contains("firefox") || h.contains("browser") || h.contains("brave") -> 2
            h.contains("camera") || h.contains("caméra") || label.equals("appareil photo", true) -> 3
            else -> null
        }
    }
}

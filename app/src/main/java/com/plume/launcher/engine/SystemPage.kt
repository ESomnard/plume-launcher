package com.plume.launcher.engine

/**
 * Pages de réglages d'Android accessibles depuis la recherche : taper « wifi »
 * ou « casque » ouvre directement le bon écran.
 */
enum class SystemPage(val label: String, val action: String, val keywords: String) {
    WIFI("Wi-Fi", "android.settings.WIFI_SETTINGS", "wifi internet reseau box"),
    BLUETOOTH("Bluetooth", "android.settings.BLUETOOTH_SETTINGS", "bluetooth casque ecouteurs enceinte appareils"),
    MOBILE_DATA("Données mobiles", "android.settings.DATA_USAGE_SETTINGS", "donnees mobiles data 4g 5g consommation"),
    AIRPLANE("Mode avion", "android.settings.AIRPLANE_MODE_SETTINGS", "avion"),
    HOTSPOT("Partage de connexion", "android.settings.WIRELESS_SETTINGS", "partage connexion hotspot modem"),
    VPN("VPN", "android.settings.VPN_SETTINGS", "vpn"),
    NFC("NFC et paiement", "android.settings.NFC_SETTINGS", "nfc paiement sans contact"),
    LOCATION("Position", "android.settings.LOCATION_SOURCE_SETTINGS", "position localisation gps"),
    DISPLAY("Affichage", "android.settings.DISPLAY_SETTINGS", "affichage ecran luminosite veille sombre police"),
    SOUND("Son et vibreur", "android.settings.SOUND_SETTINGS", "son volume sonnerie vibreur"),
    BATTERY("Économie de batterie", "android.settings.BATTERY_SAVER_SETTINGS", "batterie economie energie"),
    STORAGE("Stockage", "android.settings.INTERNAL_STORAGE_SETTINGS", "stockage espace memoire"),
    APPS("Applications", "android.settings.APPLICATION_SETTINGS", "applications applis autorisations"),
    NOTIFICATIONS("Ne pas déranger", "android.settings.ZEN_MODE_SETTINGS", "deranger silence concentration"),
    SECURITY("Sécurité", "android.settings.SECURITY_SETTINGS", "securite empreinte visage code verrouillage"),
    ACCESSIBILITY("Accessibilité", "android.settings.ACCESSIBILITY_SETTINGS", "accessibilite talkback"),
    ACCOUNTS("Comptes", "android.settings.SYNC_SETTINGS", "comptes synchronisation google"),
    DATE("Date et heure", "android.settings.DATE_SETTINGS", "date heure fuseau"),
    LANGUAGE("Langue", "android.settings.LOCALE_SETTINGS", "langue francais anglais"),
    KEYBOARD("Clavier", "android.settings.INPUT_METHOD_SETTINGS", "clavier saisie"),
    HOME_APP("Application d'accueil", "android.settings.HOME_SETTINGS", "accueil launcher lanceur defaut"),
    UPDATE("À propos du téléphone", "android.settings.DEVICE_INFO_SETTINGS", "propos version android modele"),
    DEVELOPER("Options pour les développeurs", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "developpeur debogage usb"),
    ;

    companion object {
        /** Pages dont un mot commence par la recherche (3 lettres minimum, pour ne pas gêner les apps). */
        fun search(query: String, max: Int = 3): List<SystemPage> {
            val q = AppSearch.normalize(query)
            if (q.length < 3) return emptyList()
            val parts = q.split(' ')
            return entries.filter { page ->
                val words = (AppSearch.normalize(page.label) + " " + page.keywords).split(' ')
                parts.all { p -> words.any { it.startsWith(p) } } || AppSearch.normalize(page.label).replace(" ", "").startsWith(q.replace(" ", ""))
            }.take(max)
        }
    }
}

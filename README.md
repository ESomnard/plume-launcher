# Plume Launcher

Launcher Android (Kotlin + Jetpack Compose) qui s'adapte à son utilisateur.

- **Questionnaire** au premier lancement : prénom, centres d'intérêt, style, thème, densité, main dominante, widgets, mode concentration.
- **Analyse** de toutes les apps installées (catégorie, couleur dominante de l'icône) et des statistiques d'utilisation sur 14 jours (temps passé, ouvertures par heure).
- **Design généré** (`engine/DesignEngine.kt`) : couleur d'accent tirée des apps favorites, dock, apps d'accueil, widgets ajoutés automatiquement (musique, temps d'écran, suggestions), explications affichées dans « Ton profil Plume » (⚙).
- **17 widgets Plume** : horloge & salutation, suggestions selon l'heure, temps d'écran, batterie, musique, note rapide, agenda, météo (Open-Meteo, position arrondie à ~10 km), notifications non lues par appli (le contenu n'est jamais lu), pas du jour, horloges du monde, progression jour/semaine/mois/année, phase de la lune, citation du jour, stockage, lampe torche, recherche web (`ui/MoreWidgets.kt`, calculs dans `engine/WidgetMath.kt`).
- **Widgets des autres applis** (`data/AppWidgetHosting.kt`) : les vrais widgets Android (Gmail, Agenda, Chrome, Spotify…) s'ajoutent à l'accueil depuis le Studio, ou se posent librement en création libre (＋ → Widget d'appli).
- **Widgets faits main** : en création libre, un texte peut contenir des infos en direct ({heure}, {batterie}, {temp}, {meteo}, {notifs}, {pas}, {lune}, {jour%}, {citation}…) pour composer ses propres widgets.
- **Fonds d'écran animés** (`ui/fx/LiveWallpaper.kt`) dessinés en temps réel : Aurore boréale, Nébuleuse, Synthwave, Océan, Lave liquide, Constellation, Pastel (ou le fond du téléphone). Plume en recommande un selon le profil (`DesignEngine.recommendWallpaper`) et tout le design en découle : couleur d'accent, horloge, bordures, effets.
- **Ta photo** : choisis n'importe quelle image (sélecteur de photos Android, sans permission). `engine/PhotoAnalyzer.kt` en extrait la palette, la luminosité (thème clair ou sombre), la densité de détails (opacité des cartes), la zone la plus calme (position de l'horloge) et l'ambiance (braises, neige, étoiles, bokeh ou paillettes animés par-dessus). La photo respire avec un zoom lent et suit l'inclinaison.
- **Icônes placées selon l'image** (`engine/IconLayout.kt`) : une carte de saillance (ce qui attire l'œil) est calculée sur la photo ; les icônes évitent le sujet et se posent le long de ses contours pour l'encadrer, ou suivent les lignes calmes de l'image s'il n'y a pas de sujet net. Elles flottent doucement avec un halo coloré. Les widgets passent sur une 2e page (glisser vers la gauche). Désactivable dans la galerie de fonds.
- **8 styles de launcher** (`model/Custom.kt`, `ui/Layouts.kt`), inspirés de la communauté : Verre & néon (Plume), Liste épurée (Niagara), Texte pur (Olauncher), Dot matrix (Nothing OS), Terminal (setups « hacker »), Bento (grilles KWGT), Tuiles (Windows Phone, avec tuiles vivantes qui se retournent), Orbite (thèmes KLWP animés). Plume en recommande un selon le profil (`DesignEngine.recommendLayout`).
- **Studio** (`ui/Studio.kt`) : tout se règle à la main, en direct, l'accueil restant visible au-dessus : style, couleur (pastilles + teinte libre), police (5), forme des icônes (5, façon Anycons), taille, noms, monochrome, colonnes, horloge (néon, grasse, discrète, points, terminal, aiguilles) et sa taille, dock (verre, pilule, barre, aucun), opacité et arrondi des cartes, niveau d'effets, widgets. Ouvrir : ⚙ → Studio, ou appui long sur le fond. Appui long sur une app : épingler à l'accueil, mettre au dock, renommer, masquer.
- **Création libre** (`ui/FreeMode.kt`, `engine/FreeCanvasOps.kt`) : l'écran devient une toile, façon KLWP. On y pose librement applis, horloges (6 styles), date, textes et emojis, formes et cercles (dégradés, effet verre), widgets et images de sa galerie. Chaque élément se glisse, se pince pour l'agrandir et se tourne à deux doigts, avec aimantation sur grille optionnelle, couleurs, opacité, rotation, arrondi, police, gras, lueur néon, plans (devant/derrière), duplication, suppression et annulation. On démarre à partir de son accueil actuel ou d'une toile vierge. Ouvrir : Studio → « Création libre » ; ensuite appui long sur une zone vide pour éditer.
- **Designer IA** (`ui/DesignChatPanel.kt`, `engine/DesignChat.kt`, `data/DesignAssistant.kt`) : un chat où l'on décrit en quelques mots l'accueil voulu (« zen et épuré », « néon rétro années 80 », « élégant noir et doré »…) ; le design se met à jour en direct au-dessus du chat, et on peut l'ajuster ensuite (« plus grand », « moins flashy ») ou annuler. Une fois le compte Claude connecté (lien « Connecter mon compte Claude » du chat : la console Claude s'ouvre, on crée une clé, on la copie et Plume la récupère et la vérifie toute seule), Claude (`claude-opus-5-5`, SDK officiel `anthropic-java`) comprend n'importe quelle description et renvoie des réglages structurés ; sans clé ou hors-ligne, un interprète local par mots-clés prend le relais. Ouvrir : ⚙ → Designer IA, ou en haut du Studio.
- **Effets visuels** (`ui/fx/Effects.kt`) : parallaxe à l'inclinaison, ondes et étincelles à chaque toucher, horloge néon aux chiffres qui défilent, salutation tapée lettre par lettre, cartes en verre aux bordures lumineuses qui tournent, icônes qui apparaissent en cascade et rebondissent, dock qui brille, transition zoom à la fin du questionnaire.
- **Packs d'icônes** (`data/IconPacks.kt`, `engine/IconPackFilter.kt`) : Plume lit les packs installés au format ADW / Nova / Go (Whicons, Delta, Arcticons…, des milliers sur le Play Store) via leur `appfilter.xml`. Les applis que le pack ne connaît pas sont habillées avec son fond, son masque et son échelle, comme sur Nova. Choix : Studio → Icônes → Pack d'icônes.
- **Dossiers** (`ui/Folders.kt`, `engine/FolderOps.kt`) : appui long sur une app → « Ranger dans un dossier ». Le dossier s'affiche en aperçu 2×2 sur l'accueil (styles en grille ; les autres styles montrent ses apps à la suite), s'ouvre d'un toucher, se renomme ou se défait par appui long.
- **Raccourcis d'applis** : l'appui long sur une app affiche ses raccourcis (« Nouveau message », « Itinéraire maison »…), quand Plume est le launcher par défaut.
- **Pastilles de notification** : un point ou un nombre sur les icônes et les dossiers (Studio → Pastilles). Seul le nombre de notifications est lu.
- **Gestes** (Studio → Gestes) : glisser vers le haut / le bas, double appui et pincer, chacun réglable (tiroir, notifications, réglages rapides, verrouiller, recherche, Studio, ouvrir une app). Le verrouillage passe par un service d'accessibilité (`data/SystemActions.kt`) qui ne lit rien à l'écran.
- Tiroir d'apps (glisser vers le haut) avec recherche et filtres par catégorie ; appui long sur une icône → infos / désinstaller.

## Télécharger sur le téléphone

<p align="center">
  <a href="https://github.com/ESomnard/plume-launcher/releases/latest/download/plume-launcher.apk">
    <img src="https://img.shields.io/badge/T%C3%A9l%C3%A9charger-APK%20Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Télécharger l'APK Android" height="48">
  </a>
  <br>
  <a href="https://github.com/ESomnard/plume-launcher/releases/latest"><img src="https://img.shields.io/github/v/release/ESomnard/plume-launcher?label=derni%C3%A8re%20version" alt="Dernière version"></a>
</p>

Ouvre ce bouton sur le téléphone, puis ouvre le fichier téléchargé et autorise l'installation d'applis inconnues si Android le demande. Chaque push sur `main` lance les tests, construit un nouvel APK signé et le publie dans [Releases](https://github.com/ESomnard/plume-launcher/releases) : les nouvelles versions s'installent par-dessus l'ancienne.

## Build & tests

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew testDebugUnitTest assembleDebug
```

Pour l'utiliser comme accueil : installer l'APK, appuyer sur Accueil et choisir « Plume Launcher », puis autoriser l'accès aux données d'utilisation quand le questionnaire le demande.

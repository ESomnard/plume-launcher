# Plume Launcher

Launcher Android (Kotlin + Jetpack Compose) qui s'adapte à son utilisateur.

- **Questionnaire** au premier lancement : prénom, centres d'intérêt, style, thème, densité, main dominante, widgets, mode concentration.
- **Analyse** de toutes les apps installées (catégorie, couleur dominante de l'icône) et des statistiques d'utilisation sur 14 jours (temps passé, ouvertures par heure).
- **Pensé pour une seule main** : sur un grand écran, les apps, la recherche, les catégories et les réglages descendent en bas, du côté du pouce (gaucher ou droitier). Automatique selon la taille de l'écran, réglable dans Studio → Accueil.
- **Design généré** (`engine/DesignEngine.kt`) : couleur d'accent tirée des apps favorites, dock, apps d'accueil, widgets ajoutés automatiquement (musique, temps d'écran, suggestions), explications affichées dans « Ton profil Plume » (⚙).
- **17 widgets Plume** : horloge & salutation, suggestions selon l'heure, temps d'écran, batterie, musique, note rapide, agenda (touche un rendez-vous pour l'ouvrir, ＋ pour en ajouter un), météo (Open-Meteo, ta ville ou ta position arrondie à ~10 km, avec l'heure de la pluie si elle est probable), notifications non lues par appli (le contenu n'est jamais lu), pas du jour (avec ton objectif), horloges du monde (jusqu'à quatre villes au choix), progression jour/semaine/mois/année, phase de la lune, citation du jour, stockage, lampe torche, recherche web (`ui/MoreWidgets.kt`, calculs dans `engine/WidgetMath.kt`). L'horloge annonce aussi le prochain réveil. Studio → Widgets pour les ajouter, les enlever et les ranger.
- **Widgets des autres applis** (`data/AppWidgetHosting.kt`) : les vrais widgets Android (Gmail, Agenda, Chrome, Spotify…) s'ajoutent à l'accueil depuis le Studio, ou se posent librement en création libre (Ajouter → Widget d'appli). Leur hauteur et leur ordre se règlent dans Studio → Widgets. Une app peut aussi proposer elle-même un raccourci ou un widget (« Ajouter à l'écran d'accueil » dans Chrome, par exemple).
- **Widgets faits main** : en création libre, un texte peut contenir des infos en direct ({heure}, {batterie}, {temp}, {meteo}, {notifs}, {pas}, {lune}, {jour%}, {citation}…) pour composer ses propres widgets.
- **Fonds d'écran animés** (`ui/fx/LiveWallpaper.kt`) dessinés en temps réel : Aurore boréale, Nébuleuse, Synthwave, Océan, Lave liquide, Constellation, Pastel (ou le fond du téléphone : Plume regarde s'il est clair ou sombre pour garder les textes lisibles). Plume en recommande un selon le profil (`DesignEngine.recommendWallpaper`) et tout le design en découle : couleur d'accent, horloge, bordures, effets.
- **Ta photo** : choisis n'importe quelle image (sélecteur de photos Android, sans permission). `engine/PhotoAnalyzer.kt` en extrait la palette, la luminosité (thème clair ou sombre), la densité de détails (opacité des cartes), la zone la plus calme (position de l'horloge) et l'ambiance (braises, neige, étoiles, bokeh ou paillettes animés par-dessus). La photo respire avec un zoom lent et suit l'inclinaison.
- **Icônes placées selon l'image** (`engine/IconLayout.kt`) : une carte de saillance (ce qui attire l'œil) est calculée sur la photo ; les icônes évitent le sujet et se posent le long de ses contours pour l'encadrer, ou suivent les lignes calmes de l'image s'il n'y a pas de sujet net. Elles flottent doucement avec un halo coloré. Les widgets passent sur une 2e page (glisser vers la gauche). Avec les styles Verre & néon et Dot matrix ; désactivable dans la galerie de fonds.
- **8 styles de launcher** (`model/Custom.kt`, `ui/Layouts.kt`), inspirés de la communauté : Verre & néon (Plume), Liste épurée (Niagara), Texte pur (Olauncher), Dot matrix (Nothing OS), Terminal (setups « hacker »), Bento (grilles KWGT), Tuiles (Windows Phone, avec tuiles vivantes qui se retournent), Orbite (thèmes KLWP animés). Plume en recommande un selon le profil (`DesignEngine.recommendLayout`).
- **10 thèmes prêts** (`engine/Themes.kt`, `data/ThemeStore.kt`) : un look complet en un toucher, sans déplacer tes apps ni tes widgets. Enregistre le tien, envoie-le par message, colle celui d'un ami.
- **Studio** (`ui/Studio.kt`) : tout se règle à la main, en direct, l'accueil entier restant visible au-dessus en miniature : style, couleur (pastilles + teinte libre), police (5), forme des icônes (5, façon Anycons), taille, noms, couleurs d'origine, noir et blanc ou teinte du thème, colonnes, horloge (néon, grasse, discrète, points, terminal, aiguilles) et sa taille, dock (verre, pilule, barre, aucun), opacité et arrondi des cartes, niveau d'effets, widgets. Ouvrir : ⚙ → Studio, ou appui long sur le fond. Appui long sur une app : épingler à l'accueil, mettre au dock, ranger dans un dossier, renommer, changer l'icône, masquer, faire une pause avant de l'ouvrir, désinstaller.
- **Glisser-déposer** (`ui/Drag.kt`, `engine/HomeArrange.kt`) : appui long puis glisse pour déplacer une app sur l'accueil, dans le dock ou depuis le tiroir ; pose une app sur une autre pour créer un dossier.
- **Création libre** (`ui/FreeMode.kt`, `engine/FreeCanvasOps.kt`) : l'écran devient une toile, façon KLWP. On y pose librement applis, horloges (6 styles), date, textes et emojis, formes et cercles (dégradés, effet verre), widgets et images de sa galerie. Chaque élément se glisse ; une poignée l'agrandit et le tourne avec un seul doigt (ou pince à deux doigts), avec aimantation sur grille optionnelle, couleurs, opacité, rotation, arrondi, police, gras, lueur néon, plans (devant/derrière), duplication, suppression et annulation. On démarre à partir de son accueil actuel ou d'une toile vierge. Ouvrir : Studio → « Création libre » ; ensuite appui long sur une zone vide pour éditer.
- **Designer IA** (`ui/DesignChatPanel.kt`, `engine/DesignChat.kt`, `data/DesignAssistant.kt`) : un chat où l'on décrit en quelques mots l'accueil voulu (« zen et épuré », « néon rétro années 80 », « élégant noir et doré »…) ; le design se met à jour en direct au-dessus du chat, et on peut l'ajuster ensuite (« plus grand », « moins flashy ») ou annuler. Une fois le compte Claude connecté (lien « Connecter mon compte Claude » du chat : la console Claude s'ouvre, on crée une clé, on la copie et Plume la récupère et la vérifie toute seule), Claude (`claude-opus-5-6`, SDK officiel `anthropic-java`) comprend n'importe quelle description et renvoie des réglages structurés ; sans clé ou hors-ligne, un interprète local par mots-clés prend le relais. La clé reste sur le téléphone, chiffrée (Android Keystore), et n'est dans aucune sauvegarde. Seuls les messages du chat et les réglages du design sont envoyés à Claude ; Anthropic les garde 30 jours. Ouvrir : ⚙ → Designer IA, ou en haut du Studio.
- **Effets visuels** (`ui/fx/Effects.kt`) : parallaxe à l'inclinaison, ondes et étincelles à chaque toucher, horloge néon aux chiffres qui défilent, salutation tapée lettre par lettre, cartes en verre aux bordures lumineuses qui tournent, icônes qui apparaissent en cascade et rebondissent, dock qui brille, transition zoom à la fin du questionnaire. Trois niveaux (aucun, subtils, maximum) ; en « Subtils », l'accueil s'immobilise quand on n'y touche plus, pour la batterie.
- **Packs d'icônes** (`data/IconPacks.kt`, `engine/IconPackFilter.kt`) : Plume lit les packs installés au format ADW / Nova / Go (Whicons, Delta, Arcticons…, des milliers sur le Play Store) via leur `appfilter.xml`. Les applis que le pack ne connaît pas sont habillées avec son fond, son masque et son échelle, comme sur Nova. Choix : Studio → Icônes → Pack d'icônes.
- **Une icône à toi** (`ui/IconChoice.kt`, `data/OwnIcons.kt`) : appui long sur une app → « Changer l'icône » pour prendre une image du téléphone ou n'importe quel dessin d'un pack installé, avec recherche.
- **Dossiers** (`ui/Folders.kt`, `engine/FolderOps.kt`) : glisse une app sur une autre, ou appui long → « Ranger dans un dossier ». Le dossier s'affiche en aperçu 2×2 sur l'accueil (styles en grille ; les autres styles montrent ses apps à la suite), s'ouvre d'un toucher, se renomme ou se défait par appui long.
- **Raccourcis d'applis** : l'appui long sur une app affiche ses raccourcis (« Nouveau message », « Itinéraire maison »…), quand Plume est le launcher par défaut.
- **Pastilles de notification** : un point ou un nombre sur les icônes et les dossiers (Studio → Pastilles). Seul le nombre de notifications est lu.
- **Gestes** (Studio → Gestes) : glisser vers le haut / le bas, double appui et pincer, chacun réglable (tiroir, notifications, réglages rapides, verrouiller, recherche, Studio, ouvrir une app). Le verrouillage passe par un service d'accessibilité (`data/SystemActions.kt`) qui ne lit rien à l'écran.
- **Tiroir d'apps** (`ui/Drawer.kt`, `engine/AppSearch.kt`) : il suit le doigt depuis le bas de l'écran. Index A–Z du côté du pouce, catégories, suggestions du moment, en grille ou en liste. La recherche ignore les accents, comprend les initiales (« gm » → Google Maps) et tolère une faute de frappe ; elle fait aussi les calculs (« 12,5 x 4 »), ouvre les réglages du téléphone (« wifi »), trouve tes contacts si tu le permets (Studio → Accueil) et cherche sur le web ou le Play Store.
- **Pause** (`ui/Pause.kt`) : cinq secondes pour respirer avant d'ouvrir les apps de ton choix, avec le temps déjà passé dessus aujourd'hui. Rien n'est bloqué.
- **Sauvegarde complète** (`data/Backup.kt`) : réglages, thèmes, dossiers, création libre, icônes et photo dans un seul fichier. On la restaure dans Studio → Sauvegarde ou, sur un nouveau téléphone, dès le premier écran du questionnaire.
- **Écran de secours** (`ui/SafeScreen.kt`, `data/CrashGuard.kt`) : si l'accueil plante deux fois en deux minutes, un écran tout simple le remplace. Il permet de réessayer, de passer à un accueil sans effets, de retirer les widgets d'applis, et d'ouvrir ses apps en attendant.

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
# Java 17 ou plus récent. Celui d'Android Studio convient, dans son dossier d'installation :
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"  # macOS
export JAVA_HOME="$HOME/android-studio/jbr"                                     # Linux

./gradlew testDebugUnitTest assembleDebug   # rapide, pour essayer
./gradlew assembleRelease                   # réduit par R8 : ~3 Mo au lieu de 20, compte plusieurs minutes
```

Les règles de R8 sont dans `app/proguard-rules.pro`. Les noms du code ne sont pas masqués : un rapport de plantage reste lisible.

Pour l'utiliser comme accueil : installer l'APK, appuyer sur Accueil et choisir « Plume Launcher », puis autoriser l'accès aux données d'utilisation quand le questionnaire le demande.

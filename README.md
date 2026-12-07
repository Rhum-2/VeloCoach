# VéloCoach 🚴

App Android native (Kotlin + Jetpack Compose) de **coach vélo adaptatif**, dans l'esprit de Runna : elle analyse tes activités importées (Strava, Garmin) et te propose des séances adaptées à ta forme du moment et à ton objectif — avec un créateur de séances structurées à l'intensité (% FTP).

## Fonctionnalités

### Coach adaptatif (onglet **Forme**)
- **Analyse de la forme** : fitness (charge chronique 42 jours), fatigue (charge aiguë 7 jours), forme du moment (fitness − fatigue) avec interprétation et conseil du jour.
- **Volumes d'entraînement** : km, heures et charge (TSS) sur 7 et 28 jours.
- **Séances conseillées** : le moteur de règles propose des séances adaptées
  - très frais → séance dure (seuil, VO2max)
  - en forme → séance de qualité (sweet spot, seuil)
  - sous charge → endurance fondamentale
  - fatigué → récupération active
  - l'objectif (Profil : forme générale, Gran Fondo, Critérium, Randonnée) affine le choix
  - chaque suggestion s'ajoute au planning en un tap (jour au choix).
- **Historique des activités** avec trace GPS dessinée (Canvas, 100 % local, sans service de cartes ni clé API).

### Import des activités
- **Strava (automatique)** : connexion OAuth officielle dans l'onglet Forme — les dernières activités vélo (distance, durée, puissance moyenne, trace) sont synchronisées en un tap. Il faut créer une application personnelle sur [strava.com/settings/api](https://www.strava.com/settings/api) (gratuit) et saisir le Client ID / Client Secret dans l'app.
- **Garmin (fichier GPX)** : pas d'API personnelle chez Garmin (leur Health API est réservée aux entreprises) → export .gpx depuis [connect.garmin.com](https://connect.garmin.com) (activité → ⚙ → Exporter GPX) puis bouton **Importer un fichier .gpx** dans l'onglet Forme. Le calcul de distance/durée/TSS est fait par l'app.

### Créateur de séances et planificateur (onglets **Semaine** et **Séances**)
- **Générateur de semaine** : un bouton remplit la semaine type — 2 séances de 15 km par jour du lundi au vendredi (dont 2 jours d'intensité : fractionné mardi, tempo jeudi), **sortie longue le samedi** (au choix : 2 h 30 dehors ou home trainer), dimanche libre. Les jours déjà remplis ne sont pas modifiés.
- **Plusieurs séances par jour** : matin/soir, sports mélangés, suppression séance par séance.
- **Catalogue de séances suggérées** (à la manière de l'onglet Entraînement de Strava) :
  - *Vélo* : spin de récupération 15 km, vélo de base 15 km, endurance progressive, tempo soutenu, fractionné court, seuil, home trainer sweet spot, sortie longue 2 h 30
  - *Course à pied* : footing 30 min, fractionné 8 × 400 m, seuil 2 × 10 min, sortie longue 1 h
  - *Musculation* : corps entier, tronc solide (abdos/gainage), impacts et atterrissages (spécifique course), puissance membres inférieurs
- **Éditeur structuré** : blocs échauffement / continu / intervalles (répétitions + récupération) / retour au calme, plage de puissance % FTP (vélo) ou % allure seuil (course), séries × durée (muscu), profil de puissance en direct.
- **Détail de séance** : profil, stats adaptées au sport, watts cibles bloc par bloc (si FTP renseignée).
- **Profil** : FTP + zones d'entraînement + objectif.
- **100 % local** : persistance Room, jetons Strava stockés sur le téléphone uniquement.

## Le calcul de forme en bref

- **TSS** (charge d'une sortie) = heures × (puissance moyenne / FTP)² × 100 ; sans capteur de puissance, intensité estimée à 0.6.
- **Fitness (CTL)** : moyenne glissante exponentielle du TSS sur ~42 jours.
- **Fatigue (ATL)** : même calcul sur ~7 jours.
- **Forme = Fitness − Fatigue** : positive → frais, négative → fatigué. C'est ce nombre qui pilote les suggestions.

## Stack technique

| Élément | Choix |
|---|---|
| Langage | Kotlin 1.9 |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM (ViewModel + StateFlow + Repository) |
| Persistance | Room (KSP), migration v1→v2→v3→v4 |
| Strava | OAuth2 + REST via HttpURLConnection (zéro dépendance) |
| Min SDK | 26 (Android 8.0) |

## Structure

```
app/src/main/java/com/velocoach/app/
├── MainActivity.kt              # Navigation, onglets, retour OAuth Strava
├── VeloCoachApp.kt              # Application, DB, repository, données d'exemple
├── data/
│   ├── Model.kt                 # Entités Room (séance, bloc, planning, activité) + relations
│   ├── AppDatabase.kt           # Base + DAOs + migrations
│   └── WorkoutRepository.kt     # Accès données
├── domain/
│   ├── WorkoutMath.kt           # Durées, intensité moyenne, formatage, semaines
│   ├── TrainingMath.kt          # TSS, CTL/ATL, forme, volumes
│   ├── WorkoutSuggester.kt      # Règles de séances conseillées (selon la forme)
│   ├── WorkoutTemplates.kt      # Catalogue vélo / course / muscu
│   ├── WeeklyPlanner.kt         # Générateur de semaine 2×15 km + week-end
│   └── Sports.kt                # Libellés et conventions par sport
├── strava/
│   ├── StravaClient.kt          # OAuth + API activités (HttpURLConnection)
│   ├── StravaPrefs.kt           # Jetons stockés localement
│   └── OAuthCallback.kt         # Réception du code velocoach://oauth
├── util/
│   ├── GpxImporter.kt           # Lecture des fichiers .gpx
│   ├── PolylineDecoder.kt       # Traces Strava (encoded polyline)
│   └── PointsJson.kt            # Sérialisation des points GPS
└── ui/
    ├── components/              # Profil de puissance, trace GPS (Canvas), labels
    ├── plan/                    # Écran Semaine (planning)
    ├── library/                 # Écran Séances (bibliothèque)
    ├── insights/                # Écran Forme (analyse + import + suggestions)
    ├── detail/                  # Écran Détail
    ├── editor/                  # Éditeur de séance
    └── theme/                   # Thème Material 3
```

## Configurer Strava (une fois, ~5 minutes)

1. Connecte-toi sur [strava.com/settings/api](https://www.strava.com/settings/api) et crée une application (nom libre ; « Site web » et « Domaine de callback » peuvent être remplis avec n'importe quelle valeur, par ex. `localhost`).
2. Récupère ton **Client ID** et ton **Client Secret**.
3. Dans l'app, onglet **Forme → Connecter Strava**, saisis-les et autorise dans le navigateur. L'app revient automatiquement.

## Compiler et lancer

1. Ouvrir le dossier dans **Android Studio** (Hedgehog ou plus récent).
2. Laisser Gradle synchroniser.
3. Lancer la configuration `app` sur un émulateur ou un appareil (API 26+).

En ligne de commande : `./gradlew assembleDebug` (APK dans `app/build/outputs/apk/debug/`).

## Installer l'APK sur un téléphone

**Option A — depuis Android Studio (le plus simple)**

1. `git pull origin main` puis **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
2. Clique sur **locate** dans la notification (ou `app/build/outputs/apk/debug/app-debug.apk`).
3. Transfère `app-debug.apk` sur le téléphone (e-mail, Drive, câble USB), puis touche le fichier et accepte « Installer depuis des sources inconnues ».

**Option B — télécharger l'APK depuis GitHub (automatique)**

Chaque mise à jour du déclenche une compilation GitHub Actions : ouvre
[github.com/Rhum-2/VeloCoach/actions](https://github.com/Rhum-2/VeloCoach/actions),
clique sur le dernier run **Build APK** et télécharge l'artefact **velocoach-debug-apk**.

## Exercices nommés (musculation façon Strava)

Chaque bloc de musculation porte un **nom d'exercice** (« Squats au poids du corps », « Pompes », « Planche »...) : visible dans le détail, l'éditeur et le planning. Dans l'éditeur, touche un bloc muscu pour renommer l'exercice, régler les séries, la durée d'une série et la récupération. La base de données migre automatiquement (v4 → v5, champ `label`).

## Ajouter une séance n'importe quel jour

- Sur l'onglet **Semaine**, touche un jour (même déjà rempli) : « Assigner une séance » liste ta bibliothèque, et « **+ Nouvelle séance (catalogue vélo / course / muscu)** » crée une séance du catalogue et la place directement sur ce jour.
- La course à pied et la muscu se combinent librement avec le vélo, matin et soir.

## Exporter vers Garmin Connect (.fit)

1. Ouvre une séance (détail) → **« Exporter vers Garmin (.fit) »**.
2. Envoie le fichier où tu veux : à toi-même par e-mail, Google Drive, ou directement via l'app Garmin Connect (« Partager » → Garmin Connect) — ou importe-le sur [connect.garmin.com](https://connect.garmin.com) → **Entraînement → Séances → Importer**.
3. La séance apparaît dans ta bibliothèque Garmin avec sa structure complète (échauffement, efforts % FTP, récupérations, retour au calme) et se synchronise ensuite sur ta montre/compteur.

L'encodeur FIT (`FitWorkoutEncoder.kt`) est écrit en Kotlin pur : fichier workout FIT officiel (FileId / Workout / WorkoutStep), cibles puissance en % FTP, intervalles étendus en steps effort/récup.

## Feuille de route

1. **Guide d'exécution** : lecteur de séance pas-à-pas avec alertes de transitions.
2. **Plan sur plusieurs semaines** : progression automatique de la charge vers un objectif daté.
3. **Capteurs Bluetooth** : home trainers FTMS, capteurs puissance/cadence/cardio.
4. **Export .zwo** : exporter les séances structurées vers Zwift (l'export .fit est livré).
5. **Suivi GPS en direct** : le service d'enregistrement reste disponible dans le code pour une réactivation future.

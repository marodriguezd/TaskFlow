<div align="center">
  <img src="assets/generated/taskflow-128.png" alt="logo TaskFlow" height="96" />
</div>

# TaskFlow

Un gestionnaire de tâches de bureau léger et multiplateforme avec minuteurs de style Pomodoro, construit avec Java 21 et JavaFX. Les tâches sont persistées localement dans SQLite, et l'application est livrée comme paquet natif avec un runtime Java embarqué — l'utilisateur final n'a pas besoin de Java installé.

[![CI](https://github.com/marodriguezd/TaskFlow/actions/workflows/ci.yml/badge.svg)](https://github.com/marodriguezd/TaskFlow/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/marodriguezd/TaskFlow)](https://github.com/marodriguezd/TaskFlow/releases/latest)
[![License: GPL-3.0-only](https://img.shields.io/badge/License-GPL--3.0--only-blue.svg)](LICENSE)

[English](README.md) · [Español](README_ES.md) · [Deutsch](README_DE.md) · Français · [Italiano](README_IT.md) · [中文](README_ZH.md)

## Captures d'écran

| Thème sombre | Thème clair |
| --- | --- |
| ![TaskFlow thème sombre](docs/TaskFlow-dark.png) | ![TaskFlow thème clair](docs/TaskFlow-light.png) |

## Fonctionnalités

- **Gestion des tâches** — créer, modifier, terminer et supprimer des tâches
- **Priorités** — assigner un niveau de priorité à chaque tâche
- **Minuteurs Pomodoro** — comptes à rebours par tâche
- **Invariant minuteur unique** — démarrer un minuteur met automatiquement en pause tout autre minuteur en cours (pause auto)
- **Suivi de progression** — barre de progression visuelle de la session active
- **Historique et restauration** — les tâches terminées et supprimées sont journalisées dans un historique avec possibilité de les restaurer
- **Internationalisation** — interface en 6 langues (English, Español, Deutsch, Français, Italiano, 中文简体) avec bascule en direct, détection de la langue du système au premier lancement et anglais comme repli déterministe
- **Persistance SQLite** — toutes les tâches, l'historique et les préférences sont stockés localement dans une base SQLite
- **Bascule de thème** — thèmes clair et sombre avec style Apple Liquid Glass et translucidité native des fenêtres
- **Mode toujours visible** — épinglage de fenêtre commutable
- **Géométrie persistante** — la position et la taille de la fenêtre sont mémorisées entre sessions
- **Notification sonore** — une cloche optionnelle retentit à la fin d'un minuteur (remplaçable ; une copie WAV intégrée maintient la sonnerie lorsque le backend multimédia du système ne sait pas décoder le MP3). Le bouton haut-parleur de l'en-tête l'active ou la coupe, et le choix est conservé

## Technologie

| Domaine | Technologie |
| --- | --- |
| Langage | Java 21 |
| Boîte à outils UI | JavaFX 21 |
| Build | Gradle (Kotlin DSL, wrapper inclus) |
| Persistance | SQLite via JDBC (`sqlite-jdbc`) |
| Tests | JUnit 6, AssertJ, JaCoCo (minimum 45 % de couverture de lignes) |
| Style de code | Spotless avec Google Java Format |
| Empaquetage | `jpackage` avec runtime Java 21 embarqué |
| Journalisation | SLF4J + Logback |
| Internationalisation | `ResourceBundle` Java (UTF-8, 6 locales) |

Le pipeline CI compile, teste, vérifie le formatage et empaquette l'application sur Ubuntu, Windows et macOS.

## Architecture

Le code suit une structure en couches avec séparation claire entre présentation, services applicatifs, modèle de domaine, persistance et intégration plateforme. Racine des paquets : `com.marodriguezd.taskflow`.

```
com.marodriguezd.taskflow
├── TaskFlowApp           # Point d'entrée de l'application JavaFX
├── TaskFlowLauncher      # Lanceur avec main() statique
├── domain/               # Classes du modèle pur, sans dépendances framework
│   ├── Task, Priority
│   ├── HistoryItem, HistoryEventType
│   ├── ThemeMode, UserPreferences, WindowGeometry
├── persistence/          # Accès aux données SQLite
│   ├── DatabaseManager               # Gestion connexion et schéma
│   ├── TaskRepository / SqliteTaskRepository
│   ├── HistoryRepository / SqliteHistoryRepository
│   ├── PreferenceRepository / SqlitePreferenceRepository
│   └── PersistenceException
├── service/              # Services applicatifs/métier
│   ├── TaskService       # Cas d'usage et validation des tâches
│   ├── TimerService      # Minuteurs, un seul minuteur actif
│   ├── PlatformService   # Détection OS, répertoires de données, défauts
│   ├── SoundService      # Audio de fin de minuteur
│   └── ValidationException
├── ui/                   # Couche de présentation JavaFX
│   ├── MainWindow
│   ├── component/        # HeaderView, TaskCardView, ProgressBarView,
│   │                     # EmptyStateView, Icons
│   ├── dialog/           # AddTaskDialog, EditTaskDialog, HistoryDialog,
│   │                     # AboutDialog
│   ├── i18n/             # Messages, LocaleManager, Languages, PriorityLabels
│   └── theme/            # ThemeManager, UIConstants
└── util/                 # DateTimeUtil, TimeFormatter
```

- **`ui`** ne connaît pas JDBC ; il parle à **`service`**, qui orchestre **`domain`** et **`persistence`**.
- **`domain`** est sans dépendances et entièrement unit-testable.
- **`persistence`** est la seule couche qui touche SQLite, exposée via des interfaces de dépôt.
- **`service.PlatformService`** isole tout comportement spécifique au système d'exploitation (répertoires de données, conventions de fenêtrage, état d'épinglage par défaut).

Les ressources vivent dans leurs modules de couche : les thèmes CSS (`css/base.css`, `css/light.css`, `css/dark.css`) et les bundles de traduction (`i18n/messages*.properties`) dans `ui/src/main/resources`, le son de notification par défaut (`assets/bell.mp3` et la copie de secours `assets/bell.wav` pour les backends sans support MP3) dans `service/src/main/resources`, et les icônes (`assets/`) et la configuration Logback dans `app/src/main/resources`.

## Démarrage

### Prérequis

- Un JDK 21 (le toolchain Gradle le localise ou le provisionne)

### Exécution en développement

```bash
./gradlew run
```

### Commandes courantes

```bash
./gradlew test             # Exécuter la suite de tests
./gradlew spotlessCheck    # Vérifier le formatage du code
./gradlew spotlessApply    # Appliquer le formatage du code
./gradlew build            # Compiler, tester et assembler
./gradlew jpackageImage    # Construire une image standalone avec jpackage
./gradlew jpackagePackage  # Construire un paquet natif (msi/dmg/AppImage) pour l'OS courant
```

L'image empaquetée est écrite dans `build/dist/TaskFlow` et peut être lancée directement :

```bash
./build/dist/TaskFlow/bin/TaskFlow
```

## Distribution

`./gradlew jpackageImage` produit une image d'application autonome via [`jpackage`](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jpackage.html). L'image embarque un runtime Java 21, donc **l'utilisateur final n'a pas besoin de Java installé** pour exécuter l'application empaquetée.

`./gradlew jpackagePackage` construit un installateur natif pour le système d'exploitation courant :

| OS | Type de paquet |
| --- | --- |
| Windows | `.msi` |
| macOS | `.dmg` |
| Linux | `.AppImage` (x86_64 ; nécessite un userspace Linux compatible et des bibliothèques desktop/runtime) |

TaskFlow fonctionne sur Windows, Linux et macOS. Les workflows GitHub Actions (`.github/workflows/ci.yml`, `.github/workflows/release.yml`) compilent et empaquettent l'application sur les trois plateformes.

### Publications

> [!NOTE]
> **Dernière : [TaskFlow v1.1.1](https://github.com/marodriguezd/TaskFlow/releases/tag/v1.1.1)** — la version Verdigris : les deux thèmes Liquid Glass reteintés avec la palette maison échantillonnée depuis Project Mountain (vert doux sur ardoise profonde), un bouton haut-parleur dans l’en-tête pour le carillon du minuteur et tout le rafraîchissement 1.1.0 — états d’interaction complets, opérations de tâches hors du thread d’interface, sauvegardes automatiques avant chaque migration avec récupération par quarantaine — dans des paquets natifs avec Java 21 pour Windows (`.msi`), Linux (`.AppImage`) et macOS (`.dmg`, Apple Silicon), avec checksums SHA-256 pour vérifier chaque téléchargement.

Les publications officielles sont générées automatiquement sur la [page GitHub Releases](https://github.com/marodriguezd/TaskFlow/releases) quand un tag `vMAJEUR.MINEUR.PATCH` est poussé (p. ex. `v1.0.0`). Le pipeline :

1. valide le format du tag, sa correspondance avec la version du projet Gradle et son pointage vers le commit compilé ;
2. compile et teste l'application sur runners Windows, Linux et macOS ;
3. produit l'installateur natif de chaque plateforme avec `jpackage` ;
4. vérifie un sceau de provenance `RELEASE_VERSION` embarqué dans chaque artefact ;
5. publie une GitHub Release stable avec les paquets `.msi`, `.AppImage` et `.dmg` plus `checksums.txt` SHA-256.

Chaque installateur embarque un runtime Java 21, donc l'utilisateur final n'a pas besoin de Java installé.

## Données

TaskFlow stocke toutes les données utilisateur dans un répertoire par utilisateur contenant la base SQLite (`taskflow.db`) et le son de notification (`bell.mp3`). L'emplacement dépend de la plateforme :

| Plateforme | Répertoire de données |
| --- | --- |
| Windows | `%APPDATA%\TaskFlow` |
| macOS | `~/Library/Application Support/TaskFlow` |
| Linux | `$XDG_DATA_HOME/TaskFlow`, repli vers `~/.TaskFlow` |

Si un répertoire hérité `~/.TaskFlow` existe déjà, il est conservé comme répertoire de données par continuité.

## Langue

L'interface TaskFlow existe en exactement six langues :

| Langue | Étiquette |
| --- | --- |
| Anglais | `en` |
| Espagnol | `es` |
| Allemand | `de` |
| Français | `fr` |
| Italien | `it` |
| Chinois simplifié | `zh-Hans` |

- **Bascule en direct** — choisissez une langue depuis le bouton globe dans l'en-tête ; toute l'UI (y compris l'état ouvert comme le badge de tâches et les infobulles) est re-rendue aussitôt, sans redémarrage.
- **Persistant par utilisateur** — le choix est stocké dans la table `preferences` (clé `language`) comme étiquette BCP 47 indépendante de la locale. Les bases existantes de versions antérieures n'ont besoin d'aucune migration : la clé est simplement ajoutée à la première sauvegarde.
- **Détection au premier lancement** — au premier lancement la langue est détectée depuis la locale du système. Les langues non supportées (dont le portugais et toute langue non livrée) retombent à l'anglais ; les locales de chinois traditionnel retombent aussi à l'anglais, seul le chinois simplifié étant livré.
- **Anglais comme repli déterministe** — les traductions vivent dans `ui/src/main/resources/i18n/messages*.properties` ; toute clé manquante résout vers le bundle anglais de base, et une clé manquante partout est retournée telle quelle (journalisée une fois) au lieu de planter. La suite de tests exige que ces six bundles existent exactement et soient complets (parité des clés et des placeholders).
- **Non traduit** — les logs, les valeurs de base, les codes de priorité/historique et les identifiants internes restent en anglais indépendant de la locale pour compatibilité des données.

## Migration

**Mise à niveau du schéma.** La version 2 du schéma est une mise à niveau additive : elle crée la table registre `legacy_sources` et ajoute des colonnes de provenance nullables et des index à `tasks` et `history`. Les tâches, l’historique, les préférences, la géométrie, la langue et le son existants sont préservés sans changement, et la mise à niveau est idempotente. Les lignes écrites avant la version 2 conservent une provenance `NULL`, car leur origine n’est pas démontrable. Le registre et les colonnes restent dans le schéma pour que les bases écrites par les versions antérieures continuent de fonctionner sans changement ; les versions actuelles n’importent plus les fichiers de données JSON antérieurs à la 2.0.

## Développement

- **Formatage** imposé avec Spotless (Google Java Format, style AOSP). Exécutez `./gradlew spotlessApply` avant de commiter ; la CI échoue sur violations de `spotlessCheck`.
- **Tests** avec JUnit 6 et AssertJ : couvrent le modèle de domaine, les services, les dépôts, l'internationalisation (complétude des bundles, repli, détection de langue), les cas limites des minuteurs, le comportement schéma/transactions, la récupération de géométrie et un flux applicatif de bout en bout. JaCoCo exige un seuil minimum de 45 % de couverture de lignes. Les tests tournent headless — sans écran ni toolkit JavaFX. La CI vérifie l'image empaquetée et ses ressources et démarre/arrête l'application sur les trois plateformes (Xvfb sous Linux). `python3 tools/upgrade_check.py` démarre l'application empaquetée avec une vraie base v1 (fixture `persistence/src/test/resources/schema-v1.sql`) et vérifie la mise à niveau v2, la conservation des données et la provenance NULL. `python3 tools/data_preservation_check.py` enregistre la base, `bell.mp3` et une tâche sentinelle, supprime le paquet installé (désinstallation MSI, `.app` copiée, AppImage) et vérifie que les données survivent intactes. Sous Linux, `python3 tools/acceptance_check.py` pilote l'application empaquetée sur un affichage Xvfb privé, avec profil jetable et un PCM ALSA fichier privé : CRUD, minuteurs, historique, persistance du thème/de la langue/géométrie, le bouton de son de l'en-tête et les chemins son activé/désactivé/corrompu/absent, en exigeant des **échantillons capturés non silencieux** à la lecture et le silence lorsque le son est désactivé, sans utiliser votre bureau, votre souris ni votre carte son. L'audibilité physique et la qualité visuelle restent des vérifications manuelles.

## Licence

TaskFlow — Copyright (C) 2026 Miguel Ángel Rodríguez Dalí (@marodriguezd).

Ce programme est un logiciel libre : vous pouvez le redistribuer et/ou le modifier selon les termes de la Licence Publique Générale GNU publiée par la Free Software Foundation, version 3 de la Licence. Ce programme est distribué dans l’espoir qu’il sera utile, mais SANS AUCUNE GARANTIE ; sans même la garantie implicite de QUALITÉ MARCHANDE ou d’ADÉQUATION À UN USAGE PARTICULIER. Voir la [Licence Publique Générale GNU](LICENSE) pour plus de détails.

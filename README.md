# Androlive

Compagnon virtuel pour Android, façon Tamagotchi : une seule créature, mignonne et un peu absurde, qui continue de vivre quand l'application est fermée.

Projet personnel, sans publicité, sans paiement et sans collecte de données.

## État

Le MVP est complet (étape 6) : une vie entière, de l'œuf à la tombe. L'ancien part paisiblement entre 40 et 50 jours ; une créature délaissée meurt après 72 h de détresse, jamais par surprise. L'écran de tombe montre le nom, la forme, l'âge, une épitaphe tirée de son caractère et les stats de sa vie. La tombe reste seule pour la nuit ; au prochain 7 h, un œuf apparaît dessus, avec un souvenir de la créature précédente. Les tombes s'accumulent dans un petit cimetière.

Déjà en place : traits de caractère secrets et cicatrices, météo simulée avec Rhume et Coup de chaleur, 3 espèces (Bulbe, Plumo, Motte) choisies à l'œuf, cycle de vie (bébé, ado, adulte, ancien), formes selon les soins, maladies cosmétiques, détresse et mort après 72 h d'abandon, journal d'absence, notifications (3 par jour au plus, jamais la nuit).

Depuis : la partie survit aux mises à jour (migrations de base), un carnet d'évolution montre les 18 formes (celles déjà vues sont dessinées), et la page « La lignée » range chaque créature par génération. Un ancien bien soigné pond un œuf : parent et enfant vivent ensemble (compagnie, rhume qui passe de l'un à l'autre, repas chipé), et l'enfant prend la suite quand le parent s'en va. Toutes les une à deux semaines, un colocataire passe un à trois jours (un escargot philosophe, un pigeon agent immobilier…) : il n'a que faim et humeur, ne meurt jamais, et repart content ou furieux.

Interactions : glisser le doigt sur la créature la caresse (elle ferme les yeux et se penche vers la main), une pichenette la fait sursauter, trois d'affilée la font rire ; son regard suit le doigt. Chaque action a sa vibration et une réplique dans la voix de l'espèce.

On peut aussi lui écrire. Les ordres simples (« à table », « au bain », « bonne nuit ») sont compris sans IA et passent par le moteur comme les boutons. La réponse vient de Gemini Nano sur le téléphone (gratuit, hors ligne), ou de Gemini en ligne avec une clé API (option désactivée par défaut), ou des textes écrits quand aucune IA ne répond. L'IA ne fait que parler : elle ne touche jamais à la simulation. Réglages dans « Voix de la bestiole ».

## Principes

- **Simulation honnête** : tout se calcule à partir des horodatages (`maintenant - dernière mise à jour`). Aucun minuteur ne tourne en arrière-plan.
- **Moteur pur** : la logique du jeu vit dans un module Kotlin sans Android, testé en unitaire. Trois jours d'absence se simulent en quelques millisecondes.
- **Déterministe** : rejouer la même période donne exactement le même résultat.

## Modules

| Module | Rôle | Dépend de |
| --- | --- | --- |
| `:sim` | Moteur de simulation, Kotlin pur (types d'état, `Tuning`, `simulate`, `simulateHousehold`) | rien |
| `:data` | Base Room (`household`, `creature`, `care_event`) et `GameRepository`, qui simule puis sauvegarde en une transaction | `:sim` |
| `:app` | Interface Jetpack Compose | `:data` |

## Construire

Prérequis : Android Studio récent (JDK 17 ou plus, SDK Android 37).

```bash
./gradlew :sim:test          # tests du moteur
./gradlew :app:installDebug  # installe l'app sur un téléphone branché
```

## Technique

Kotlin, Jetpack Compose, Room, JUnit 5. WorkManager arrivera avec les rappels (étape 3).

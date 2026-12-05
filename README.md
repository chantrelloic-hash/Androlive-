# Androlive

Compagnon virtuel pour Android, façon Tamagotchi : une seule créature, mignonne et un peu absurde, qui continue de vivre quand l'application est fermée.

Projet personnel, sans publicité, sans paiement et sans collecte de données.

## État

Étape 5 du MVP : les traits de caractère. La créature se forge une personnalité selon la façon dont on s'occupe d'elle : Joueur, Câlin, Siesteur, Gourmand, Maniaque, Couche-tard, et quatre traits plus sombres (Sauvage, Farouche, Rancunier, Survivant). Les conditions sont secrètes et varient un peu d'une créature à l'autre ; le journal annonce le résultat, jamais la cause. Trois traits au plus, un trait sombre tenu une semaine devient une cicatrice permanente, et les effets restent légers.

Déjà en place : météo simulée avec Rhume et Coup de chaleur, 3 espèces (Bulbe, Plumo, Motte) choisies à l'œuf, cycle de vie (bébé, ado, adulte, ancien), formes selon les soins, maladies cosmétiques, détresse et mort après 72 h d'abandon, journal d'absence, notifications (3 par jour au plus, jamais la nuit).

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

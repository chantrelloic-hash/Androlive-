# Androlive

Compagnon virtuel pour Android, façon Tamagotchi : une seule créature, mignonne et un peu absurde, qui continue de vivre quand l'application est fermée.

Projet personnel, sans publicité, sans paiement et sans collecte de données.

## État

Étape 2 sur 6 du MVP : la boucle jouable. Un écran montre la créature (un placeholder), ses 4 jauges par paliers et deux boutons, Nourrir et Laver. La faim, la propreté, l'humeur et l'énergie évoluent, la créature dort selon les horaires de son espèce, et un journal d'absence raconte ce qui s'est passé pendant que l'app était fermée. Un mode debug fait avancer le temps de 1 h, 12 h ou 3 jours.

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

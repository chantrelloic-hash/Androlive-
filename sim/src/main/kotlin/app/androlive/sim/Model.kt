package app.androlive.sim

import java.time.Instant

/**
 * Lignée de la créature. Au MVP seules les 3 espèces pures existent en jeu ;
 * les hybrides (V3) sont déclarés dès maintenant pour que la base n'ait pas à changer.
 */
enum class Lineage(val isHybrid: Boolean) {
    BULBE(false),
    PLUMO(false),
    MOTTE(false),
    PLOUF(true),
    GADOUE(true),
    PLUMOTTE(true),
}

enum class Phase { EGG, BABY, TEEN, ADULT, ELDER, DEAD }

/** Rôle dans le foyer. Au MVP il n'y a qu'un PRINCIPAL (aucune logique de foyer avant V1). */
enum class Role { PRINCIPAL, PARTNER, CHILD }

enum class Need { HUNGER, CLEAN, MOOD, ENERGY }

/**
 * Paliers d'affichage d'une jauge, du meilleur au pire.
 * Une jauge quitte un palier à l'instant exact où elle atteint son seuil bas
 * (voir [Tuning.tierThresholds]) : 60 exactement est déjà OK, 10 exactement déjà EMPTY.
 */
enum class Tier { GOOD, OK, URGENT, EMPTY }

/** Besoins de 0.0 à 100.0, en Double pour ne pas accumuler d'arrondis ; l'UI arrondit. */
data class Needs(
    val hunger: Double,
    val clean: Double,
    val mood: Double,
    val energy: Double,
) {
    operator fun get(need: Need): Double = when (need) {
        Need.HUNGER -> hunger
        Need.CLEAN -> clean
        Need.MOOD -> mood
        Need.ENERGY -> energy
    }

    fun with(need: Need, value: Double): Needs = when (need) {
        Need.HUNGER -> copy(hunger = value)
        Need.CLEAN -> copy(clean = value)
        Need.MOOD -> copy(mood = value)
        Need.ENERGY -> copy(energy = value)
    }

    companion object {
        val FULL = Needs(100.0, 100.0, 100.0, 100.0)
    }
}

/** État immuable d'une créature. */
data class Creature(
    val id: Long,
    val householdId: Long,
    val role: Role,
    /** 0 à 2 parents ; vide pour le premier de la lignée. */
    val parentIds: List<Long>,
    val generation: Int,
    val name: String,
    /** null tant que l'œuf n'est pas choisi. */
    val lineage: Lineage?,
    val phase: Phase,
    /** Forme actuelle ; null pour un œuf (et pour les hybrides, avant V3). */
    val form: Form? = null,
    /** Éclosion prévue (œuf choisi) ; null sinon. */
    val hatchAt: Instant? = null,
    /** Instant de l'éclosion ; null pour un œuf. */
    val bornAt: Instant?,
    val lastUpdate: Instant,
    val needs: Needs,
    val asleep: Boolean,
    /** Fin prévue du sommeil ; null si éveillé. */
    val sleepUntil: Instant?,
    /** Genre de sommeil en cours ; null si éveillé. */
    val sleepKind: SleepKind?,
    /** Jauge de détresse cachée, 0 à 72. */
    val distress: Double,
    /** Actions des 60 dernières minutes, pour les rendements décroissants. */
    val recentActions: List<ActionRecord> = emptyList(),
    /** Depuis quand chaque jauge est Vide. C'est la référence pour « Vide » dans le moteur. */
    val emptySince: Map<Need, Instant> = emptyMap(),
    /** Maladies actives, et depuis quand (2 au plus). */
    val illnesses: Map<Illness, Instant> = emptyMap(),
    /** Progrès de guérison (repas pour Maigrichon). */
    val cureProgress: Map<Illness, Int> = emptyMap(),
    /** Guérison spontanée prévue (Rhume). */
    val selfCureAt: Map<Illness, Instant> = emptyMap(),
    /** Coup de chaleur : début de la série d'heures au frais en cours ; null sinon. */
    val coolSince: Instant? = null,
    /** Compteurs depuis le début de la phase (pilotent l'évolution). */
    val phaseStats: CareStats = CareStats(),
    /** Compteurs du jour simulé en cours (clos à 4 h locale, deviennent un DayClosed). */
    val dayStats: CareStats = CareStats(),
    /** Début du jour simulé en cours ; null = pas encore commencé (œuf). */
    val dayStart: Instant? = null,
    /** Départ de vieillesse, tiré à l'entrée en ELDER. */
    val elderDeathAt: Instant? = null,
    val diedAt: Instant? = null,
    val deathCause: DeathCause? = null,
    // ---- Traits (étape 5) ----
    /** 3 au plus, du plus ancien au plus récent. */
    val traits: List<ActiveTrait> = emptyList(),
    /** Trait sombre devenu permanent ; un seul par vie, hors des 3. */
    val scar: Trait? = null,
    /** Les derniers jours clos (3 au plus), du plus ancien au plus récent. */
    val recentDays: List<CareStats> = emptyList(),
    /** Dernière action du joueur (ou l'éclosion) : mesure les absences. */
    val lastActionAt: Instant? = null,
    /** Rappel envoyé, en attente d'une réponse. */
    val pendingReminderAt: Instant? = null,
    /** Rappels ignorés d'affilée ; toute action remet à zéro. */
    val ignoredReminders: Int = 0,
    /** A atteint la détresse 48 et n'en est pas encore revenu. */
    val reachedWill: Boolean = false,
    // ---- Une vie (étape 6) ----
    /** Actions de toute la vie, pour la tombe. */
    val lifeStats: CareStats = CareStats(),
    /** Plus longue absence du joueur entre deux actions. */
    val longestAbsence: java.time.Duration = java.time.Duration.ZERO,
    /** Souvenir hérité de la créature précédente ; null pour la toute première. */
    val heirloom: Souvenir? = null,
    // ---- Lignée (V1.2) ----
    /** Cicatrice du parent, portée à moitié d'effet ; null pour un premier de lignée. */
    val familyTrait: Trait? = null,
    // ---- Colocataires (V1.3) ----
    /** Colocataires repartis après avoir été nourris au moins une fois (Hospitalier). */
    val lodgersFed: Int = 0,
    /** Colocataires repartis sans avoir rien mangé (Territorial). */
    val lodgersIgnored: Int = 0,
)

/** Statistiques de soin sur une période. */
data class CareStats(
    /** Somme de (score instantané × heures). */
    val careIntegral: Double = 0.0,
    val hours: Double = 0.0,
    /** Heures avec au moins 2 jauges Vides. */
    val neglectHours: Double = 0.0,
    val actions: Map<ActionType, Int> = emptyMap(),
    val habits: Map<Habit, Int> = emptyMap(),
) {
    /** Score de soin moyen sur la période, 0 à 100 ; 100 si la période est vide. */
    val careScore: Double get() = if (hours > 0) careIntegral / hours else 100.0

    val totalActions: Int get() = actions.values.sum()

    fun count(action: ActionType): CareStats = copy(actions = actions + (action to (actions[action] ?: 0) + 1))

    fun count(habit: Habit): CareStats = copy(habits = habits + (habit to (habits[habit] ?: 0) + 1))
}

enum class SleepKind {
    /** Nuit (fenêtre de sommeil de l'espèce) : jusqu'à la fin de la fenêtre, et jusqu'à énergie 100. */
    NIGHT,
    /** Sieste hors fenêtre : 1 h au plus. */
    NAP,
    /** Écroulé d'épuisement (énergie 0) : jusqu'à énergie 60. */
    COLLAPSE,
}

/** Actions du joueur. */
enum class ActionType { FEED_MEAL, FEED_TREAT, FEED_ODD, WASH, PLAY, BED, PET, HEAL }

data class ActionRecord(val type: ActionType, val at: Instant)

/**
 * Maladies du MVP. Aucune ne tue ni ne touche la détresse. [healable] : guérie par Soigner.
 * Moisi : laver ; Maigrichon : 2 repas ; Rhume : seul en 24 à 36 h, ou Soigner ;
 * Coup de chaleur : laver, ou 3 h d'affilée au frais.
 */
enum class Illness(val healable: Boolean) {
    MOISI(false),
    MAIGRICHON(false),
    RHUME(true),
    COUP_DE_CHALEUR(false),
}

enum class DeathCause { NEGLECT, OLD_AGE }

/** Foyer : 1 à 3 créatures vivantes, au plus une par rôle. Au MVP, un seul PRINCIPAL. */
data class Household(
    val id: Long,
    val members: Map<Role, Creature>,
    /** Graine de la météo, tirée une fois à la création du foyer. */
    val weatherSeed: Long = 0L,
    /** Colocataire de passage ; il ne compte pas parmi les membres. */
    val lodger: Lodger? = null,
    /** Prochaine visite ; null tant que personne n'est éclos. */
    val nextGuestAt: Instant? = null,
)

data class SimResult(val state: Creature, val events: List<SimEvent>)

data class HouseholdResult(
    val household: Household,
    /** Événements par id de créature, dans l'ordre chronologique. */
    val events: Map<Long, List<SimEvent>>,
    /** Créatures sorties du foyer pendant la période (mortes alors qu'un autre vit encore) : à sauvegarder aussi. */
    val left: List<Creature> = emptyList(),
    /**
     * Œuf pondu (id 0, pas encore en base). La simulation s'est arrêtée à la ponte :
     * l'appelant l'enregistre puis relance la simulation jusqu'au bout.
     */
    val laid: Creature? = null,
)

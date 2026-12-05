package app.androlive.sim

import java.time.Duration
import java.time.LocalTime

/** Multiplicateurs par besoin (1.0 = neutre). */
data class NeedFactors(
    val hunger: Double = 1.0,
    val clean: Double = 1.0,
    val mood: Double = 1.0,
    val energy: Double = 1.0,
) {
    operator fun get(need: Need): Double = when (need) {
        Need.HUNGER -> hunger
        Need.CLEAN -> clean
        Need.MOOD -> mood
        Need.ENERGY -> energy
    }

    companion object {
        val NEUTRAL = NeedFactors()
    }
}

/**
 * Toutes les constantes à calibrer, au même endroit (voir la Spec de simulation).
 * Les valeurs par défaut sont celles de la spec.
 */
data class Tuning(
    /** Baisse de base par heure, éveillé. */
    val baseDecayPerHour: Map<Need, Double> = mapOf(
        Need.HUNGER to 100.0 / 12,
        Need.CLEAN to 100.0 / 24,
        Need.MOOD to 100.0 / 36,
        Need.ENERGY to 100.0 / 16,
    ),
    val lineageFactors: Map<Lineage, NeedFactors> = mapOf(
        Lineage.BULBE to NeedFactors(hunger = 0.8, clean = 1.5, mood = 0.6, energy = 1.0),
        Lineage.PLUMO to NeedFactors(hunger = 1.4, clean = 0.8, mood = 1.4, energy = 1.2),
        Lineage.MOTTE to NeedFactors(hunger = 0.6, clean = 0.4, mood = 0.8, energy = 0.7),
        Lineage.PLOUF to NeedFactors(hunger = 1.1, clean = 1.15, mood = 1.0, energy = 1.1),
        Lineage.GADOUE to NeedFactors(hunger = 0.7, clean = 0.95, mood = 0.7, energy = 0.85),
        Lineage.PLUMOTTE to NeedFactors(hunger = 1.0, clean = 0.6, mood = 1.1, energy = 0.95),
    ),
    /** L'œuf n'a pas de besoins : il n'est pas simulé du tout. */
    val phaseFactors: Map<Phase, NeedFactors> = mapOf(
        Phase.BABY to NeedFactors(hunger = 1.3, energy = 1.2),
        Phase.TEEN to NeedFactors.NEUTRAL,
        Phase.ADULT to NeedFactors.NEUTRAL,
        Phase.ELDER to NeedFactors(energy = 1.3),
    ),
    /** Multiplicateur de baisse pendant le sommeil (l'énergie, elle, remonte). */
    val asleepFactors: NeedFactors = NeedFactors(hunger = 0.6, clean = 0.5, mood = 0.5, energy = 0.0),
    /** L'humeur baisse de 5 / h de plus par jauge Vide autre qu'elle-même. */
    val moodDecayPerEmptyGauge: Double = 5.0,
    /** Éveillé pendant sa fenêtre de sommeil : l'énergie baisse 1,5 fois plus vite. */
    val awakeInWindowEnergyFactor: Double = 1.5,
    val sleepEnergyGainPerHour: Double = 20.0,
    /** Pendant la fenêtre, une créature éveillée s'endort seule à ce niveau d'énergie. */
    val windowSleepEnergy: Double = 30.0,
    /** Écroulé à énergie 0, il dort jusqu'à ce niveau. */
    val collapseWakeEnergy: Double = 60.0,
    val napDuration: Duration = Duration.ofHours(1),
    /** Fenêtres de sommeil en heure locale ; une fenêtre peut passer minuit. */
    val sleepWindows: Map<Lineage, List<SleepWindow>> = mapOf(
        Lineage.BULBE to listOf(SleepWindow(9, 0, 17, 0)),
        Lineage.PLUMO to listOf(SleepWindow(21, 0, 7, 0)),
        Lineage.MOTTE to listOf(SleepWindow(22, 0, 8, 0), SleepWindow(14, 0, 15, 30)),
        Lineage.PLOUF to listOf(SleepWindow(3, 0, 9, 0), SleepWindow(14, 0, 16, 0)),
        Lineage.GADOUE to listOf(SleepWindow(22, 0, 6, 0)),
        Lineage.PLUMOTTE to listOf(SleepWindow(21, 30, 7, 30)),
    ),
    /** Motte n'aime pas être trop propre : au-dessus de ce seuil, humeur −2 / h en plus. */
    val motteTooCleanAbove: Double = 90.0,
    val motteTooCleanMoodPerHour: Double = 2.0,
    // ---- Cycle de vie ----
    val hatchDelay: Duration = Duration.ofMinutes(30),
    val teenAge: Duration = Duration.ofDays(2),
    val adultAge: Duration = Duration.ofDays(7),
    val elderAge: Duration = Duration.ofDays(30),
    /** Départ de vieillesse : âge tiré entre ces deux bornes à l'entrée en ELDER. */
    val oldAgeMin: Duration = Duration.ofDays(40),
    val oldAgeMax: Duration = Duration.ofDays(50),
    val teenCaredScore: Double = 60.0,
    val adultCaredScore: Double = 70.0,
    val adultNeglectHours: Double = 24.0,
    val eccentricActionShare: Double = 0.4,
    /** Poids du score de soin instantané : faim, humeur, propreté, énergie. */
    val careWeights: NeedFactors = NeedFactors(hunger = 0.35, clean = 0.20, mood = 0.25, energy = 0.20),
    /** Heure locale de clôture du jour simulé. */
    val dayCloseHour: Int = 4,
    // ---- Détresse ----
    val distressRisePerHour: Double = 1.0,
    val distressFallPerHour: Double = 2.0,
    val distressFading: Double = 24.0,
    val distressWill: Double = 48.0,
    val distressDeath: Double = 72.0,
    // ---- Maladies ----
    val moisiAfter: Duration = Duration.ofHours(6),
    val maigrichonAfter: Duration = Duration.ofHours(12),
    val maigrichonCureMeals: Int = 2,
    val maxIllnesses: Int = 2,
    /** Rhume : froid (sous [coldBelowC]) ou pluie, et propreté ou énergie basses. */
    val rhumeCleanBelow: Double = 50.0,
    val rhumeEnergyBelow: Double = 30.0,
    val rhumeChancePerHour: Double = 0.02,
    val rhumeChancePlumo: Double = 0.04,
    /** Le Rhume guérit seul après une durée tirée entre ces deux bornes. */
    val rhumeMin: Duration = Duration.ofHours(24),
    val rhumeMax: Duration = Duration.ofHours(36),
    /** Coup de chaleur : au-dessus de [heatAboveC] avec la faim sous ce seuil. */
    val heatHungerBelow: Double = 40.0,
    val heatChancePerHour: Double = 0.03,
    /** Guéri après ce temps passé d'affilée sous [heatCoolBelowC]. */
    val heatCoolBelowC: Double = 28.0,
    val heatCoolFor: Duration = Duration.ofHours(3),
    /** Effets des maladies (× sur la baisse) ; le produit est borné à [illnessFactorMax]. */
    val illnessEffects: Map<Illness, NeedFactors> = mapOf(
        Illness.RHUME to NeedFactors(hunger = 1.2, energy = 1.2),
        Illness.COUP_DE_CHALEUR to NeedFactors(mood = 1.3, energy = 1.3),
    ),
    val illnessFactorMax: Double = 1.3,
    /** Soigner : humeur +3 ; sans maladie à soigner, humeur −1. Une fois par heure au plus. */
    val healMood: Double = 3.0,
    val healRefusedMood: Double = -1.0,
    val healPerHour: Int = 1,
    /** Heure locale où l'œuf apparaît sur la tombe. */
    val newEggHour: Int = 7,
    // ---- Lignée (V1.2) ----
    /** Score adulte minimum pour l'œuf tardif. */
    val lateEggMinScore: Double = 50.0,
    /** Les deux éveillés : humeur + / h chacun. */
    val companyMood: Double = 1.0,
    /** Un éveillé de bonne humeur console l'autre (humeur Urgente ou Vide) : + / h. */
    val consoleMood: Double = 2.0,
    /** Parent en humeur Bonne : l'enfant + / h. */
    val parentGoodChildMood: Double = 1.0,
    /** Rhume transmis : chance / h. */
    val contagionChance: Double = 0.05,
    /** Un éveillé réveille l'autre (sauf écroulé) : chance / h. */
    val companionWakeChance: Double = 0.10,
    /** Repas chipé par l'autre s'il a faim (faim sous ce seuil) et qu'il est éveillé. */
    val stealHungerBelow: Double = 50.0,
    val stealAmount: Double = 10.0,
    /** Effet d'un trait de famille (cicatrice du parent) : part de l'effet normal. */
    val familyTraitShare: Double = 0.5,
    // ---- Colocataires (V1.3) ----
    val guestGapMin: Duration = Duration.ofDays(7),
    val guestGapMax: Duration = Duration.ofDays(14),
    val guestStayMin: Duration = Duration.ofDays(1),
    val guestStayMax: Duration = Duration.ofDays(3),
    /** Hospitalier : les visiteurs restent un jour de plus. */
    val hospitalierExtraStay: Duration = Duration.ofDays(1),
    val lodgerHungerPerHour: Double = 100.0 / 24,
    val lodgerMoodPerHour: Double = 100.0 / 48,
    /** Humeur au départ pour laisser un objet. */
    val lodgerHappyAt: Double = 50.0,
    val lodgerMealHunger: Double = 40.0,
    val lodgerTreatHunger: Double = 15.0,
    val lodgerTreatMood: Double = 10.0,
    val lodgerPlayMood: Double = 20.0,
    /** Visiteurs nourris (Hospitalier) ou ignorés (Territorial) avant le trait, avant facteur. */
    val lodgerTraitCount: Double = 3.0,
    // ---- Traits ----
    /** Facteur de seuil propre à chaque créature : entre 1 − x et 1 + x. */
    val traitJitter: Double = 0.2,
    /** Fenêtre glissante des traits, en jours clos. */
    val traitDays: Int = 3,
    val joueurPlays: Double = 3.0,
    val calinPets: Double = 10.0,
    val siesteurNaps: Double = 2.0,
    val gourmandShare: Double = 0.4,
    val gourmandMinFood: Int = 3,
    val maniaqueWashes: Double = 5.0,
    val coucheTardNights: Int = 2,
    val sauvageInteractions: Double = 2.0,
    val faroucheAbsence: Duration = Duration.ofHours(48),
    val rancunierIgnored: Double = 3.0,
    /** Un rappel sans action pendant ce temps compte comme ignoré. */
    val reminderIgnoredAfter: Duration = Duration.ofHours(2),
    /** Trait sombre tenu ce temps : cicatrice. */
    val scarAfter: Duration = Duration.ofDays(7),
    // Effets, volontairement faibles.
    val joueurMoodFactor: Double = 0.8,
    val sauvageNeedsFactor: Double = 0.9,
    val survivantNeedsFactor: Double = 0.95,
    val calinPetMood: Double = 8.0,
    val gourmandRefusal: Double = 0.2,
    val sauvageFlee: Double = 1.0 / 3,
    val maniaqueCleanBelow: Double = 50.0,
    /** Un lavage compte pour Maniaque si la propreté est déjà au-dessus. */
    val maniaqueCleanAbove: Double = 70.0,
    val maniaqueMood: Double = -10.0,
    val coucheTardShift: Duration = Duration.ofHours(2),
    // ---- Météo ----
    val snowBelowC: Double = 2.0,
    val coldBelowC: Double = 5.0,
    val heatAboveC: Double = 30.0,
    val oddityChance: Double = 1.0 / 150,
    val waveChance: Double = 0.15,
    val waveC: Double = 8.0,
    val weatherFactorMin: Double = 0.7,
    val weatherFactorMax: Double = 1.3,
    /** Probabilité de garder le même temps d'un bloc de 6 h au suivant. */
    val skyStay: Double = 0.6,
    /** Tirage du temps par saison (soleil, nuages, pluie, orage, brouillard). */
    val skyWeights: Map<Season, Map<Sky, Double>> = mapOf(
        Season.WINTER to skies(0.25, 0.35, 0.25, 0.02, 0.13),
        Season.SPRING to skies(0.35, 0.30, 0.25, 0.05, 0.05),
        Season.SUMMER to skies(0.55, 0.20, 0.12, 0.10, 0.03),
        Season.AUTUMN to skies(0.25, 0.30, 0.30, 0.05, 0.10),
    ),
    /** Table Effets par espèce du DESIGN.md (les hybrides arrivent en V3). */
    val skyEffects: Map<Lineage, Map<Sky, NeedFactors>> = mapOf(
        Lineage.BULBE to mapOf(
            Sky.SUN to NeedFactors(clean = 1.2),
            Sky.RAIN to NeedFactors(mood = 0.7),
            Sky.STORM to NeedFactors(mood = 1.1),
            Sky.FOG to NeedFactors(mood = 0.8),
        ),
        Lineage.PLUMO to mapOf(
            Sky.SUN to NeedFactors(mood = 0.8),
            Sky.RAIN to NeedFactors(mood = 1.3),
            Sky.STORM to NeedFactors(energy = 1.2),
            Sky.FOG to NeedFactors(mood = 1.1),
        ),
        Lineage.MOTTE to mapOf(
            Sky.SUN to NeedFactors(energy = 0.9),
            Sky.RAIN to NeedFactors(clean = 1.3, mood = 0.9),
        ),
    ),
    val coldEffects: Map<Lineage, NeedFactors> = mapOf(
        Lineage.BULBE to NeedFactors(energy = 1.3),
        Lineage.PLUMO to NeedFactors(hunger = 1.2, energy = 1.2),
        Lineage.MOTTE to NeedFactors(hunger = 1.1),
    ),
    /** Bulbe : propreté ×1,5 dans le DESIGN.md, ramenée à 1,3 par la borne. */
    val heatEffects: Map<Lineage, NeedFactors> = mapOf(
        Lineage.BULBE to NeedFactors(clean = 1.5),
        Lineage.PLUMO to NeedFactors(hunger = 0.8),
        Lineage.MOTTE to NeedFactors(mood = 1.2),
    ),
    // ---- Actions ----
    val playMood: Double = 25.0,
    val playMoodPlumo: Double = 35.0,
    val playEnergy: Double = -5.0,
    /** À partir du 3e jeu dans l'heure, le gain d'humeur tombe à cette valeur. */
    val playFullEffectPerHour: Int = 2,
    val playReducedMood: Double = 5.0,
    val playRefusedBelowEnergy: Double = 10.0,
    val petMood: Double = 5.0,
    val petMaxPerHour: Int = 10,
    /** Actions : fenêtre des rendements décroissants. */
    val actionMemory: Duration = Duration.ofMinutes(60),
    val mealHunger: Double = 35.0,
    val mealClean: Double = -10.0,
    /** Au-dessus de cette faim, il refuse le repas (« repu ») et boude : humeur −2. */
    val mealRefusedAbove: Double = 95.0,
    val mealRefusedMood: Double = -2.0,
    val treatHunger: Double = 15.0,
    val treatMood: Double = 5.0,
    val treatClean: Double = -5.0,
    /** Au-delà de 2 friandises par heure, plus de gain d'humeur. */
    val treatMoodPerHour: Int = 2,
    /** Aliment bizarre propre à l'espèce (plancton, miette, caillou). */
    val oddHunger: Double = 20.0,
    val oddMood: Double = 3.0,
    /** Deuxième lavage dans l'heure : humeur −3. */
    val secondWashMood: Double = -3.0,
    /** Seuils bas de GOOD, OK et URGENT, dans l'ordre décroissant. */
    val tierThresholds: List<Double> = listOf(60.0, 30.0, 10.0),
    /** Au-delà, la créature est forcément morte (la mort arrive à l'étape 3). */
    val maxCatchUp: Duration = Duration.ofDays(60),
) {
    init {
        require(tierThresholds.size == Tier.entries.size - 1) { "un seuil par limite entre paliers" }
        require(tierThresholds.zipWithNext().all { (a, b) -> a > b }) { "seuils décroissants" }
    }

    /** Une valeur égale à un seuil est déjà dans le palier du dessous. */
    fun tierOf(value: Double): Tier = Tier.entries[tierThresholds.count { value <= it }]

    companion object {
        val DEFAULT = Tuning()
    }
}

private fun skies(sun: Double, clouds: Double, rain: Double, storm: Double, fog: Double): Map<Sky, Double> =
    linkedMapOf(Sky.SUN to sun, Sky.CLOUDS to clouds, Sky.RAIN to rain, Sky.STORM to storm, Sky.FOG to fog)

/** Plage horaire locale [start, end), qui passe minuit si end <= start. */
data class SleepWindow(val start: LocalTime, val end: LocalTime) {
    constructor(startH: Int, startM: Int, endH: Int, endM: Int) :
        this(LocalTime.of(startH, startM), LocalTime.of(endH, endM))

    operator fun contains(time: LocalTime): Boolean =
        if (start < end) time >= start && time < end else time >= start || time < end
}

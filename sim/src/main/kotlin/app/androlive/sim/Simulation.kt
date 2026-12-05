package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

private const val NANOS_PER_HOUR = 3_600_000_000_000.0

/**
 * Fait avancer une créature jusqu'à [to]. Fonction pure : même entrée, même sortie.
 *
 * Le temps avance par tranches pendant lesquelles chaque besoin (et la détresse) évolue
 * en ligne droite. Une tranche dure au plus 1 heure, alignée sur l'heure locale de [zone],
 * et elle est coupée à chaque instant où quelque chose change : un besoin atteint un seuil,
 * une fenêtre de sommeil s'ouvre ou se ferme, un sommeil se termine, un âge de passage,
 * une maladie, la clôture du jour à 4 h. Les événements sont donc datés exactement.
 *
 * Avec un [climate], la météo de chaque heure locale (prise à son début) module les baisses,
 * et les tirages des maladies saisonnières se font au début de chaque heure locale franchie
 * strictement après `lastUpdate` : le résultat ne dépend pas du découpage des appels.
 * Sans climat (tests), il n'y a ni météo ni Rhume ni Coup de chaleur.
 *
 * Si [to] n'est pas après `lastUpdate` (horloge qui recule), rien ne change.
 * Une créature morte ne bouge plus : la simulation s'arrête à l'instant de la mort.
 */
fun simulate(
    state: Creature,
    to: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
    climate: Climate? = null,
): SimResult {
    if (!to.isAfter(state.lastUpdate)) return SimResult(state, emptyList())
    if (state.phase == Phase.DEAD) return afterDeath(state, to, zone, tuning, mutableListOf())

    val end = minOf(to, state.lastUpdate.plus(tuning.maxCatchUp))
    val events = mutableListOf<SimEvent>()
    var c = normalize(state, state.lastUpdate, tuning)
    var t = state.lastUpdate
    val start = state.lastUpdate

    while (true) {
        c = transitions(c, t, zone, tuning, events)
        if (c.phase == Phase.DEAD) return afterDeath(c, to, zone, tuning, events)
        if (climate != null && t.isAfter(start) && t == hourStart(t, zone)) {
            c = hourlyWeather(c, t, zone, climate, tuning, events)
        }
        if (!t.isBefore(end)) break

        if (c.phase == Phase.EGG) {
            // Un œuf n'a pas de besoins : on saute jusqu'à l'éclosion.
            t = c.hatchAt?.takeIf { it.isAfter(t) && it.isBefore(end) } ?: end
            continue
        }

        val windows = windowsFor(c, tuning)
        val inWindow = inWindow(t, zone, windows)
        val weather = climate?.let { weatherAt(it, hourStart(t, zone), zone, tuning) }
        val extra = combine(
            weather?.let { w -> c.lineage?.let { weatherFactors(it, w, tuning) } } ?: NeedFactors.NEUTRAL,
            combine(illnessFactors(c, tuning), traitFactors(c, tuning)),
        )
        val rates = Need.entries.associateWith { effectiveRate(c, it, rate(c, it, inWindow, tuning, extra[it])) }
        val distressRate = distressRate(c, tuning)

        var cut = minOf(end, nextLocalHour(t, zone))
        fun cutAt(candidate: Instant?) {
            if (candidate != null && candidate.isAfter(t) && candidate.isBefore(cut)) cut = candidate
        }
        cutAt(nextWindowBoundary(t, zone, windows))
        if (c.asleep) cutAt(c.sleepUntil)
        cutAt(c.dayStart?.let { dayEnd(it, zone, tuning) })
        cutAt(nextAgeTransition(c, tuning))
        cutAt(nextIllnessOnset(c, tuning))
        cutAt(c.selfCureAt.values.minOrNull())
        cutAt(c.pendingReminderAt?.plus(tuning.reminderIgnoredAfter))

        val crossings = Need.entries.mapNotNull { nextCrossing(c, it, rates.getValue(it), t, tuning) }
        val distressCrossing = nextDistressCrossing(c.distress, distressRate, t, tuning)
        (crossings.map { it.at } + listOfNotNull(distressCrossing?.second)).forEach { at ->
            if (!at.isBefore(t) && !at.isAfter(cut)) cut = at
        }

        val hours = Duration.between(t, cut).toNanos() / NANOS_PER_HOUR
        var needs = c.needs
        for (need in Need.entries) {
            needs = needs.with(need, (needs[need] + rates.getValue(need) * hours).coerceIn(0.0, 100.0))
        }
        var emptySince = c.emptySince
        var maniaqueHit = false
        for (x in crossings.filter { it.at == cut }) {
            if (x.need == Need.CLEAN && x.value == tuning.maniaqueCleanBelow && rates.getValue(Need.CLEAN) < 0) {
                maniaqueHit = c.has(Trait.MANIAQUE)
            }
            // Le besoin qui atteint son seuil est posé exactement dessus : pas de dérive d'arrondi.
            needs = needs.with(x.need, x.value)
            val tier = x.tier ?: continue
            events += TierCrossed(x.at, x.need, tier.first, tier.second)
            emptySince = if (tier.second == Tier.EMPTY) emptySince + (x.need to x.at) else emptySince - x.need
        }

        var distress = (c.distress + distressRate * hours).coerceIn(0.0, tuning.distressDeath)
        var reachedWill = c.reachedWill
        var survived = false
        if (distressCrossing != null && distressCrossing.second == cut) {
            distress = distressCrossing.first
            if (distressRate > 0) {
                when (distress) {
                    tuning.distressFading -> events += DistressFading(cut)
                    tuning.distressWill -> { events += DistressWill(cut); reachedWill = true }
                }
            } else if (distress == 0.0 && reachedWill) {
                // Revenu de la détresse 48 : Survivant.
                survived = true
                reachedWill = false
            }
        }

        val careIntegral = (careScore(c.needs, tuning) + careScore(needs, tuning)) / 2 * hours
        val neglect = if (c.emptySince.size >= 2) hours else 0.0
        c = c.copy(
            needs = needs,
            emptySince = emptySince,
            distress = distress,
            reachedWill = reachedWill,
            phaseStats = c.phaseStats.add(careIntegral, hours, neglect),
            dayStats = c.dayStats.add(careIntegral, hours, neglect),
        )
        if (survived) c = gainTrait(c, Trait.SURVIVANT, cut, events)
        if (maniaqueHit) c = jumpNeed(c, Need.MOOD, c.needs.mood + tuning.maniaqueMood, cut, tuning, events)
        t = cut
    }

    // Rattrapage plafonné à maxCatchUp : on saute à la fin.
    val pruned = c.recentActions.filter { Duration.between(it.at, to) < tuning.actionMemory }
    return SimResult(c.copy(lastUpdate = to, recentActions = pruned), events)
}

/**
 * Point d'entrée réel : fait avancer chaque membre du foyer.
 * Au MVP il n'y a aucune règle d'interaction : on délègue à [simulate].
 * La météo vient de la graine du foyer et de l'[hemisphere] ; null = pas de météo.
 */
fun simulateHousehold(
    household: Household,
    to: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
    hemisphere: Hemisphere? = null,
): HouseholdResult {
    val climate = hemisphere?.let { Climate(household.weatherSeed, it) }
    val results = household.members.mapValues { (_, creature) -> simulate(creature, to, zone, tuning, climate) }
    return HouseholdResult(
        household = household.copy(members = results.mapValues { it.value.state }),
        events = results.values.associate { it.state.id to it.events },
    )
}

/** Score de soin instantané, 0 à 100. */
fun careScore(needs: Needs, tuning: Tuning = Tuning.DEFAULT): Double =
    Need.entries.sumOf { tuning.careWeights[it] * needs[it] }

private fun CareStats.add(integral: Double, h: Double, neglect: Double) =
    copy(careIntegral = careIntegral + integral, hours = hours + h, neglectHours = neglectHours + neglect)

/**
 * Remet `emptySince` d'accord avec les valeurs (utile pour un état écrit à la main ou après
 * une action) : sous le seuil Vide la jauge est Vide, au-dessus elle ne l'est pas, et pile sur
 * le seuil on garde l'état connu (elle vient d'y arriver, en descendant ou en montant).
 */
internal fun normalize(c: Creature, at: Instant, tuning: Tuning): Creature {
    if (c.phase == Phase.EGG || c.phase == Phase.DEAD) return c
    val limit = tuning.tierThresholds.last()
    var emptySince = c.emptySince
    for (need in Need.entries) {
        val v = c.needs[need]
        if (v < limit && need !in emptySince) emptySince = emptySince + (need to at)
        if (v > limit) emptySince = emptySince - need
    }
    return c.copy(emptySince = emptySince, dayStart = c.dayStart ?: at)
}

/** Changements d'état instantanés à l'instant [t]. Appliquer deux fois au même instant ne change rien de plus. */
private fun transitions(
    creature: Creature,
    t: Instant,
    zone: ZoneId,
    tuning: Tuning,
    events: MutableList<SimEvent>,
): Creature {
    var c = creature

    // Éclosion.
    if (c.phase == Phase.EGG) {
        val hatchAt = c.hatchAt
        val lineage = c.lineage
        if (hatchAt == null || lineage == null || t.isBefore(hatchAt)) return c
        events += Hatched(hatchAt, lineage)
        c = c.copy(
            phase = Phase.BABY,
            form = Form.of(lineage, Form.Stage.BABY),
            bornAt = hatchAt,
            hatchAt = null,
            lastActionAt = hatchAt,
            needs = Needs.FULL,
            dayStart = hatchAt,
            phaseStats = CareStats(),
            dayStats = CareStats(),
        )
    }

    // Clôture du jour simulé (avant les passages d'âge : le bilan appartient au jour qui finit).
    val dayStart = c.dayStart
    if (dayStart != null) {
        val dayEnd = dayEnd(dayStart, zone, tuning)
        if (!t.isBefore(dayEnd)) {
            val day = dayEnd.atZone(zone).toLocalDate().minusDays(1)
            events += DayClosed(dayEnd, day, c.dayStats)
            c = c.copy(
                dayStart = dayEnd,
                dayStats = CareStats(),
                recentDays = (c.recentDays + c.dayStats).takeLast(tuning.traitDays),
            )
            c = evaluateTraits(c, dayEnd, tuning, events)
        }

    // Rappel sans réponse : compte comme ignoré ; au seuil, Rancunier.
    val pending = c.pendingReminderAt
    if (pending != null && !t.isBefore(pending.plus(tuning.reminderIgnoredAfter))) {
        val at = pending.plus(tuning.reminderIgnoredAfter)
        c = c.copy(
            pendingReminderAt = null,
            ignoredReminders = c.ignoredReminders + 1,
            dayStats = c.dayStats.count(Habit.IGNORED_REMINDER),
        )
        if (c.ignoredReminders >= rancunierThreshold(c, tuning)) c = gainTrait(c, Trait.RANCUNIER, at, events)
    }
    }

    // Passages d'âge : dépendent uniquement de l'âge, l'historique choisit la forme.
    val born = c.bornAt
    if (born != null) {
        if (c.phase == Phase.BABY && !t.isBefore(born.plus(tuning.teenAge))) {
            c = evolve(c, Phase.TEEN, teenStage(c.phaseStats, tuning), born.plus(tuning.teenAge), events)
        }
        if (c.phase == Phase.TEEN && !t.isBefore(born.plus(tuning.adultAge))) {
            c = evolve(c, Phase.ADULT, adultStage(c.phaseStats, tuning), born.plus(tuning.adultAge), events)
        }
        if (c.phase == Phase.ADULT && !t.isBefore(born.plus(tuning.elderAge))) {
            val at = born.plus(tuning.elderAge)
            events += BecameElder(at)
            c = c.copy(phase = Phase.ELDER, phaseStats = CareStats(), elderDeathAt = drawOldAge(c, born, tuning))
        }
        val oldAge = c.elderDeathAt
        if (c.phase == Phase.ELDER && oldAge != null && !t.isBefore(oldAge)) {
            return die(c, oldAge, DeathCause.OLD_AGE, events)
        }
    }

    // Mort par négligence : seulement après 72 h de détresse, jamais par surprise.
    if (c.distress >= tuning.distressDeath) return die(c, t, DeathCause.NEGLECT, events)

    // Maladies cosmétiques.
    for ((illness, at) in illnessOnsets(c, tuning)) {
        if (!t.isBefore(at) && illness !in c.illnesses && c.illnesses.size < tuning.maxIllnesses) {
            events += IllnessStarted(at, illness)
            c = c.copy(illnesses = c.illnesses + (illness to at), cureProgress = c.cureProgress - illness)
        }
    }

    // Guérison spontanée (Rhume).
    for ((illness, at) in c.selfCureAt) {
        if (!t.isBefore(at) && illness in c.illnesses) c = c.cure(illness, at, events)
    }

    // Sommeil.
    val windows = windowsFor(c, tuning)
    val energy = c.needs.energy
    val sleepUntil = c.sleepUntil
    if (c.asleep && sleepUntil != null && !t.isBefore(sleepUntil)) {
        c = if (c.sleepKind == SleepKind.NIGHT && energy < 100.0) {
            // Fin de la fenêtre mais pas encore reposé : il dort jusqu'à énergie 100.
            c.copy(sleepUntil = t.plusHours((100.0 - energy) / tuning.sleepEnergyGainPerHour))
        } else {
            events += WokeUp(t, WakeReason.RESTED)
            c.awake()
        }
    }
    if (!c.asleep) {
        if (inWindow(t, zone, windows) && energy <= tuning.windowSleepEnergy) {
            events += FellAsleepAlone(t)
            c = c.copy(asleep = true, sleepKind = SleepKind.NIGHT, sleepUntil = windowEnd(t, zone, windows))
        } else if (energy <= 0.0) {
            events += FellAsleepAlone(t)
            val hours = tuning.collapseWakeEnergy / tuning.sleepEnergyGainPerHour
            c = c.copy(asleep = true, sleepKind = SleepKind.COLLAPSE, sleepUntil = t.plusHours(hours))
        }
    }
    return c
}

private fun evolve(c: Creature, phase: Phase, stage: Form.Stage, at: Instant, events: MutableList<SimEvent>): Creature {
    val form = c.lineage?.let { Form.of(it, stage) }
    events += Evolved(at, c.form, form, phase)
    return c.copy(phase = phase, form = form, phaseStats = CareStats())
}

private fun die(c: Creature, at: Instant, cause: DeathCause, events: MutableList<SimEvent>): Creature {
    events += Died(at, cause)
    return c.awake().copy(phase = Phase.DEAD, diedAt = at, deathCause = cause, lastUpdate = at)
}

/** Âge de départ tiré entre 40 et 50 jours, avec une graine dérivée de la créature : déterministe. */
private fun drawOldAge(c: Creature, born: Instant, tuning: Tuning): Instant {
    val span = tuning.oldAgeMax.minus(tuning.oldAgeMin).toMinutes()
    val random = java.util.Random(c.id * 1_000_003L xor born.epochSecond)
    return born.plus(tuning.oldAgeMin).plusSeconds(random.nextLong(span + 1) * 60)
}

private fun nextAgeTransition(c: Creature, tuning: Tuning): Instant? {
    val born = c.bornAt ?: return null
    return when (c.phase) {
        Phase.BABY -> born.plus(tuning.teenAge)
        Phase.TEEN -> born.plus(tuning.adultAge)
        Phase.ADULT -> born.plus(tuning.elderAge)
        Phase.ELDER -> c.elderDeathAt
        else -> null
    }
}

private fun illnessOnsets(c: Creature, tuning: Tuning): List<Pair<Illness, Instant>> = listOfNotNull(
    c.emptySince[Need.CLEAN]?.let { Illness.MOISI to it.plus(tuning.moisiAfter) },
    c.emptySince[Need.HUNGER]?.let { Illness.MAIGRICHON to it.plus(tuning.maigrichonAfter) },
)

private fun nextIllnessOnset(c: Creature, tuning: Tuning): Instant? =
    illnessOnsets(c, tuning).filter { (illness, _) -> illness !in c.illnesses }.minOfOrNull { it.second }

/** Fin du jour simulé commencé à [dayStart] : le prochain 4 h locale strictement après. */
internal fun dayEnd(dayStart: Instant, zone: ZoneId, tuning: Tuning): Instant {
    val local = dayStart.atZone(zone)
    var candidate = local.toLocalDate().atTime(tuning.dayCloseHour, 0).atZone(zone).toInstant()
    if (!candidate.isAfter(dayStart)) {
        candidate = local.toLocalDate().plusDays(1).atTime(tuning.dayCloseHour, 0).atZone(zone).toInstant()
    }
    return candidate
}

internal fun Creature.awake(): Creature = copy(asleep = false, sleepKind = null, sleepUntil = null)

/**
 * La détresse monte de 1 / h tant que faim, propreté et humeur sont Vides, et baisse de 2 / h sinon.
 * L'énergie n'est pas comptée : le sommeil la remplit tout seul, elle ne reste jamais Vide.
 */
private fun distressRate(c: Creature, tuning: Tuning): Double {
    val allEmpty = listOf(Need.HUNGER, Need.CLEAN, Need.MOOD).all { it in c.emptySince }
    return when {
        allEmpty -> tuning.distressRisePerHour
        c.distress > 0.0 -> -tuning.distressFallPerHour
        else -> 0.0
    }
}

private fun nextDistressCrossing(value: Double, rate: Double, t: Instant, tuning: Tuning): Pair<Double, Instant>? {
    if (rate == 0.0) return null
    val points = listOf(0.0, tuning.distressFading, tuning.distressWill, tuning.distressDeath)
    val target = (if (rate > 0) points.firstOrNull { it > value } else points.lastOrNull { it < value }) ?: return null
    return target to t.plusHours((target - value) / rate)
}

/**
 * Variation par heure d'un besoin (négative quand il baisse), tous coefficients appliqués.
 * [extra] : coefficient de météo et de maladies, sur la baisse seulement.
 */
internal fun rate(c: Creature, need: Need, inWindow: Boolean, tuning: Tuning, extra: Double = 1.0): Double {
    val lineage = c.lineage ?: return 0.0
    val phaseFactor = tuning.phaseFactors[c.phase]?.get(need) ?: return 0.0
    if (need == Need.ENERGY && c.asleep) return tuning.sleepEnergyGainPerHour

    var base = tuning.baseDecayPerHour.getValue(need)
    if (need == Need.MOOD) {
        val emptyOthers = listOf(Need.HUNGER, Need.CLEAN, Need.ENERGY).count { it in c.emptySince }
        base += tuning.moodDecayPerEmptyGauge * emptyOthers
    }
    var factor = tuning.lineageFactors.getValue(lineage)[need] * phaseFactor
    factor *= if (c.asleep) tuning.asleepFactors[need] else 1.0
    if (need == Need.ENERGY && inWindow) factor *= tuning.awakeInWindowEnergyFactor

    var decay = base * factor * extra
    if (need == Need.MOOD && lineage == Lineage.MOTTE && c.needs.clean > tuning.motteTooCleanAbove) {
        decay += tuning.motteTooCleanMoodPerHour
    }
    return -decay
}

/** Une jauge bloquée à 0 ou à 100 ne bouge plus dans ce sens. */
private fun effectiveRate(c: Creature, need: Need, rate: Double): Double {
    val v = c.needs[need]
    return if ((v <= 0.0 && rate < 0) || (v >= 100.0 && rate > 0)) 0.0 else rate
}

/**
 * Valeurs où l'évolution d'un besoin change : seuils de paliers, 0, 100, 90 en propreté pour Motte,
 * et 50 en propreté pour un Maniaque.
 */
private fun breakpoints(c: Creature, need: Need, tuning: Tuning): List<Double> {
    val points = tuning.tierThresholds.toMutableList()
    points += 0.0
    points += 100.0
    if (need == Need.CLEAN && c.lineage == Lineage.MOTTE) points += tuning.motteTooCleanAbove
    if (need == Need.CLEAN && c.has(Trait.MANIAQUE)) points += tuning.maniaqueCleanBelow
    return points.distinct().sortedDescending()
}

private fun nextCrossing(c: Creature, need: Need, rate: Double, t: Instant, tuning: Tuning): Crossing? {
    if (rate == 0.0) return null
    val value = c.needs[need]
    val points = breakpoints(c, need, tuning)
    val target = (if (rate < 0) points.firstOrNull { it < value } else points.lastOrNull { it > value }) ?: return null
    val at = t.plusHours((target - value) / rate)
    val index = tuning.tierThresholds.indexOf(target)
    val tier = when {
        index == -1 -> null
        rate < 0 -> Tier.entries[index] to Tier.entries[index + 1]
        else -> Tier.entries[index + 1] to Tier.entries[index]
    }
    return Crossing(need, target, at, tier)
}

private data class Crossing(val need: Need, val value: Double, val at: Instant, val tier: Pair<Tier, Tier>?)

/** Début de l'heure locale suivante (gère les changements d'heure). */
internal fun nextLocalHour(t: Instant, zone: ZoneId): Instant =
    t.atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant()

internal fun inWindow(t: Instant, zone: ZoneId, windows: List<SleepWindow>): Boolean {
    val time = t.atZone(zone).toLocalTime()
    return windows.any { time in it }
}

/** Prochain instant strictement après [t] où une fenêtre s'ouvre ou se ferme. */
internal fun nextWindowBoundary(t: Instant, zone: ZoneId, windows: List<SleepWindow>): Instant? {
    val today = t.atZone(zone).toLocalDate()
    return windows.flatMap { listOf(it.start, it.end) }
        .flatMap { time -> listOf(today, today.plusDays(1)).map { day -> day.atTime(time).atZone(zone).toInstant() } }
        .filter { it.isAfter(t) }
        .minOrNull()
}

/** Fin de la fenêtre de sommeil qui contient [t]. */
internal fun windowEnd(t: Instant, zone: ZoneId, windows: List<SleepWindow>): Instant {
    val local = t.atZone(zone)
    val window = windows.first { local.toLocalTime() in it }
    val day: LocalDate = if (local.toLocalTime() < window.end) local.toLocalDate() else local.toLocalDate().plusDays(1)
    return day.atTime(window.end).atZone(zone).toInstant()
}

internal fun Instant.plusHours(hours: Double): Instant = plusNanos((hours * NANOS_PER_HOUR).roundToLong())

/** Début de l'heure locale qui contient [t]. */
internal fun hourStart(t: Instant, zone: ZoneId): Instant = t.atZone(zone).truncatedTo(ChronoUnit.HOURS).toInstant()

private fun combine(a: NeedFactors, b: NeedFactors) = NeedFactors(
    hunger = a.hunger * b.hunger,
    clean = a.clean * b.clean,
    mood = a.mood * b.mood,
    energy = a.energy * b.energy,
)

/** Produit des effets des maladies actives, borné pour chaque besoin. */
internal fun illnessFactors(c: Creature, tuning: Tuning): NeedFactors =
    c.illnesses.keys.mapNotNull { tuning.illnessEffects[it] }
        .fold(NeedFactors.NEUTRAL, ::combine)
        .let {
            val max = tuning.illnessFactorMax
            NeedFactors(it.hunger.coerceAtMost(max), it.clean.coerceAtMost(max), it.mood.coerceAtMost(max), it.energy.coerceAtMost(max))
        }

/** Retire une maladie et tout ce qui la suit. */
internal fun Creature.cure(illness: Illness, at: Instant, events: MutableList<SimEvent>): Creature {
    events += IllnessCured(at, illness)
    return copy(
        illnesses = illnesses - illness,
        cureProgress = cureProgress - illness,
        selfCureAt = selfCureAt - illness,
        coolSince = if (illness == Illness.COUP_DE_CHALEUR) null else coolSince,
    )
}

/**
 * Au début de chaque heure locale : phénomène absurde (début de bloc de 6 h), suivi du
 * Coup de chaleur au frais, tirages du Rhume et du Coup de chaleur. Les tirages dépendent
 * de la graine, de la créature et de l'heure : rejouer la même heure donne le même résultat.
 */
private fun hourlyWeather(
    creature: Creature,
    t: Instant,
    zone: ZoneId,
    climate: Climate,
    tuning: Tuning,
    events: MutableList<SimEvent>,
): Creature {
    if (creature.phase == Phase.EGG || creature.phase == Phase.DEAD) return creature
    var c = creature
    val w = weatherAt(climate, t, zone, tuning)
    if (t.atZone(zone).hour % 6 == 0) w.oddity?.let { events += WeatherOddity(t, it) }

    if (Illness.COUP_DE_CHALEUR in c.illnesses) {
        val since = c.coolSince
        c = when {
            since != null && !t.isBefore(since.plus(tuning.heatCoolFor)) -> c.cure(Illness.COUP_DE_CHALEUR, t, events)
            w.tempC < tuning.heatCoolBelowC -> if (since == null) c.copy(coolSince = t) else c
            else -> c.copy(coolSince = null)
        }
    }

    val seed = climate.seed xor (c.id * -0x61c8864680b583ebL)
    val hour = Math.floorDiv(t.epochSecond, 3600L)
    fun room() = c.illnesses.size < tuning.maxIllnesses

    val chilly = w.tempC < tuning.coldBelowC || w.isWet
    val weak = c.needs.clean < tuning.rhumeCleanBelow || c.needs.energy < tuning.rhumeEnergyBelow
    if (Illness.RHUME !in c.illnesses && room() && chilly && weak) {
        val chance = if (c.lineage == Lineage.PLUMO) tuning.rhumeChancePlumo else tuning.rhumeChancePerHour
        if (unit(seed, RHUME_ROLL, hour) < chance) {
            val span = tuning.rhumeMax.minus(tuning.rhumeMin).toSeconds()
            val length = tuning.rhumeMin.plusSeconds((unit(seed, RHUME_LENGTH, hour) * span).toLong())
            events += IllnessStarted(t, Illness.RHUME)
            c = c.copy(
                illnesses = c.illnesses + (Illness.RHUME to t),
                selfCureAt = c.selfCureAt + (Illness.RHUME to t.plus(length)),
            )
        }
    }
    val hot = w.tempC > tuning.heatAboveC && c.needs.hunger < tuning.heatHungerBelow
    if (Illness.COUP_DE_CHALEUR !in c.illnesses && room() && hot) {
        if (unit(seed, HEAT_ROLL, hour) < tuning.heatChancePerHour) {
            events += IllnessStarted(t, Illness.COUP_DE_CHALEUR)
            c = c.copy(illnesses = c.illnesses + (Illness.COUP_DE_CHALEUR to t), coolSince = null)
        }
    }
    return c
}

/** Saut instantané d'un besoin (effet de trait) : palier et « Vide » restent cohérents. */
internal fun jumpNeed(c: Creature, need: Need, value: Double, at: Instant, tuning: Tuning, events: MutableList<SimEvent>): Creature {
    val v = value.coerceIn(0.0, 100.0)
    val from = tuning.tierOf(c.needs[need])
    val to = tuning.tierOf(v)
    if (from != to) events += TierCrossed(at, need, from, to)
    val emptySince = when {
        to == Tier.EMPTY && need !in c.emptySince -> c.emptySince + (need to at)
        to != Tier.EMPTY -> c.emptySince - need
        else -> c.emptySince
    }
    return c.copy(needs = c.needs.with(need, v), emptySince = emptySince)
}

/**
 * Une créature morte ne bouge plus. Seul l'œuf sur la tombe arrive, au prochain 7 h :
 * [NewEggAvailable] est émis une fois, par l'appel dont la période contient cet instant.
 */
private fun afterDeath(c: Creature, to: Instant, zone: ZoneId, tuning: Tuning, events: MutableList<SimEvent>): SimResult {
    val diedAt = c.diedAt ?: return SimResult(c, events)
    val egg = newEggAt(diedAt, zone, tuning)
    if (to.isBefore(egg)) return SimResult(c, events)
    if (c.lastUpdate.isBefore(egg)) events += NewEggAvailable(egg)
    return SimResult(c.copy(lastUpdate = to), events)
}

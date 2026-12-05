package app.androlive.sim

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Applique une action du joueur à l'instant [at] : simule d'abord jusqu'à [at],
 * puis applique l'effet. Toute action réveille la créature, sauf Caresser.
 */
fun applyAction(
    state: Creature,
    action: ActionType,
    at: Instant,
    zone: ZoneId,
    tuning: Tuning = Tuning.DEFAULT,
    climate: Climate? = null,
): SimResult {
    val simulated = simulate(state, at, zone, tuning, climate)
    val events = simulated.events.toMutableList()
    var c = simulated.state
    val now = maxOf(at, c.lastUpdate) // si l'horloge a reculé, l'action reste datée après l'état

    when (c.phase) {
        Phase.EGG -> return SimResult(c, events + ActionRefused(now, action, RefusalReason.NOT_HATCHED))
        Phase.DEAD -> return SimResult(c, events + ActionRefused(now, action, RefusalReason.DEAD))
        else -> Unit
    }

    // Toute action du joueur, même refusée : mesure l'absence (Farouche) et répond aux rappels.
    c = checkAbsence(c, now, tuning, events)
    c.lastActionAt?.let { last ->
        val gap = Duration.between(last, now)
        if (gap > c.longestAbsence) c = c.copy(longestAbsence = gap)
    }
    c = c.copy(lastActionAt = now, pendingReminderAt = null, ignoredReminders = 0)

    val recent = c.recentActions.filter { Duration.between(it.at, now) < tuning.actionMemory }
    fun countRecent(type: ActionType) = recent.count { it.type == type }
    val windows = windowsFor(c, tuning)

    fun refuse(reason: RefusalReason, mood: Double = 0.0): SimResult {
        c = c.withNeed(Need.MOOD, c.needs.mood + mood)
        events += ActionRefused(now, action, reason)
        return SimResult(c, events)
    }

    if (action == ActionType.BED) {
        if (c.asleep) return SimResult(c, events) // déjà endormi : ignoré
        c = if (inWindow(now, zone, windows)) {
            c.copy(asleep = true, sleepKind = SleepKind.NIGHT, sleepUntil = windowEnd(now, zone, windows))
        } else {
            c.copy(asleep = true, sleepKind = SleepKind.NAP, sleepUntil = now.plus(tuning.napDuration))
                .habit(Habit.NAP)
        }
        if (isLateBed(now, zone)) c = c.habit(Habit.LATE_BED)
        return done(c, action, now, recent, events, tuning)
    }

    if (action != ActionType.PET && c.asleep) {
        events += WokeUp(now, WakeReason.ACTION)
        c = c.awake()
    }

    when (action) {
        ActionType.FEED_MEAL, ActionType.FEED_TREAT, ActionType.FEED_ODD -> {
            if (c.needs.hunger > tuning.mealRefusedAbove) return refuse(RefusalReason.FULL, tuning.mealRefusedMood)
            if (action == ActionType.FEED_MEAL && c.has(Trait.GOURMAND) &&
                unit(c.id, GREEDY_ROLL, now.toEpochMilli()) < tuning.gourmandRefusal
            ) {
                return refuse(RefusalReason.GREEDY)
            }
            c = when (action) {
                ActionType.FEED_MEAL -> c.withNeed(Need.HUNGER, c.needs.hunger + tuning.mealHunger)
                    .withNeed(Need.CLEAN, c.needs.clean + tuning.mealClean)
                ActionType.FEED_TREAT -> {
                    val mood = if (countRecent(ActionType.FEED_TREAT) < tuning.treatMoodPerHour) tuning.treatMood else 0.0
                    c.withNeed(Need.HUNGER, c.needs.hunger + tuning.treatHunger)
                        .withNeed(Need.MOOD, c.needs.mood + mood)
                        .withNeed(Need.CLEAN, c.needs.clean + tuning.treatClean)
                }
                else -> c.withNeed(Need.HUNGER, c.needs.hunger + tuning.oddHunger)
                    .withNeed(Need.MOOD, c.needs.mood + tuning.oddMood)
            }
            // Seuls les vrais repas comptent pour guérir de Maigrichon.
            if (action == ActionType.FEED_MEAL && Illness.MAIGRICHON in c.illnesses) {
                val meals = (c.cureProgress[Illness.MAIGRICHON] ?: 0) + 1
                c = if (meals >= tuning.maigrichonCureMeals) {
                    c.cure(Illness.MAIGRICHON, now, events)
                } else {
                    c.copy(cureProgress = c.cureProgress + (Illness.MAIGRICHON to meals))
                }
            }
        }
        ActionType.WASH -> {
            val second = countRecent(ActionType.WASH) > 0
            if (c.needs.clean > tuning.maniaqueCleanAbove) c = c.habit(Habit.WASH_WHEN_CLEAN)
            c = c.withNeed(Need.CLEAN, 100.0)
            if (second) c = c.withNeed(Need.MOOD, c.needs.mood + tuning.secondWashMood)
            // Laver guérit Moisi et rafraîchit d'un Coup de chaleur.
            for (illness in listOf(Illness.MOISI, Illness.COUP_DE_CHALEUR)) {
                if (illness in c.illnesses) c = c.cure(illness, now, events)
            }
        }
        ActionType.PLAY -> {
            if (c.needs.energy < tuning.playRefusedBelowEnergy) return refuse(RefusalReason.TOO_TIRED)
            val full = if (c.lineage == Lineage.PLUMO) tuning.playMoodPlumo else tuning.playMood
            val gain = if (countRecent(ActionType.PLAY) < tuning.playFullEffectPerHour) full else tuning.playReducedMood
            c = c.withNeed(Need.MOOD, c.needs.mood + gain).withNeed(Need.ENERGY, c.needs.energy + tuning.playEnergy)
        }
        ActionType.PET -> {
            if (c.has(Trait.SAUVAGE) && unit(c.id, FLEE_ROLL, now.toEpochMilli()) < tuning.sauvageFlee) {
                return refuse(RefusalReason.FLED)
            }
            val gain = if (c.has(Trait.CALIN)) tuning.calinPetMood else tuning.petMood
            if (countRecent(ActionType.PET) < tuning.petMaxPerHour) c = c.withNeed(Need.MOOD, c.needs.mood + gain)
        }
        ActionType.HEAL -> {
            if (countRecent(ActionType.HEAL) >= tuning.healPerHour) return refuse(RefusalReason.TOO_SOON)
            val target = c.illnesses.filterKeys { it.healable }.maxByOrNull { it.value }?.key
                ?: return refuse(RefusalReason.NOT_SICK, tuning.healRefusedMood)
            c = c.cure(target, now, events).withNeed(Need.MOOD, c.needs.mood + tuning.healMood)
        }
        ActionType.BED -> error("traité plus haut")
    }
    return done(c, action, now, recent, events, tuning)
}

private fun done(
    c: Creature,
    action: ActionType,
    at: Instant,
    recent: List<ActionRecord>,
    events: MutableList<SimEvent>,
    tuning: Tuning,
): SimResult {
    events += ActionApplied(at, action)
    val counted = c.copy(
        recentActions = recent + ActionRecord(action, at),
        phaseStats = c.phaseStats.count(action),
        dayStats = c.dayStats.count(action),
        lifeStats = c.lifeStats.count(action),
    )
    return SimResult(normalize(counted, at, tuning), events)
}

private fun Creature.habit(h: Habit): Creature = copy(dayStats = dayStats.count(h), phaseStats = phaseStats.count(h))

private fun Creature.withNeed(need: Need, value: Double): Creature = copy(needs = needs.with(need, value.coerceIn(0.0, 100.0)))

/**
 * Choisir un œuf : fixe l'espèce, l'éclosion est prévue 30 min plus tard.
 * Seulement pour un œuf dont l'espèce n'est pas encore choisie ; sinon rien ne change.
 */
fun chooseEgg(state: Creature, lineage: Lineage, at: Instant, tuning: Tuning = Tuning.DEFAULT): Creature {
    if (state.phase != Phase.EGG || state.lineage != null) return state
    return state.copy(lineage = lineage, hatchAt = at.plus(tuning.hatchDelay), lastUpdate = maxOf(at, state.lastUpdate))
}

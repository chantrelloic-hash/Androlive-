package app.androlive.game.art

import app.androlive.sim.Creature
import app.androlive.sim.Form
import app.androlive.sim.Illness
import app.androlive.sim.Lineage
import app.androlive.sim.Need
import app.androlive.sim.Phase
import app.androlive.sim.Tier
import app.androlive.sim.Tuning
import app.androlive.sim.Weather

/** L'humeur affichée sur le visage, de la meilleure à la pire. */
enum class Expression { HAPPY, CALM, SAD, MISERABLE }

/** Ce que la créature porte selon la météo. */
enum class Accessory { SCARF, UMBRELLA, FAN }

/**
 * Tout ce que le dessin a besoin de savoir d'une créature, sans le temps.
 * Calculé depuis l'état du moteur ; le dessin ne lit jamais [Creature] directement.
 */
data class Look(
    val lineage: Lineage,
    val form: Form?,
    /** 0,7 bébé, 0,85 ado, 1 adulte. */
    val size: Float,
    val expression: Expression,
    val asleep: Boolean = false,
    /** Fatigue visible : paupières mi-closes. */
    val tired: Boolean = false,
    /** Faim qui urge : bave et ventre qui gargouille. */
    val hungry: Boolean = false,
    /** 0 propre, 1 très sale. */
    val dirt: Float = 0f,
    /** 0 normal, 1 détresse maximale (pâlit). */
    val pallor: Float = 0f,
    val illnesses: Set<Illness> = emptySet(),
    val accessories: Set<Accessory> = emptySet(),
    val elder: Boolean = false,
) {
    val stage: Form.Stage get() = form?.stage ?: Form.Stage.BABY
}

fun lookOf(c: Creature, weather: Weather?, tuning: Tuning = Tuning.DEFAULT): Look {
    val tiers = Need.entries.associateWith { tuning.tierOf(c.needs[it]) }
    val empty = tiers.count { it.value == Tier.EMPTY }
    val urgent = tiers.count { it.value == Tier.URGENT }
    val expression = when {
        c.distress >= 24.0 || empty >= 2 -> Expression.MISERABLE
        empty == 1 || urgent >= 2 || tiers[Need.MOOD] == Tier.URGENT -> Expression.SAD
        tiers.values.all { it == Tier.GOOD } -> Expression.HAPPY
        else -> Expression.CALM
    }
    val dirt = when (tiers[Need.CLEAN]) {
        Tier.GOOD -> 0f
        Tier.OK -> 0.25f
        Tier.URGENT -> 0.6f
        else -> 1f
    }
    val accessories = buildSet {
        if (weather != null && weather.tempC < tuning.coldBelowC) add(Accessory.SCARF)
        if (weather != null && weather.isWet) add(Accessory.UMBRELLA)
        if (weather != null && weather.tempC > tuning.heatAboveC) add(Accessory.FAN)
    }
    return Look(
        lineage = c.lineage ?: Lineage.PLUMO,
        form = c.form,
        size = sizeOf(c.form?.stage),
        expression = expression,
        asleep = c.asleep,
        tired = tiers[Need.ENERGY] == Tier.URGENT || tiers[Need.ENERGY] == Tier.EMPTY,
        hungry = tiers[Need.HUNGER] == Tier.URGENT || tiers[Need.HUNGER] == Tier.EMPTY,
        dirt = dirt,
        pallor = (c.distress / 72.0).toFloat().coerceIn(0f, 1f),
        illnesses = c.illnesses.keys,
        accessories = accessories,
        elder = c.phase == Phase.ELDER,
    )
}

fun sizeOf(stage: Form.Stage?): Float = when (stage) {
    Form.Stage.BABY, null -> 0.7f
    Form.Stage.TEEN_CARED, Form.Stage.TEEN_SCRUFFY -> 0.85f
    else -> 1f
}

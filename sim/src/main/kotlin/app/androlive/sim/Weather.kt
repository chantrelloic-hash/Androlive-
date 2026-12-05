package app.androlive.sim

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Temps du ciel. La neige remplace la pluie sous 2 °C. */
enum class Sky { SUN, CLOUDS, RAIN, STORM, FOG, SNOW }

/** Phénomènes absurdes : rares, sans effet mécanique, une ligne de journal. */
enum class Oddity { FROG_RAIN, VANILLA_FOG, UPSIDE_DOWN_RAINBOW, WARM_SNOW }

enum class Hemisphere { NORTH, SOUTH }

enum class Season { WINTER, SPRING, SUMMER, AUTUMN }

data class Weather(
    val tempC: Double,
    val sky: Sky,
    /** Phénomène absurde du bloc de 6 h en cours, s'il y en a un. */
    val oddity: Oddity?,
    val season: Season,
) {
    val isWet: Boolean get() = sky == Sky.RAIN || sky == Sky.STORM
}

/** Ce qu'il faut pour calculer la météo : la graine du foyer et l'hémisphère du joueur. */
data class Climate(val seed: Long, val hemisphere: Hemisphere = Hemisphere.NORTH)

private const val DAYS_PER_YEAR = 365.0

/**
 * Météo simulée à l'instant [at], fonction pure et sans stockage : n'importe quel instant
 * se calcule sans rejouer l'historique (voir la Spec de simulation, section Météo).
 */
fun weatherAt(climate: Climate, at: Instant, zone: ZoneId, tuning: Tuning = Tuning.DEFAULT): Weather {
    val local = at.atZone(zone)
    val epochDay = local.toLocalDate().toEpochDay()
    val season = seasonOf(local, climate.hemisphere)
    val hour = local.hour + local.minute / 60.0
    val block = local.hour / 6
    val sky = skyAt(climate, epochDay, block, local, tuning)
    val oddity = if (unit(climate.seed, ODDITY, epochDay, block.toLong()) < tuning.oddityChance) {
        Oddity.entries[(unit(climate.seed, ODDITY_KIND, epochDay, block.toLong()) * Oddity.entries.size).toInt()]
    } else {
        null
    }
    return Weather(temperature(climate, local, epochDay, season, hour, tuning), sky, oddity, season)
}

private fun yearDay(local: ZonedDateTime, hemisphere: Hemisphere): Int {
    val d = local.dayOfYear
    return if (hemisphere == Hemisphere.NORTH) d else ((d - 1 + 182) % 365) + 1
}

/** Saisons astronomiques approximatives, décalées de 182 jours au sud. */
fun seasonOf(local: ZonedDateTime, hemisphere: Hemisphere): Season = when (yearDay(local, hemisphere)) {
    in 80..171 -> Season.SPRING
    in 172..265 -> Season.SUMMER
    in 266..354 -> Season.AUTUMN
    else -> Season.WINTER
}

private fun temperature(
    climate: Climate,
    local: ZonedDateTime,
    epochDay: Long,
    season: Season,
    hour: Double,
    tuning: Tuning,
): Double {
    val d = yearDay(local, climate.hemisphere)
    val yearly = 14.0 - 10.0 * cos(2 * PI * (d - 15) / DAYS_PER_YEAR)
    val daily = 5.0 * sin(2 * PI * (hour - 9) / 24.0)

    // Écart du jour : tiré tous les 3 jours, interpolé entre deux tirages.
    val block = Math.floorDiv(epochDay, 3L)
    val o0 = unit(climate.seed, OFFSET, block) * 10.0 - 5.0
    val o1 = unit(climate.seed, OFFSET, block + 1) * 10.0 - 5.0
    val progress = ((epochDay - block * 3) + hour / 24.0) / 3.0
    val offset = o0 + (o1 - o0) * progress

    // Vague de froid ou de chaleur : 15 % de chances par fenêtre de 10 jours, 3 jours.
    val window = Math.floorDiv(epochDay, 10L)
    var wave = 0.0
    if (unit(climate.seed, WAVE, window) < tuning.waveChance) {
        val start = window * 10 + floor(unit(climate.seed, WAVE_START, window) * 8).toLong()
        if (epochDay in start until start + 3) {
            wave = if (season == Season.WINTER || season == Season.AUTUMN) -tuning.waveC else tuning.waveC
        }
    }
    return yearly + daily + offset + wave
}

/**
 * Temps du ciel par blocs de 6 h : l'état de 0 h est tiré de la graine et du jour,
 * chaque bloc suivant garde le précédent avec la probabilité [Tuning.skyStay], sinon il est retiré.
 */
private fun skyAt(climate: Climate, epochDay: Long, block: Int, local: ZonedDateTime, tuning: Tuning): Sky {
    val blockStart = local.toLocalDate().atTime(block * 6, 0).atZone(local.zone)
    val season = seasonOf(blockStart, climate.hemisphere)
    val weights = tuning.skyWeights.getValue(season)
    var sky = pick(weights, unit(climate.seed, SKY, epochDay, 0))
    for (b in 1..block) {
        if (unit(climate.seed, SKY_STAY, epochDay, b.toLong()) >= tuning.skyStay) {
            sky = pick(weights, unit(climate.seed, SKY, epochDay, b.toLong()))
        }
    }
    if (sky == Sky.RAIN) {
        // La neige dépend de la température au début du bloc : le temps reste fixe pendant 6 h.
        val t = temperature(climate, blockStart, epochDay, season, block * 6.0, tuning)
        if (t < tuning.snowBelowC) sky = Sky.SNOW
    }
    return sky
}

private fun pick(weights: Map<Sky, Double>, u: Double): Sky {
    val total = weights.values.sum()
    var acc = 0.0
    for ((sky, w) in weights) {
        acc += w / total
        if (u < acc) return sky
    }
    return weights.keys.last()
}

/**
 * Coefficients météo sur la baisse des besoins, pour une espèce : temps du ciel, froid
 * (sous 5 °C) et chaleur (au-dessus de 30 °C) se cumulent, puis chaque besoin est borné.
 */
fun weatherFactors(lineage: Lineage, weather: Weather, tuning: Tuning = Tuning.DEFAULT): NeedFactors {
    val parts = buildList {
        tuning.skyEffects[lineage]?.get(weather.sky)?.let(::add)
        if (weather.tempC < tuning.coldBelowC) tuning.coldEffects[lineage]?.let(::add)
        if (weather.tempC > tuning.heatAboveC) tuning.heatEffects[lineage]?.let(::add)
    }
    fun combined(need: Need): Double =
        parts.fold(1.0) { acc, f -> acc * f[need].coerceIn(tuning.weatherFactorMin, tuning.weatherFactorMax) }
            .coerceIn(tuning.weatherFactorMin, tuning.weatherFactorMax)
    return NeedFactors(
        hunger = combined(Need.HUNGER),
        clean = combined(Need.CLEAN),
        mood = combined(Need.MOOD),
        energy = combined(Need.ENERGY),
    )
}

// ---- Hasard déterministe ----

internal const val OFFSET = 1L
internal const val WAVE = 2L
internal const val WAVE_START = 3L
internal const val SKY = 4L
internal const val SKY_STAY = 5L
internal const val ODDITY = 6L
internal const val ODDITY_KIND = 7L
internal const val RHUME_ROLL = 8L
internal const val HEAT_ROLL = 9L
internal const val RHUME_LENGTH = 10L
internal const val TRAIT_JITTER = 11L
internal const val GREEDY_ROLL = 12L
internal const val FLEE_ROLL = 13L
internal const val INHERIT_ROLL = 14L
internal const val CONTAGION_ROLL = 15L
internal const val WAKE_ROLL = 16L
internal const val GUEST_DELAY = 17L
internal const val GUEST_KIND = 18L
internal const val GUEST_STAY = 19L

/** Nombre pseudo-aléatoire dans [0, 1), toujours le même pour la même graine et les mêmes clés. */
internal fun unit(seed: Long, vararg keys: Long): Double {
    var h = splitMix(seed)
    for (k in keys) h = splitMix(h xor k)
    return (h ushr 11) * (1.0 / (1L shl 53))
}

private fun splitMix(x: Long): Long {
    var z = x + -0x61c8864680b583ebL
    z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
    z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
    return z xor (z ushr 31)
}

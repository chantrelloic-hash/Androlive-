package app.androlive.data

import app.androlive.sim.ActionType
import app.androlive.sim.CareStats
import app.androlive.sim.Habit
import java.time.Instant

// Encodage texte des petites collections : « CLÉ@millis;CLÉ@millis » et « CLÉ=n;CLÉ=n ».
// Les clés sont des noms d'énumération : aucun caractère à échapper.

internal fun <K : Enum<K>> Map<K, Instant>.encodeInstants(): String =
    entries.joinToString(";") { (k, v) -> "${k.name}@${v.toEpochMilli()}" }

internal inline fun <reified K : Enum<K>> String.decodeInstants(): Map<K, Instant> =
    split(';').filter { it.isNotBlank() }.associate {
        val (k, v) = it.split('@')
        enumValueOf<K>(k) to Instant.ofEpochMilli(v.toLong())
    }

internal fun <K : Enum<K>> Map<K, Int>.encodeCounts(): String =
    entries.joinToString(";") { (k, v) -> "${k.name}=$v" }

internal inline fun <reified K : Enum<K>> String.decodeCounts(): Map<K, Int> =
    split(';').filter { it.isNotBlank() }.associate {
        val (k, v) = it.split('=')
        enumValueOf<K>(k) to v.toInt()
    }

// Jours clos : « intégrale/heures/négligence/actions/habitudes » séparés par « | ».

internal fun List<CareStats>.encodeDays(): String = joinToString("|") {
    listOf(it.careIntegral, it.hours, it.neglectHours, it.actions.encodeCounts(), it.habits.encodeCounts()).joinToString("/")
}

internal fun String.decodeDays(): List<CareStats> = split('|').filter { it.isNotBlank() }.map {
    val f = it.split('/')
    CareStats(f[0].toDouble(), f[1].toDouble(), f[2].toDouble(), f[3].decodeCounts<ActionType>(), f[4].decodeCounts<Habit>())
}

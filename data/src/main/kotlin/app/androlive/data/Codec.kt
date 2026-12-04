package app.androlive.data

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

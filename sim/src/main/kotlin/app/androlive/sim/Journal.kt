package app.androlive.sim

/**
 * Journal d'absence : parmi les événements survenus depuis la dernière visite,
 * garde les plus importants (3 au plus), une seule ligne par type, dans l'ordre chronologique.
 * Liste vide : rien de notable, l'UI affiche une ligne d'ambiance.
 *
 * Priorité de la spec : Died, Evolved, DistressWill, TraitGained/ScarFormed, IllnessStarted,
 * Visitor (et phénomène météo absurde), FellAsleepAlone, TierCrossed vers EMPTY. Les traits et les visiteurs viendront plus tard.
 */
fun absenceJournal(events: List<SimEvent>, max: Int = 3): List<SimEvent> =
    events.asSequence()
        .mapNotNull { e -> journalKey(e)?.let { key -> Triple(e, key.first, key.second) } }
        .distinctBy { (_, _, type) -> type }
        .sortedWith(compareBy({ it.second }, { it.first.at }))
        .take(max)
        .map { it.first }
        .sortedBy { it.at }
        .toList()

/** (priorité, type) ; priorité plus petite = plus importante. null = pas dans le journal. */
private fun journalKey(e: SimEvent): Pair<Int, String>? = when (e) {
    is Died -> 0 to "Died"
    is ParentDeparted -> 0 to "ParentDeparted"
    is EggLaid -> 1 to "EggLaid"
    is NewEggAvailable -> 1 to "NewEgg"
    is Hatched -> 1 to "Hatched"
    is Evolved -> 1 to "Evolved"
    is BecameElder -> 1 to "BecameElder"
    is DistressWill -> 2 to "DistressWill"
    is TraitGained -> 3 to "Trait:${e.trait}"
    is ScarFormed -> 3 to "Scar"
    is TraitLost -> 5 to "TraitLost:${e.trait}"
    is IllnessStarted -> 4 to "Illness:${e.illness}"
    is WeatherOddity -> 6 to "Oddity"
    is FoodStolen -> 6 to "FoodStolen"
    is LodgerArrived -> 4 to "LodgerArrived"
    is LodgerLeft -> 4 to "LodgerLeft"
    is LodgerChased -> 4 to "LodgerChased"
    is FellAsleepAlone -> 7 to "FellAsleepAlone"
    is TierCrossed -> if (e.to == Tier.EMPTY) 8 to "Empty:${e.need}" else null
    else -> null
}

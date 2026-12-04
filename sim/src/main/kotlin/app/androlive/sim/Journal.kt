package app.androlive.sim

/**
 * Journal d'absence : parmi les événements survenus depuis la dernière visite,
 * garde les plus importants (3 au plus), une seule ligne par type, dans l'ordre chronologique.
 * Liste vide : rien de notable, l'UI affiche une ligne d'ambiance.
 *
 * Priorité de la spec : Died, Evolved, DistressWill, TraitGained/ScarFormed, IllnessStarted,
 * Visitor, FellAsleepAlone, TierCrossed vers EMPTY. Seuls les deux derniers existent à l'étape 2.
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
    is FellAsleepAlone -> 7 to "FellAsleepAlone"
    is TierCrossed -> if (e.to == Tier.EMPTY) 8 to "Empty:${e.need}" else null
    else -> null
}

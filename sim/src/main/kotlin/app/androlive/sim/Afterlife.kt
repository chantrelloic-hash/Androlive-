package app.androlive.sim

import java.time.Instant
import java.time.ZoneId

/**
 * Souvenir hérité : un objet de la créature précédente, sans aucun effet (DESIGN.md,
 * « Après la mort »). Il vient d'abord de la cicatrice, puis du trait le plus ancien, sinon de l'espèce.
 */
enum class Souvenir {
    BOCAL_FELE,
    PLUME,
    CAILLOU_POLI,
    BALLE_MACHOUILLEE,
    DOUDOU,
    OREILLER,
    PAPIER_DE_BONBON,
    BROSSE,
    LAMPE_DE_POCHE,
    CACHETTE_EN_CARTON,
    CARNET_DE_RANCUNES,
    PANSEMENT,
}

fun souvenirOf(c: Creature): Souvenir {
    val trait = c.scar ?: c.traits.minByOrNull { it.since }?.trait
    return when (trait) {
        Trait.JOUEUR -> Souvenir.BALLE_MACHOUILLEE
        Trait.CALIN -> Souvenir.DOUDOU
        Trait.SIESTEUR -> Souvenir.OREILLER
        Trait.GOURMAND -> Souvenir.PAPIER_DE_BONBON
        Trait.MANIAQUE -> Souvenir.BROSSE
        Trait.COUCHE_TARD -> Souvenir.LAMPE_DE_POCHE
        Trait.SAUVAGE, Trait.FAROUCHE -> Souvenir.CACHETTE_EN_CARTON
        Trait.RANCUNIER -> Souvenir.CARNET_DE_RANCUNES
        Trait.SURVIVANT -> Souvenir.PANSEMENT
        else -> when (c.lineage) {
            Lineage.BULBE, Lineage.PLOUF -> Souvenir.BOCAL_FELE
            Lineage.PLUMO, Lineage.PLUMOTTE -> Souvenir.PLUME
            else -> Souvenir.CAILLOU_POLI
        }
    }
}

/** Après la mort, la tombe reste seule jusqu'au prochain 7 h locale ; puis un œuf apparaît dessus. */
fun newEggAt(diedAt: Instant, zone: ZoneId, tuning: Tuning = Tuning.DEFAULT): Instant {
    val local = diedAt.atZone(zone)
    val sameDay = local.toLocalDate().atTime(tuning.newEggHour, 0).atZone(zone).toInstant()
    return if (sameDay.isAfter(diedAt)) sameDay else local.toLocalDate().plusDays(1).atTime(tuning.newEggHour, 0).atZone(zone).toInstant()
}

/**
 * Le nouvel œuf posé sur la tombe de [dead] : génération suivante, un souvenir hérité, rien d'autre
 * (ni stats ni traits). L'espèce reste à choisir parmi les 3 œufs. null si l'œuf n'est pas encore là.
 */
fun eggOnGrave(dead: Creature, at: Instant, zone: ZoneId, tuning: Tuning = Tuning.DEFAULT): Creature? {
    val diedAt = dead.diedAt ?: return null
    if (dead.phase != Phase.DEAD || at.isBefore(newEggAt(diedAt, zone, tuning))) return null
    return Creature(
        id = 0,
        householdId = dead.householdId,
        role = Role.PRINCIPAL,
        parentIds = emptyList(),
        generation = dead.generation + 1,
        name = "",
        lineage = null,
        phase = Phase.EGG,
        bornAt = null,
        lastUpdate = at,
        needs = Needs.FULL,
        asleep = false,
        sleepUntil = null,
        sleepKind = null,
        distress = 0.0,
        heirloom = souvenirOf(dead),
    )
}

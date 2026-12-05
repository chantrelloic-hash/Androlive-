package app.androlive.game

import app.androlive.sim.ActionRefused
import app.androlive.sim.BecameElder
import app.androlive.sim.Creature
import app.androlive.sim.DeathCause
import app.androlive.sim.Died
import app.androlive.sim.DistressWill
import app.androlive.sim.Evolved
import app.androlive.sim.FellAsleepAlone
import app.androlive.sim.Hatched
import app.androlive.sim.Illness
import app.androlive.sim.IllnessStarted
import app.androlive.sim.Hemisphere
import app.androlive.sim.Need
import app.androlive.sim.Oddity
import app.androlive.sim.Season
import app.androlive.sim.Sky
import app.androlive.sim.WeatherOddity
import app.androlive.sim.ScarFormed
import app.androlive.sim.Trait
import app.androlive.sim.has
import app.androlive.sim.TraitGained
import app.androlive.sim.TraitLost
import app.androlive.sim.RefusalReason
import app.androlive.sim.SimEvent
import app.androlive.sim.Tier
import app.androlive.sim.TierCrossed

// Textes en dur. La bible de textes (3 variantes par situation et par espèce, en JSON)
// les remplacera plus tard.

fun journalLine(event: SimEvent, name: String): String? = when (event) {
    is Died -> when (event.cause) {
        DeathCause.NEGLECT -> "$name a attendu. Puis il a arrêté d'attendre."
        DeathCause.OLD_AGE -> "$name est parti, paisiblement."
    }
    is Hatched -> "Est sorti de l'œuf. A regardé autour. N'a pas été impressionné."
    is Evolved -> event.to?.let { "$name a changé. Il est devenu ${it.displayName}." }
    is BecameElder -> "$name a trouvé un cheveu blanc. Il ne sait pas où le ranger."
    is DistressWill -> "$name a rédigé un testament. Il lègue son caillou au caillou."
    is IllnessStarted -> when (event.illness) {
        Illness.MOISI -> "$name s'est couvert de petites taches vertes."
        Illness.MAIGRICHON -> "$name a fondu. On voit le jour à travers."
        Illness.RHUME -> "$name a éternué si fort qu'il a reculé d'un pas."
        Illness.COUP_DE_CHALEUR -> "$name a chauffé. Il est tout rouge et un peu mou."
    }
    is WeatherOddity -> oddityLine(event.oddity, name)
    is TraitGained -> traitGainedLine(event.trait, name)
    is TraitLost -> traitLostLine(event.trait, name)
    is ScarFormed -> "${traitGainedLine(event.trait, name)} Ça ne partira plus."
    is FellAsleepAlone -> "$name s'est endormi tout seul, là où il était."
    is TierCrossed -> if (event.to != Tier.EMPTY) null else when (event.need) {
        Need.HUNGER -> "$name a eu très faim. Il a mâchouillé le coin du tapis."
        Need.CLEAN -> "$name sent… quelque chose. Les mouches ont tenu une réunion."
        Need.MOOD -> "$name a boudé, le nez contre le mur."
        Need.ENERGY -> "$name n'en pouvait plus. Il a fixé le vide, longtemps."
    }
    else -> null
}

/** Avec une détresse de 24 ou plus, le journal devient laconique. */
fun laconicLine(): String = "A attendu."

fun ambianceLine(name: String): String = "Rien à signaler. $name a regardé le plafond, très sérieusement."

fun refusalLine(event: ActionRefused, name: String): String = when (event.reason) {
    RefusalReason.FULL -> "$name détourne la tête : il n'a plus faim. Il boude un peu."
    RefusalReason.TOO_TIRED -> "$name bâille. Trop fatigué pour jouer."
    RefusalReason.NOT_HATCHED -> "L'œuf ne réagit pas. C'est un œuf."
    RefusalReason.DEAD -> "Il est trop tard."
    RefusalReason.NOT_SICK -> "« Je ne suis pas malade. Enfin, je crois. » $name a l'air vexé."
    RefusalReason.TOO_SOON -> "$name a déjà eu son remède. Il cache la cuillère."
    RefusalReason.GREEDY -> "$name repousse le repas et fixe le placard à friandises."
    RefusalReason.FLED -> "$name file sous le meuble. Pas aujourd'hui."
}

fun illnessLabel(illness: Illness): String = when (illness) {
    Illness.MOISI -> "Moisi"
    Illness.MAIGRICHON -> "Maigrichon"
    Illness.RHUME -> "Rhume"
    Illness.COUP_DE_CHALEUR -> "Coup de chaleur"
}

fun oddityLine(oddity: Oddity, name: String): String = when (oddity) {
    Oddity.FROG_RAIN -> "Il a plu des grenouilles. $name en a gardé une, par politesse."
    Oddity.VANILLA_FOG -> "Un brouillard parfumé à la vanille est passé. $name l'a léché."
    Oddity.UPSIDE_DOWN_RAINBOW -> "Un arc-en-ciel à l'envers. $name a penché la tête jusqu'à tomber."
    Oddity.WARM_SNOW -> "Il a neigé tiède. $name n'a pas su quoi en penser."
}

fun oddityLabel(oddity: Oddity): String = when (oddity) {
    Oddity.FROG_RAIN -> "Pluie de grenouilles"
    Oddity.VANILLA_FOG -> "Brouillard à la vanille"
    Oddity.UPSIDE_DOWN_RAINBOW -> "Arc-en-ciel à l'envers"
    Oddity.WARM_SNOW -> "Neige tiède"
}

fun skyLabel(sky: Sky): String = when (sky) {
    Sky.SUN -> "☀️ Soleil"
    Sky.CLOUDS -> "☁️ Nuages"
    Sky.RAIN -> "🌧️ Pluie"
    Sky.STORM -> "⛈️ Orage"
    Sky.FOG -> "🌫️ Brouillard"
    Sky.SNOW -> "❄️ Neige"
}

fun seasonLabel(season: Season): String = when (season) {
    Season.WINTER -> "hiver"
    Season.SPRING -> "printemps"
    Season.SUMMER -> "été"
    Season.AUTUMN -> "automne"
}

fun hemisphereLabel(hemisphere: Hemisphere): String = when (hemisphere) {
    Hemisphere.NORTH -> "Nord"
    Hemisphere.SOUTH -> "Sud"
}

fun deathLine(c: Creature): String = when (c.deathCause) {
    DeathCause.OLD_AGE -> "${c.name} est parti paisiblement, à ${ageDays(c)} jours."
    else -> "${c.name} est mort, à ${ageDays(c)} jours. Personne n'est venu."
}

fun ageDays(c: Creature): Long {
    val born = c.bornAt ?: return 0
    val end = c.diedAt ?: c.lastUpdate
    return java.time.Duration.between(born, end).toDays()
}

fun tierLabel(tier: Tier): String = when (tier) {
    Tier.GOOD -> "Bien"
    Tier.OK -> "Ça va"
    Tier.URGENT -> "Ça urge"
    Tier.EMPTY -> "Vide"
}

fun needLabel(need: Need): String = when (need) {
    Need.HUNGER -> "Faim"
    Need.CLEAN -> "Propreté"
    Need.MOOD -> "Humeur"
    Need.ENERGY -> "Énergie"
}

// ---- Traits : le journal annonce le résultat, jamais la cause. ----

fun traitLabel(trait: Trait): String = when (trait) {
    Trait.JOUEUR -> "Joueur"
    Trait.CALIN -> "Câlin"
    Trait.SIESTEUR -> "Siesteur"
    Trait.GOURMAND -> "Gourmand"
    Trait.MANIAQUE -> "Maniaque"
    Trait.COUCHE_TARD -> "Couche-tard"
    Trait.SAUVAGE -> "Sauvage"
    Trait.FAROUCHE -> "Farouche"
    Trait.RANCUNIER -> "Rancunier"
    Trait.SURVIVANT -> "Survivant"
    Trait.ASCETE -> "Ascète"
    Trait.LEVE_TOT -> "Lève-tôt"
}

fun traitGainedLine(trait: Trait, name: String): String = when (trait) {
    Trait.JOUEUR -> "$name a inventé un jeu. Les règles changent quand il perd. Il est devenu Joueur."
    Trait.CALIN -> "$name ronronne. Personne ne sait d'où ça sort. Il est devenu Câlin."
    Trait.SIESTEUR -> "$name s'est endormi au milieu d'une phrase. Il est devenu Siesteur."
    Trait.GOURMAND -> "$name a dessiné une friandise sur le mur. Il est devenu Gourmand."
    Trait.MANIAQUE -> "$name a rangé ses miettes par taille. Il est devenu Maniaque."
    Trait.COUCHE_TARD -> "$name trouve que minuit, c'est le début de soirée. Il est devenu Couche-tard."
    Trait.SAUVAGE -> "$name regarde la porte avec méfiance. Il est devenu Sauvage."
    Trait.FAROUCHE -> "$name s'est fabriqué une cachette. Il est devenu Farouche."
    Trait.RANCUNIER -> "$name tient un carnet. Ton nom est dedans. Il est devenu Rancunier."
    Trait.SURVIVANT -> "$name est revenu de loin. Il est devenu Survivant."
    Trait.ASCETE, Trait.LEVE_TOT -> "$name a changé. Il est devenu ${traitLabel(trait)}."
}

fun traitLostLine(trait: Trait, name: String): String =
    "$name a cessé d'être ${traitLabel(trait)}. Il dit que c'est un choix."

/** Petite réaction à l'ouverture, pour les traits qui en ont une. */
fun traitGreeting(c: app.androlive.sim.Creature): String? = when {
    c.has(Trait.FAROUCHE) -> "${c.name} se cache un moment avant de sortir."
    c.has(Trait.RANCUNIER) && c.pendingReminderAt == null && c.ignoredReminders > 0 ->
        "${c.name} te tourne le dos. Il compte jusqu'à soixante."
    c.has(Trait.SIESTEUR) && c.asleep -> "${c.name} dort. Encore. Il appelle ça « réfléchir »."
    c.has(Trait.GOURMAND) -> "${c.name} te regarde, puis regarde le placard à friandises."
    c.has(Trait.JOUEUR) -> "${c.name} a posé un caillou devant toi. C'est une invitation."
    else -> null
}

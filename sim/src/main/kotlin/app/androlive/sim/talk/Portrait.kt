package app.androlive.sim.talk

import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.Illness
import app.androlive.sim.Need
import app.androlive.sim.Phase
import app.androlive.sim.SleepKind
import app.androlive.sim.Tier
import app.androlive.sim.Tuning
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Ce que le jeu sait autour de la créature et que le moteur ne porte pas lui-même
 * (libellés des traits, météo, foyer…). Écrit en clair par l'app.
 */
data class Surroundings(
    val now: Instant,
    val zone: ZoneId,
    val weather: String? = null,
    val season: String? = null,
    val traits: List<String> = emptyList(),
    val scar: String? = null,
    val familyTrait: String? = null,
    val souvenir: String? = null,
    /** Les autres membres du foyer, déjà décrits (« son enfant Pif, un bébé »). */
    val companions: List<String> = emptyList(),
    /** Le colocataire de passage, déjà décrit. */
    val visitor: String? = null,
)

/** Comment il se sent, en quelques mots, d'après ses jauges, sa détresse et ses maladies. */
fun feeling(c: Creature, tuning: Tuning = Tuning.DEFAULT): String {
    val tiers = Need.entries.map { tuning.tierOf(c.needs[it]) }
    val empty = tiers.count { it == Tier.EMPTY }
    val urgent = tiers.count { it == Tier.URGENT }
    return when {
        c.distress >= 48.0 -> "désespéré : tu te sens abandonné et tu as rédigé ton testament"
        c.distress >= 24.0 -> "abattu et seul, tu as l'impression qu'on t'a oublié"
        empty >= 2 -> "malheureux, plusieurs choses te manquent cruellement"
        empty == 1 -> "mal, quelque chose te manque vraiment"
        urgent >= 2 -> "grognon, plusieurs choses te tracassent"
        urgent == 1 -> "un peu contrarié"
        c.illnesses.isNotEmpty() -> "pas très en forme, à cause de ta maladie"
        tiers.all { it == Tier.GOOD } -> "très heureux, tout va bien"
        else -> "tranquille, ça va"
    }
}

/** Ce dont il a besoin, du plus pressé au moins pressé ; vide si rien ne presse. */
fun needsByUrgency(c: Creature, tuning: Tuning = Tuning.DEFAULT): List<String> {
    val wants = Need.entries
        .filter { val t = tuning.tierOf(c.needs[it]); t == Tier.URGENT || t == Tier.EMPTY }
        .sortedBy { c.needs[it] }
        .map {
            when (it) {
                Need.HUNGER -> "manger"
                Need.CLEAN -> "être lavé"
                Need.MOOD -> "de l'attention (jouer, un câlin)"
                Need.ENERGY -> if (c.asleep) "continuer à dormir" else "dormir"
            }
        }
    val cures = c.illnesses.keys.map {
        when (it) {
            Illness.MOISI -> "un bon bain contre le moisi"
            Illness.MAIGRICHON -> "plusieurs vrais repas pour reprendre des forces"
            Illness.RHUME -> "un remède (ou du temps) pour le rhume"
            Illness.COUP_DE_CHALEUR -> "un remède et de la fraîcheur"
        }
    }
    return wants + cures
}

private fun span(d: Duration): String {
    val minutes = d.toMinutes().coerceAtLeast(0)
    return when {
        minutes < 2 -> "à l'instant"
        minutes < 60 -> "$minutes min"
        minutes < 48 * 60 -> "${minutes / 60} h"
        else -> "${minutes / (24 * 60)} jours"
    }
}

private fun moment(hour: Int): String = when (hour) {
    in 5..8 -> "tôt le matin"
    in 9..11 -> "le matin"
    in 12..13 -> "midi"
    in 14..17 -> "l'après-midi"
    in 18..21 -> "le soir"
    else -> "la nuit"
}

private fun phaseName(p: Phase): String = when (p) {
    Phase.EGG -> "un œuf"
    Phase.BABY -> "un bébé"
    Phase.TEEN -> "un ado"
    Phase.ADULT -> "un adulte"
    Phase.ELDER -> "un ancien"
    Phase.DEAD -> "mort"
}

private fun needName(n: Need): String = when (n) {
    Need.HUNGER -> "ventre plein"
    Need.CLEAN -> "propreté"
    Need.MOOD -> "humeur"
    Need.ENERGY -> "énergie"
}

private fun tierName(t: Tier): String = when (t) {
    Tier.GOOD -> "bien"
    Tier.OK -> "correct"
    Tier.URGENT -> "ça urge"
    Tier.EMPTY -> "vide"
}

private fun actionName(a: ActionType): String = when (a) {
    ActionType.FEED_MEAL -> "un repas"
    ActionType.FEED_TREAT -> "une friandise"
    ActionType.FEED_ODD -> "ton aliment bizarre"
    ActionType.WASH -> "un bain"
    ActionType.PLAY -> "une partie de jeu"
    ActionType.BED -> "le coucher"
    ActionType.PET -> "une caresse"
    ActionType.HEAL -> "un remède"
}

private fun illnessName(i: Illness): String = when (i) {
    Illness.MOISI -> "couvert de taches de moisi"
    Illness.MAIGRICHON -> "très maigre (maigrichon)"
    Illness.RHUME -> "enrhumé"
    Illness.COUP_DE_CHALEUR -> "en coup de chaleur"
}

/**
 * Le portrait de la créature pour l'IA : âge, moment, jauges chiffrées, ressenti, besoins,
 * sommeil, maladies, soins récents, caractère et foyer. Une ligne par sujet, que des faits
 * venus du moteur ; l'IA ne doit pas en inventer d'autres.
 */
fun portrait(c: Creature, s: Surroundings, tuning: Tuning = Tuning.DEFAULT): List<String> = buildList {
    val local = s.now.atZone(s.zone)
    val day = local.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRANCE)
    add("Moment : $day, ${local.hour} h ${"%02d".format(local.minute)}, ${moment(local.hour)}.")

    val age = c.bornAt?.let { Duration.between(it, s.now) }
    val ageText = when {
        age == null -> "pas encore né"
        age.toDays() >= 1 -> "${age.toDays()} jours"
        else -> "${age.toHours()} heures"
    }
    val form = c.form?.displayName?.let { ", forme « $it »" }.orEmpty()
    val gen = if (c.generation > 1) ", ${c.generation}e génération de ta lignée" else ", premier de ta lignée"
    add("Âge : $ageText ; tu es ${phaseName(c.phase)}$form$gen.")

    val gauges = Need.entries.joinToString(", ") { n ->
        val v = c.needs[n]
        val t = tuning.tierOf(v)
        val since = c.emptySince[n]?.let { " depuis ${span(Duration.between(it, s.now))}" }.orEmpty()
        "${needName(n)} ${v.toInt()}/100 (${tierName(t)}$since)"
    }
    add("Jauges (100 = comblé, 0 = vide) : $gauges.")
    add("Ressenti : ${feeling(c, tuning)}.")
    val wants = needsByUrgency(c, tuning)
    add(if (wants.isEmpty()) "Besoins : rien de pressant." else "Besoins, du plus pressé au moins pressé : ${wants.joinToString(", ")}.")

    if (c.asleep) {
        val kind = if (c.sleepKind == SleepKind.NAP) "une sieste" else "ta nuit"
        val until = c.sleepUntil?.let { " (encore ${span(Duration.between(s.now, it))})" }.orEmpty()
        add("Sommeil : tu dors, c'est $kind$until ; tu réponds à moitié endormi.")
    }
    if (c.illnesses.isNotEmpty()) {
        add("Santé : " + c.illnesses.entries.joinToString(", ") { (i, at) ->
            "${illnessName(i)} depuis ${span(Duration.between(at, s.now))}"
        } + ".")
    }

    val recent = c.recentActions.filter { Duration.between(it.at, s.now) <= Duration.ofHours(1) }
    if (recent.isNotEmpty()) {
        add("Soins de la dernière heure : " + recent.takeLast(5).joinToString(", ") {
            val ago = span(Duration.between(it.at, s.now))
            "${actionName(it.type)} ${if (ago == "à l'instant") ago else "il y a $ago"}"
        } + ".")
    }
    val life = c.lifeStats.actions
    val meals = (life[ActionType.FEED_MEAL] ?: 0) + (life[ActionType.FEED_TREAT] ?: 0) + (life[ActionType.FEED_ODD] ?: 0)
    add(
        "Depuis ta naissance : $meals repas, ${life[ActionType.WASH] ?: 0} bains, ${life[ActionType.PLAY] ?: 0} jeux, " +
            "${life[ActionType.PET] ?: 0} caresses ; plus longue absence de ton humain : ${span(c.longestAbsence)}.",
    )
    if (c.ignoredReminders > 0) add("Ton humain n'a pas répondu à tes ${c.ignoredReminders} derniers appels.")

    if (s.traits.isNotEmpty()) add("Caractère : ${s.traits.joinToString(", ")}.")
    s.scar?.let { add("Cicatrice (marque d'une période difficile, pour toujours) : $it.") }
    s.familyTrait?.let { add("Hérité de ton parent, en plus doux : $it.") }
    s.souvenir?.let { add("Tu gardes $it, trouvé sur la tombe de ton prédécesseur.") }
    if (s.companions.isNotEmpty()) add("Avec toi à la maison : ${s.companions.joinToString(" ; ")}.")
    s.visitor?.let { add("En visite chez toi : $it.") }
    val outside = listOfNotNull(s.weather, s.season?.let { "saison : $it" })
    if (outside.isNotEmpty()) add("Dehors : ${outside.joinToString(", ")}.")
}

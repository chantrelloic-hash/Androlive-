package app.androlive.sim.talk

import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.Need
import app.androlive.sim.Tier
import app.androlive.sim.Tuning

/** Une réplique de la conversation en cours (gardée en mémoire seulement, jamais en base). */
data class TalkTurn(val fromPlayer: Boolean, val text: String)

/** Ce que le moteur a fait de l'ordre compris dans le message, s'il y en avait un. */
data class ActionOutcome(val action: ActionType, val refused: Boolean)

/** La jauge la plus inquiétante, pour répondre à « ça va ? ». */
fun stateSituation(c: Creature, tuning: Tuning = Tuning.DEFAULT): Situation {
    if (c.illnesses.isNotEmpty()) return Situation.STATE_SICK
    val worst = Need.entries
        .map { it to tuning.tierOf(c.needs[it]) }
        .filter { it.second == Tier.URGENT || it.second == Tier.EMPTY }
        .maxByOrNull { it.second.ordinal }
        ?.first
    return when (worst) {
        Need.HUNGER -> Situation.STATE_HUNGRY
        Need.CLEAN -> Situation.STATE_DIRTY
        Need.MOOD -> Situation.STATE_SAD
        Need.ENERGY -> Situation.STATE_TIRED
        null -> Situation.STATE_GOOD
    }
}

/** La situation à jouer avec les textes écrits quand l'IA n'est pas là. */
fun fallbackSituation(intent: TalkIntent, outcome: ActionOutcome?, c: Creature): Situation = when {
    outcome?.refused == true -> Situation.REFUSED
    outcome != null -> actionSituation(outcome.action)
    c.asleep -> Situation.ASLEEP
    intent == TalkIntent.GREET -> Situation.GREET
    intent == TalkIntent.BYE -> Situation.BYE
    intent == TalkIntent.PRAISE -> Situation.PRAISE
    intent == TalkIntent.INSULT -> Situation.INSULT
    intent == TalkIntent.ASK_STATE -> stateSituation(c)
    else -> Situation.CHAT
}

fun actionSituation(action: ActionType): Situation = when (action) {
    ActionType.FEED_MEAL -> Situation.FEED_MEAL
    ActionType.FEED_TREAT -> Situation.FEED_TREAT
    ActionType.FEED_ODD -> Situation.FEED_ODD
    ActionType.WASH -> Situation.WASH
    ActionType.PLAY -> Situation.PLAY
    ActionType.BED -> Situation.BED
    ActionType.PET -> Situation.PET
    ActionType.HEAL -> Situation.HEAL
}

private fun actionLine(o: ActionOutcome): String {
    val what = when (o.action) {
        ActionType.FEED_MEAL -> "lui donner un repas"
        ActionType.FEED_TREAT -> "lui donner une friandise"
        ActionType.FEED_ODD -> "lui donner son aliment bizarre"
        ActionType.WASH -> "le laver"
        ActionType.PLAY -> "jouer avec lui"
        ActionType.BED -> "le coucher"
        ActionType.PET -> "le caresser"
        ActionType.HEAL -> "le soigner"
    }
    return if (o.refused) {
        "ton humain a essayé de $what, et tu as refusé (pas envie, pas besoin, ou trop fatigué)."
    } else {
        "ton humain vient de $what : c'est fait, réagis-y."
    }
}

/**
 * Le texte envoyé à l'IA. Court (Gemini Nano a une petite fenêtre) et fermé : l'IA ne fait
 * que parler, elle ne décide de rien. Les états viennent du moteur, jamais de l'IA.
 */
fun buildPrompt(
    c: Creature,
    said: String,
    outcome: ActionOutcome?,
    history: List<TalkTurn> = emptyList(),
    surroundings: Surroundings? = null,
    tuning: Tuning = Tuning.DEFAULT,
): String {
    val v = voiceOf(c.lineage)
    val species = c.lineage?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Créature"
    val name = c.name.ifBlank { "le petit" }
    val s = surroundings ?: Surroundings(c.lastUpdate, java.time.ZoneOffset.UTC)
    return buildString {
        appendLine("Tu es $name, une petite créature virtuelle de l'espèce $species, dans un jeu de compagnon pour téléphone.")
        appendLine("Ton : mignon, absurde, avec une pointe sombre. Tu n'es jamais méchant ni vulgaire.")
        appendLine("Ta voix : ${v.voice}. Tes tics : ${v.tics}. Tu n'utilises jamais : ${v.never}.")
        appendLine(phaseStyle(c.phase))
        appendLine("Exemples de ta façon de parler : " + voiceExamples(c.lineage).joinToString(" / ") { "« $it »" })
        appendLine()
        appendLine("Qui tu es et comment tu vas en ce moment (des faits : ne les contredis jamais, n'en invente pas d'autres) :")
        portrait(c, s, tuning).forEach { appendLine("- $it") }
        outcome?.let { appendLine("- À l'instant : " + actionLine(it)) }
        appendLine()
        appendLine("Règles : réponds en français, en une ou deux phrases courtes (moins de 25 mots), à la première personne.")
        appendLine("Laisse transparaître ton ressenti et, si quelque chose presse, ton besoin le plus pressé, avec ta voix, sans citer de chiffres.")
        appendLine("Pas de guillemets, pas d'émoji, pas de didascalie, ne dis jamais que tu es une IA ou un programme.")
        appendLine("Tu ne peux rien faire toi-même : ne prétends pas manger, te laver ou dormir si ton état ne le dit pas.")
        if (history.isNotEmpty()) {
            appendLine()
            appendLine("Conversation récente :")
            history.takeLast(MAX_HISTORY).forEach { appendLine((if (it.fromPlayer) "Humain : " else "$name : ") + it.text) }
        }
        appendLine()
        appendLine("Humain : ${said.take(MAX_SAID)}")
        append("$name :")
    }
}

const val MAX_HISTORY = 6
const val MAX_SAID = 200
const val MAX_REPLY = 180

private val FORBIDDEN = listOf(
    "intelligence artificielle", "en tant qu'ia", "modèle de langage", "language model", "as an ai",
    "je suis une ia", "assistant virtuel", "je ne peux pas répondre",
)

/**
 * Nettoie la réponse de l'IA ; null si elle est inutilisable (vide, hors sujet, trop longue
 * ou qui sort du personnage) : les textes écrits prennent alors le relais.
 */
fun cleanReply(raw: String?, name: String): String? {
    if (raw.isNullOrBlank()) return null
    var s = raw.trim()
    // Garder la première réplique si le modèle continue le dialogue tout seul.
    s = s.split(Regex("\\n\\s*(Humain|Human|Moi|Toi)\\s*:", RegexOption.IGNORE_CASE)).first()
    s = s.replace(Regex("[*_#`]+"), "")
    if (name.isNotBlank()) s = s.removePrefix("$name :").removePrefix("$name:")
    s = s.replace(Regex("\\s+"), " ").trim()
    s = s.trim('"', '«', '»', ' ', '“', '”')
    if (s.isEmpty()) return null
    val lower = s.lowercase()
    if (FORBIDDEN.any { it in lower }) return null
    if (s.length > MAX_REPLY) {
        // Couper à la dernière fin de phrase qui tient.
        val cut = s.take(MAX_REPLY)
        val end = cut.indexOfLast { it == '.' || it == '!' || it == '?' || it == '…' }
        s = if (end >= 8) cut.take(end + 1) else return null
    }
    return s
}

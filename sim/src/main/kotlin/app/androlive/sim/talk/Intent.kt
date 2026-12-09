package app.androlive.sim.talk

import app.androlive.sim.ActionType
import java.text.Normalizer

/**
 * Ce que le joueur veut dire, compris sans IA. Les ordres sont reconnus ici, pas par l'IA :
 * ils marchent hors ligne, et c'est toujours le moteur qui applique l'action.
 */
enum class TalkIntent(val action: ActionType?) {
    FEED(ActionType.FEED_MEAL),
    TREAT(ActionType.FEED_TREAT),
    WASH(ActionType.WASH),
    PLAY(ActionType.PLAY),
    BED(ActionType.BED),
    PET(ActionType.PET),
    HEAL(ActionType.HEAL),
    GREET(null),
    BYE(null),
    PRAISE(null),
    INSULT(null),
    /** « Ça va ? », « Tu as faim ? » : il répond selon ses jauges. */
    ASK_STATE(null),
    /** Tout le reste : simple bavardage. */
    CHAT(null),
}

/** Minuscules, sans accents, apostrophes et ponctuation remplacées par des espaces. */
fun normalize(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace('œ', 'o')
        .replace(Regex("[^a-z0-9?]+"), " ")
        .trim()

private fun words(norm: String): List<String> = norm.replace("?", " ").split(' ').filter { it.isNotEmpty() }

/**
 * Un mot-clé : `"bain"` = le mot exact ; `"mange*"` = tout mot qui commence ainsi ;
 * `"a table"` (avec espace) = l'expression telle quelle.
 */
private class Keys(vararg val keys: String) {
    fun matches(norm: String, ws: List<String>): Boolean = keys.any { k ->
        when {
            ' ' in k -> " $norm ".replace("?", " ").contains(" $k ")
            k.endsWith('*') -> ws.any { it.startsWith(k.dropLast(1)) }
            else -> k in ws
        }
    }
}

private val NEGATION = Keys("pas", "jamais", "arrete*", "stop", "non", "plus", "evite*", "interdit*")

private val ASK = Keys(
    "ca va", "comment ca va", "comment tu vas", "tu vas bien", "comment vas tu", "tu as faim", "t as faim",
    "tu es fatigue", "t es fatigue", "tu es sale", "t es sale", "tu te sens", "quoi de neuf", "tu es triste",
    "t es triste", "t as sommeil", "tu as sommeil", "tu es malade", "t es malade", "la forme",
)

/** Dans l'ordre : la friandise avant le repas, « bonne nuit » avant « bonjour ». */
private val ACTIONS: List<Pair<TalkIntent, Keys>> = listOf(
    TalkIntent.TREAT to Keys("friandise*", "bonbon*", "gateau*", "sucrerie*", "dessert*", "chocolat*", "biscuit*"),
    TalkIntent.HEAL to Keys("soign*", "medicament*", "medoc*", "remede*", "sirop", "docteur", "tisane", "pansement"),
    TalkIntent.BED to Keys("dodo", "dors", "dormir", "couche", "coucher", "couche toi", "sieste", "bonne nuit", "au lit", "va au lit"),
    TalkIntent.WASH to Keys("lave*", "bain", "douche*", "savon*", "nettoie*", "laver", "toilette"),
    TalkIntent.FEED to Keys("mange", "manger", "mangeons", "manges", "nourri*", "repas", "a table", "bouffe*", "miam", "diner", "dejeuner", "gouter", "petit dejeuner", "a manger"),
    TalkIntent.PLAY to Keys("joue", "jouer", "jouons", "joues", "balle", "on s amuse", "jeu", "jeux", "cache cache", "loup"),
    TalkIntent.PET to Keys("calin*", "caresse*", "bisou*", "gratouille*", "papouille*", "cajol*"),
)

private val BYE = Keys("au revoir", "a plus", "bye", "a demain", "ciao", "salut a plus", "a bientot", "a tout a l heure", "tchao")
private val GREET = Keys("bonjour", "salut", "coucou", "hello", "hey", "bonsoir", "yo", "kikou", "re")
private val PRAISE = Keys(
    "je t aime", "t es mignon", "tu es mignon", "mignon*", "beau", "belle", "bravo", "gentil*", "adorable",
    "chou", "trop bien", "merci", "super", "genial", "champion", "t es le meilleur", "tu es le meilleur",
)
private val INSULT = Keys("idiot*", "nul", "nulle", "moche", "bete", "imbecile", "debile", "puant*", "crotte", "abruti*", "stupide", "con", "conne")

/**
 * Une question qui propose (« tu veux manger ? », « un bonbon ? ») vaut un ordre ; une question
 * qui s'informe (« tu aimes jouer ? », « pourquoi tu dors ? ») n'en est pas un.
 */
private val INQUIRY = Keys(
    "tu aimes", "t aimes", "tu as", "t as", "tu es", "t es", "c est quoi", "pourquoi", "comment", "ou est",
    "quand", "combien", "tu preferes", "est ce que tu aimes", "tu sais",
)

fun parseIntent(text: String): TalkIntent {
    val norm = normalize(text)
    if (norm.isEmpty()) return TalkIntent.CHAT
    val ws = words(norm)
    val question = text.contains('?')
    val negated = NEGATION.matches(norm, ws)

    if (ASK.matches(norm, ws)) return TalkIntent.ASK_STATE
    val action = ACTIONS.firstOrNull { (_, keys) -> keys.matches(norm, ws) }?.first
    if (action != null && !negated && !(question && INQUIRY.matches(norm, ws))) return action
    return when {
        BYE.matches(norm, ws) -> TalkIntent.BYE
        INSULT.matches(norm, ws) && !negated -> TalkIntent.INSULT
        PRAISE.matches(norm, ws) && !negated -> TalkIntent.PRAISE
        GREET.matches(norm, ws) -> TalkIntent.GREET
        else -> TalkIntent.CHAT
    }
}

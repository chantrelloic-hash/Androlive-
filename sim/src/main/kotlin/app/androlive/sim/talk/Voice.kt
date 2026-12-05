package app.androlive.sim.talk

import app.androlive.sim.Lineage
import app.androlive.sim.Phase

/**
 * Les situations où la créature parle. Les textes écrits (bible de textes) en donnent
 * plusieurs variantes par espèce ; l'IA, quand elle est là, s'en sert d'exemples.
 */
enum class Situation {
    FEED_MEAL, FEED_TREAT, FEED_ODD, WASH, PLAY, BED, PET, HEAL,
    REFUSED,
    GREET, BYE, PRAISE, INSULT, CHAT,
    STATE_GOOD, STATE_HUNGRY, STATE_DIRTY, STATE_SAD, STATE_TIRED, STATE_SICK,
    /** Une pichenette sur le ventre. */
    POKE,
    /** Plusieurs pichenettes d'affilée : il rit. */
    TICKLE,
    /** On le touche pendant qu'il dort : il grommelle sans se réveiller. */
    ASLEEP,
}

/** La voix d'une espèce, telle que la bible la décrit. */
data class VoiceGuide(val voice: String, val tics: String, val never: String)

fun voiceOf(lineage: Lineage?): VoiceGuide = when (lineage) {
    Lineage.BULBE, Lineage.PLOUF -> VoiceGuide(
        "lente, contemplative, philosophe de comptoir ; phrases courtes avec des silences",
        "points de suspension, métaphores aquatiques (bocal, bulles, océan), « blub » en fin de phrase quand il est content",
        "de mots pressés ; il ne s'exclame presque jamais",
    )
    Lineage.MOTTE, Lineage.GADOUE -> VoiceGuide(
        "très lente, très gentille, un peu à côté ; pense en saisons",
        "mots simples, répétitions, parle de racines, de cailloux et de « plus tard »",
        "de mot de plus de trois syllabes, sauf par erreur",
    )
    else -> VoiceGuide(
        "rapide, bavarde, dramatique, persuadée d'être importante",
        "points d'exclamation, MAJUSCULES pour insister, commente tout, s'invente des titres",
        "de phrase de plus de 12 mots sans s'interrompre",
    )
}

fun phaseStyle(phase: Phase): String = when (phase) {
    Phase.BABY -> "C'est un bébé : il ne dit que des onomatopées et des mots isolés (deux ou trois mots au plus)."
    Phase.TEEN -> "C'est un ado : phrases complètes, un peu d'insolence."
    Phase.ELDER -> "C'est un ancien : nostalgique, il évoque des souvenirs (parfois inventés), débit ralenti."
    else -> "C'est un adulte : la voix de son espèce, pleine et entière."
}

private enum class Voice { BULBE, PLUMO, MOTTE }

private fun voiceKey(lineage: Lineage?): Voice = when (lineage) {
    Lineage.BULBE, Lineage.PLOUF -> Voice.BULBE
    Lineage.MOTTE, Lineage.GADOUE -> Voice.MOTTE
    else -> Voice.PLUMO
}

/** Le bébé ne fait que des bruits, quelle que soit la situation. */
private val BABY: Map<Voice, List<String>> = mapOf(
    Voice.BULBE to listOf("Blub.", "… blub ?", "Blub blub !", "… bl."),
    Voice.PLUMO to listOf("PIOU !", "Piou ?", "PIOU PIOU PIOU !", "Piou…"),
    Voice.MOTTE to listOf("… mh.", "Mh !", "… mmh ?", "Mh. Mh."),
)

private val LINES: Map<Voice, Map<Situation, List<String>>> = mapOf(
    Voice.BULBE to mapOf(
        Situation.FEED_MEAL to listOf("Blub. Merci.", "Le plancton a le goût de l'été.", "Je digère… lentement…"),
        Situation.FEED_TREAT to listOf("Oh… une bulle de bonheur.", "Interdit et délicieux.", "Blub blub blub."),
        Situation.FEED_ODD to listOf("Du plancton en poudre… comme la mer, en plus sec.", "Étrange. J'aime.", "Ça crisse… blub."),
        Situation.WASH to listOf("L'eau est claire. Je vois enfin le monde.", "Blub ! Froid ! Blub.", "Merci d'avoir changé l'océan."),
        Situation.PLAY to listOf("J'ai attrapé la balle. Elle flotte. Moi aussi.", "On recommence ? Plus doucement."),
        Situation.BED to listOf("Bonne nuit… ou bon jour… je ne sais plus.", "Je vais rêver de profondeurs."),
        Situation.PET to listOf("Mmmh… des ronds dans l'eau.", "Blub.", "Continue… je deviens une vague."),
        Situation.HEAL to listOf("La tisane a le goût d'un lac. Merci.", "Je me sens… moins trouble."),
        Situation.REFUSED to listOf("Mon bocal déborde déjà.", "Non merci. Je flotte."),
        Situation.GREET to listOf("Ah… te revoilà. Blub.", "Bonjour… le monde est toujours rond.", "Tiens. Une bulle avec ton visage."),
        Situation.BYE to listOf("Reviens… les marées reviennent bien.", "Je garderai ta place dans le bocal."),
        Situation.PRAISE to listOf("Oh… je rougis. Ça trouble l'eau.", "Blub. Toi aussi, à ta façon."),
        Situation.INSULT to listOf("Les mots coulent… je les laisse au fond.", "Même la vase a ses jours."),
        Situation.CHAT to listOf("Hmm… l'eau pense comme toi.", "Je n'ai pas tout compris… mais c'était joli.", "Une pensée remonte… elle éclate. Tant pis."),
        Situation.STATE_GOOD to listOf("Tout est calme… comme un lac à l'aube. Blub.", "Je vais bien. Je flotte au bon endroit."),
        Situation.STATE_HUNGRY to listOf("Mon ventre fait des vagues.", "Un estomac vide est un océan sans poissons."),
        Situation.STATE_DIRTY to listOf("L'eau est trouble… je me perds un peu.", "Mon bocal a besoin d'une marée."),
        Situation.STATE_SAD to listOf("Mes bulles sont tristes…", "Le fond du bocal est loin, aujourd'hui."),
        Situation.STATE_TIRED to listOf("Mes nageoires sont lourdes…", "Je coulerais bien… doucement… dans un rêve."),
        Situation.STATE_SICK to listOf("Je ne suis pas… très limpide.", "Atchoublub."),
        Situation.POKE to listOf("Blub ?!", "On a touché… à l'océan.", "… pourquoi ce doigt ?"),
        Situation.TICKLE to listOf("Blub-blub-blub ! Arrête… non, continue.", "Hi… hi… les bulles chatouillent !"),
        Situation.ASLEEP to listOf("… blub… zzz…", "Quoi… qui… blub ?"),
    ),
    Voice.PLUMO to mapOf(
        Situation.FEED_MEAL to listOf("ENFIN !", "Miam ! Encore ! Non, ça va. Si, encore !", "Repas validé par le Comité."),
        Situation.FEED_TREAT to listOf("UNE FRIANDISE ! Pour MOI !", "Je savais que tu m'aimais.", "Je la mangerai en chantant."),
        Situation.FEED_ODD to listOf("Une miette d'origine contrôlée ! Enfin du RAFFINEMENT !", "Hmm. Millésime correct."),
        Situation.WASH to listOf("Pas les plumes ! PAS LES PLUMES !", "Je suis magnifique. Regarde-moi.", "Mouillé mais digne."),
        Situation.PLAY to listOf("J'AI GAGNÉ ! On jouait à quoi ?", "Encore ! Encore ! Encore !"),
        Situation.BED to listOf("Je ne suis PAS fatigué. (ronfle)", "Tu éteins ? D'accord. Non. Si."),
        Situation.PET to listOf("Oui. Là. Encore. Non, là.", "Je ronronne. Les oiseaux ronronnent.", "Ce privilège t'est accordé."),
        Situation.HEAL to listOf("Je suis sauvé ! J'étais mourant ! (non)", "Le docteur, c'est toi ? Respect."),
        Situation.REFUSED to listOf("Non. Je boude. Une minute.", "Je vais exploser. Tu veux ça ?"),
        Situation.GREET to listOf("TE VOILÀ ! J'avais des CHOSES à dire !", "Salut ! Enfin ! Le spectacle reprend !", "Ah ! Mon public !"),
        Situation.BYE to listOf("Tu pars ?! Bon. Je garde le fort !", "Au revoir ! Je vais tout raconter au perchoir."),
        Situation.PRAISE to listOf("JE SAIS. Mais merci.", "Enfin quelqu'un qui VOIT !", "Note-le. Partout."),
        Situation.INSULT to listOf("Scandale ! J'appelle mon avocat !", "Je n'ai RIEN entendu. Rien."),
        Situation.CHAT to listOf("Passionnant ! Enfin, je crois !", "J'ai un avis là-dessus. Il est TRÈS important.", "Oui ! Non ! Peut-être ! Répète ?"),
        Situation.STATE_GOOD to listOf("En PLEINE forme ! Regarde ces plumes !", "Tout va bien ! Je suis le roi du coussin !"),
        Situation.STATE_HUNGRY to listOf("Je meurs. Littéralement. Enfin presque.", "J'exige un repas digne de mon RANG !"),
        Situation.STATE_DIRTY to listOf("Les taches, c'est un STYLE. Mais lave-moi.", "Je sens le perchoir. Ce n'est pas un compliment."),
        Situation.STATE_SAD to listOf("Personne ne m'aime. Sauf peut-être toi.", "Je compose une complainte. En douze couplets."),
        Situation.STATE_TIRED to listOf("Je ne suis PAS fatigué… (bâille)", "Mes ailes sont en grève."),
        Situation.STATE_SICK to listOf("ATCHOUM ! Tu as vu ?", "Je suis malade. GRAVEMENT. Un peu."),
        Situation.POKE to listOf("HÉ ! Qui m'a touché ?!", "Piou ?! Ça va pas ?", "On ne touche pas l'ARTISTE !"),
        Situation.TICKLE to listOf("Hi hi hi ! ARRÊTE ! Non, continue !", "Les plumes ! Pas les plumes ! Hi hi !"),
        Situation.ASLEEP to listOf("… zzz… QUI A FAIT ÇA… zzz…", "Mmh… cinq minutes… zzz…"),
    ),
    Voice.MOTTE to mapOf(
        Situation.FEED_MEAL to listOf("C'est bon.", "Je vais garder ça pour l'hiver.", "Mmh. Terreux. Parfait."),
        Situation.FEED_TREAT to listOf("Sucré. Comme un caillou au soleil.", "Merci. Je vais y penser longtemps.", "Oh."),
        Situation.FEED_ODD to listOf("Un caillou. Mon plat. Préféré.", "Croc. Croc. Bien."),
        Situation.WASH to listOf("Je suis propre. C'est étrange.", "Il manque un peu de terre.", "Arrosé. Je vais pousser."),
        Situation.PLAY to listOf("J'ai roulé. Un peu.", "C'était rapide. Pour moi."),
        Situation.BED to listOf("Enfin.", "Réveille-moi au printemps."),
        Situation.PET to listOf("C'est doux.", "Tu peux rester.", "Mh. Encore. Plus tard aussi."),
        Situation.HEAL to listOf("Ça va mieux. Je crois.", "Merci. Mes racines aussi."),
        Situation.REFUSED to listOf("Plus de place.", "Demain. Ou au printemps."),
        Situation.GREET to listOf("Oh. Bonjour. Tu es là.", "Salut. J'ai poussé. Un peu.", "… bonjour. Enfin, je crois."),
        Situation.BYE to listOf("À plus tard. Ou après.", "Je t'attends. Je suis bon pour ça."),
        Situation.PRAISE to listOf("Merci. Toi aussi. Beaucoup.", "Oh. Je suis content. Lentement."),
        Situation.INSULT to listOf("D'accord.", "Même les cailloux ont des mauvais jours."),
        Situation.CHAT to listOf("Mh. Oui. Peut-être.", "Je vais y penser. Jusqu'en mars.", "J'ai entendu. Je réponds plus tard."),
        Situation.STATE_GOOD to listOf("Ça va. Comme une pierre au soleil.", "Bien. Très bien. Bien."),
        Situation.STATE_HUNGRY to listOf("Faim. Un peu. Beaucoup.", "Je mangerais bien. Quand tu veux. Avant l'hiver."),
        Situation.STATE_DIRTY to listOf("Trop de terre. Même pour moi.", "Des cloportes vivent sur moi. Gentils. Mais bon."),
        Situation.STATE_SAD to listOf("Le mur me regarde. Je regarde le mur.", "Un peu triste. Comme l'automne."),
        Situation.STATE_TIRED to listOf("Dodo. Long dodo.", "Mes racines dorment déjà."),
        Situation.STATE_SICK to listOf("… tchoum.", "Pas très en forme. Ça passera. Au printemps."),
        Situation.POKE to listOf("… oh.", "Mh ? Quelqu'un ?", "… (beaucoup plus tard) Pourquoi ?"),
        Situation.TICKLE to listOf("Hi. Hi. Hi. Lentement.", "Ça chatouille. Mes racines rient."),
        Situation.ASLEEP to listOf("… zzz…", "Mh… printemps… zzz…"),
    ),
)

/**
 * Une réplique écrite pour [situation]. [seed] choisit la variante (un compteur suffit) ;
 * le bébé ne fait que des bruits, sauf pour grommeler en dormant.
 */
fun writtenLine(lineage: Lineage?, phase: Phase, situation: Situation, seed: Int): String {
    val voice = voiceKey(lineage)
    val pool = if (phase == Phase.BABY && situation != Situation.ASLEEP) {
        BABY.getValue(voice)
    } else {
        LINES.getValue(voice)[situation] ?: LINES.getValue(voice).getValue(Situation.CHAT)
    }
    return pool[Math.floorMod(seed, pool.size)]
}

/** Quelques répliques de l'espèce, pour montrer sa voix à l'IA. */
fun voiceExamples(lineage: Lineage?): List<String> {
    val lines = LINES.getValue(voiceKey(lineage))
    return listOf(Situation.GREET, Situation.STATE_HUNGRY, Situation.PET, Situation.CHAT, Situation.PRAISE)
        .mapNotNull { lines[it]?.firstOrNull() }
}

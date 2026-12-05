package app.androlive.sim.talk

import app.androlive.sim.ActionType
import app.androlive.sim.Illness
import app.androlive.sim.Lineage
import app.androlive.sim.Needs
import app.androlive.sim.Phase
import app.androlive.sim.T0
import app.androlive.sim.creature
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TalkTest {

    @Nested
    inner class Ordres {
        @ParameterizedTest(name = "« {0} » → {1}")
        @CsvSource(
            delimiter = '|',
            value = [
                "Mange !|FEED",
                "à table|FEED",
                "Tu veux manger ?|FEED",
                "on va te nourrir|FEED",
                "Tiens, une friandise|TREAT",
                "un petit bonbon ?|TREAT",
                "Allez, au bain|WASH",
                "Je vais te laver|WASH",
                "on joue ?|PLAY",
                "Viens jouer à la balle|PLAY",
                "Bonne nuit !|BED",
                "Au dodo|BED",
                "Un gros câlin|PET",
                "je te fais des gratouilles|PET",
                "Je vais te soigner|HEAL",
                "Prends ton médicament|HEAL",
            ],
        )
        fun `un ordre clair devient une action`(said: String, expected: TalkIntent) {
            assertEquals(expected, parseIntent(said))
        }

        @ParameterizedTest(name = "« {0} » → pas d'action")
        @CsvSource(
            delimiter = '|',
            value = [
                "Ne mange pas ça",
                "Pas de bain aujourd'hui",
                "Arrête de jouer",
                "tu aimes manger ?",
                "Tu as faim ?",
                "Ça va ?",
                "Il fait beau dehors",
            ],
        )
        fun `une negation ou une question ne declenche rien`(said: String) {
            assertNull(parseIntent(said).action)
        }

        @Test
        fun `un message vide n'est que du bavardage`() {
            assertEquals(TalkIntent.CHAT, parseIntent("  !! "))
        }

        @Test
        fun `les questions sur son etat sont comprises`() {
            assertEquals(TalkIntent.ASK_STATE, parseIntent("Ça va, mon grand ?"))
            assertEquals(TalkIntent.ASK_STATE, parseIntent("t'as faim ?"))
            assertEquals(TalkIntent.ASK_STATE, parseIntent("Tu es fatigué ?"))
        }

        @Test
        fun `salutations, compliments et insultes`() {
            assertEquals(TalkIntent.GREET, parseIntent("Coucou !"))
            assertEquals(TalkIntent.BYE, parseIntent("À demain"))
            assertEquals(TalkIntent.PRAISE, parseIntent("Je t'aime"))
            assertEquals(TalkIntent.PRAISE, parseIntent("T'es trop mignon"))
            assertEquals(TalkIntent.INSULT, parseIntent("T'es nul"))
            assertEquals(TalkIntent.CHAT, parseIntent("Tu n'es pas nul"))
        }

        @Test
        fun `les accents et majuscules ne comptent pas`() {
            assertEquals("a table ca va", normalize("À TABLE, ça va"))
            assertEquals("je te fais un calin", normalize("Je te fais un Câlin !"))
        }
    }

    @Nested
    inner class Voix {
        @Test
        fun `chaque espece a une replique pour chaque situation`() {
            listOf(Lineage.BULBE, Lineage.PLUMO, Lineage.MOTTE).forEach { l ->
                Situation.entries.forEach { s ->
                    val line = writtenLine(l, Phase.ADULT, s, seed = 0)
                    assertTrue(line.isNotBlank(), "$l $s")
                    assertTrue(line.length <= 70, "trop long pour une bulle : $l $s « $line »")
                }
            }
        }

        @Test
        fun `le bebe ne fait que des bruits`() {
            assertTrue(writtenLine(Lineage.PLUMO, Phase.BABY, Situation.CHAT, 0).contains("PIOU", ignoreCase = true))
            assertTrue(writtenLine(Lineage.BULBE, Phase.BABY, Situation.FEED_MEAL, 3).contains("bl", ignoreCase = true))
        }

        @Test
        fun `le compteur fait varier la replique sans jamais sortir de la liste`() {
            val lines = (0..20).map { writtenLine(Lineage.MOTTE, Phase.TEEN, Situation.FEED_MEAL, it) }.toSet()
            assertTrue(lines.size > 1)
            assertNotNull(writtenLine(Lineage.MOTTE, Phase.TEEN, Situation.FEED_MEAL, -7))
        }

        @Test
        fun `les hybrides empruntent une voix`() {
            assertEquals(voiceOf(Lineage.BULBE), voiceOf(Lineage.PLOUF))
            assertEquals(voiceOf(Lineage.PLUMO), voiceOf(null))
        }
    }

    @Nested
    inner class Repli {
        @Test
        fun `ca va repond selon la pire jauge`() {
            val hungry = creature(needs = Needs.FULL.copy(hunger = 5.0))
            assertEquals(Situation.STATE_HUNGRY, fallbackSituation(TalkIntent.ASK_STATE, null, hungry))
            val fine = creature()
            assertEquals(Situation.STATE_GOOD, fallbackSituation(TalkIntent.ASK_STATE, null, fine))
            val sick = creature().copy(illnesses = mapOf(Illness.RHUME to T0))
            assertEquals(Situation.STATE_SICK, fallbackSituation(TalkIntent.ASK_STATE, null, sick))
        }

        @Test
        fun `une action faite ou refusee prime sur le reste`() {
            val c = creature()
            assertEquals(Situation.WASH, fallbackSituation(TalkIntent.WASH, ActionOutcome(ActionType.WASH, false), c))
            assertEquals(Situation.REFUSED, fallbackSituation(TalkIntent.FEED, ActionOutcome(ActionType.FEED_MEAL, true), c))
        }

        @Test
        fun `endormi, il grommelle`() {
            val c = creature(asleep = true)
            assertEquals(Situation.ASLEEP, fallbackSituation(TalkIntent.CHAT, null, c))
        }
    }

    @Nested
    inner class Consigne {
        @Test
        fun `la consigne decrit l'etat reel et l'action faite`() {
            val c = creature(Lineage.BULBE, needs = Needs.FULL.copy(hunger = 5.0)).copy(name = "Gloup")
            val p = buildPrompt(c, "Coucou", ActionOutcome(ActionType.WASH, refused = false), traits = listOf("Câlin"))
            assertTrue("Gloup" in p)
            assertTrue("faim : au plus mal" in p)
            assertTrue("le laver" in p)
            assertTrue("Câlin" in p)
            assertTrue("blub" in p)
            assertTrue(p.trimEnd().endsWith("Gloup :"))
        }

        @Test
        fun `la consigne reste courte meme avec un long historique`() {
            val c = creature().copy(name = "Pif")
            val history = (1..40).map { TalkTurn(it % 2 == 0, "réplique numéro $it ".repeat(5)) }
            val p = buildPrompt(c, "x".repeat(5000), null, history)
            assertFalse("réplique numéro 1 " in p)
            assertTrue(p.length < 3500, "consigne de ${p.length} caractères")
        }
    }

    @Nested
    inner class Nettoyage {
        @Test
        fun `nettoie les guillemets, le nom et la suite inventee`() {
            assertEquals("Blub. Merci.", cleanReply("Gloup : « Blub. Merci. »\nHumain : et ensuite ?", "Gloup"))
            assertEquals("ENFIN !", cleanReply("**ENFIN !**", "Pif"))
        }

        @Test
        fun `rejette ce qui sort du personnage`() {
            assertNull(cleanReply("En tant qu'IA, je ne mange pas.", "Pif"))
            assertNull(cleanReply("   ", "Pif"))
            assertNull(cleanReply(null, "Pif"))
        }

        @Test
        fun `coupe proprement une reponse trop longue`() {
            val long = "Je suis content. " + "Vraiment très très content ".repeat(20)
            assertEquals("Je suis content.", cleanReply(long, "Pif"))
        }
    }
}

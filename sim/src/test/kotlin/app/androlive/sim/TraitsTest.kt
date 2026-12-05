package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Sans facteur propre à la créature : les seuils de la spec, exactement. */
private val EXACT = Tuning(traitJitter = 0.0)

private val DAY0: LocalDate = T0.atZone(ZONE).toLocalDate()

private fun at(day: Long, hour: Int, minute: Int = 0): Instant =
    DAY0.plusDays(day).atTime(hour, minute).atZone(ZONE).toInstant()

/** Fin du jour simulé [day] (clos à 4 h le lendemain), plus une heure. */
private fun afterClose(day: Long): Instant = at(day + 1, 5)

private class Run(var c: Creature, val tuning: Tuning) {
    val events = mutableListOf<SimEvent>()

    fun act(action: ActionType, instant: Instant) {
        val r = applyAction(c, action, instant, ZONE, tuning)
        c = r.state
        events += r.events
    }

    fun until(instant: Instant) {
        val r = simulate(c, instant, ZONE, tuning)
        c = r.state
        events += r.events
    }

    inline fun <reified E : SimEvent> all(): List<E> = events.filterIsInstance<E>()
}

/** [perDay] actions chaque jour pendant [days] jours, l'après-midi, puis la clôture du dernier jour. */
private fun live(c: Creature, days: Long, tuning: Tuning, vararg perDay: Pair<Int, ActionType>): Run {
    val run = Run(c, tuning)
    for (d in 0 until days) {
        perDay.forEachIndexed { i, (hour, action) -> run.act(action, at(d, hour, i)) }
    }
    run.until(afterClose(days - 1))
    return run
}

/** Motte : lente, elle garde assez d'énergie pour 3 jeux l'après-midi. */
private val PLAYER_DAY = arrayOf(13 to ActionType.FEED_MEAL, 16 to ActionType.PLAY, 17 to ActionType.PLAY, 18 to ActionType.PLAY)

class TraitsTest {

    @Nested
    inner class Acquisition {
        @Test
        fun `3 jours a 3 jeux par jour donnent Joueur, pas 2 jours`() {
            val two = live(creature(Lineage.MOTTE, Phase.ADULT), 2, EXACT, *PLAYER_DAY)
            assertTrue(two.all<TraitGained>().isEmpty())
            val three = live(creature(Lineage.MOTTE, Phase.ADULT), 3, EXACT, *PLAYER_DAY)
            val gained = three.all<TraitGained>().single()
            assertEquals(Trait.JOUEUR, gained.trait)
            assertEquals(at(3, 4), gained.at, "évalué à la clôture du jour, à 4 h")
            assertTrue(three.c.has(Trait.JOUEUR))
        }

        @Test
        fun `seuils secrets - selon la creature, 3 jeux par jour suffisent ou non`() {
            val outcomes = (1L..30).map { id ->
                live(creature(Lineage.MOTTE, Phase.ADULT, id = id), 3, Tuning.DEFAULT, *PLAYER_DAY).c.has(Trait.JOUEUR)
            }
            assertTrue(outcomes.any { it } && outcomes.any { !it }, "$outcomes")
        }

        @Test
        fun `facteur propre - entre 0,8 et 1,2, stable pour une creature`() {
            for (id in 1L..200) for (trait in Trait.entries) {
                val c = creature(id = id)
                val j = jitter(c, trait, Tuning.DEFAULT)
                assertTrue(j in 0.8..1.2)
                assertEquals(j, jitter(c, trait, Tuning.DEFAULT))
            }
        }

        @Test
        fun `Siesteur - 2 siestes par jour pendant 3 jours`() {
            val run = live(
                creature(Lineage.PLUMO, Phase.ADULT), 3, EXACT,
                13 to ActionType.FEED_MEAL, 14 to ActionType.BED, 17 to ActionType.BED,
            )
            assertTrue(run.c.has(Trait.SIESTEUR), "${run.all<TraitGained>()}")
        }

        @Test
        fun `Maniaque - 5 lavages alors qu'il est deja propre`() {
            val run = live(
                creature(Lineage.PLUMO, Phase.ADULT), 3, EXACT,
                // Le premier lavage du jour trouve souvent une créature déjà sale : il ne compte pas.
                13 to ActionType.FEED_MEAL, 15 to ActionType.WASH, 16 to ActionType.WASH, 18 to ActionType.WASH,
            )
            assertTrue(run.c.has(Trait.MANIAQUE), "${run.all<TraitGained>()}")
        }

        @Test
        fun `Couche-tard - couche apres minuit 2 soirs sur 3`() {
            // Bulbe, nocturne, est encore éveillé à minuit et demi : le coucher compte.
            val run = Run(creature(Lineage.BULBE, Phase.ADULT), EXACT)
            for (d in 0L until 3) {
                run.act(ActionType.FEED_MEAL, at(d, 13))
                run.act(ActionType.PLAY, at(d, 15))
                if (d < 2) run.act(ActionType.BED, at(d + 1, 0, 30))
            }
            run.until(afterClose(2))
            assertTrue(run.c.has(Trait.COUCHE_TARD), "${run.all<TraitGained>()}")
        }

        @Test
        fun `Sauvage - presque aucune interaction pendant 3 jours`() {
            val run = live(creature(Lineage.MOTTE, Phase.ADULT), 3, EXACT, 13 to ActionType.FEED_MEAL)
            assertTrue(run.c.has(Trait.SAUVAGE), "${run.all<TraitGained>()}")
        }

        @Test
        fun `Farouche - premiere action apres plus de 48 h d'absence`() {
            val c = creature(Lineage.MOTTE, Phase.ADULT).copy(lastActionAt = T0)
            val soon = applyAction(c, ActionType.PET, T0.plusHours(47), ZONE, EXACT)
            assertFalse(soon.state.has(Trait.FAROUCHE))
            val late = applyAction(c, ActionType.PET, T0.plusHours(49), ZONE, EXACT)
            assertTrue(late.state.has(Trait.FAROUCHE))
            assertEquals(T0.plusHours(49), late.events.filterIsInstance<TraitGained>().single().at)
        }

        @Test
        fun `Rancunier - 3 rappels ignores d'affilee, une action remet a zero`() {
            var c = creature(Lineage.MOTTE, Phase.ADULT)
            for (i in 0L until 3) {
                c = reminderSent(simulate(c, T0.plusHours(3 * i), ZONE, EXACT).state, T0.plusHours(3 * i))
            }
            val ignored = simulate(c, T0.plusHours(9), ZONE, EXACT)
            assertTrue(ignored.state.has(Trait.RANCUNIER))
            assertEquals(T0.plusHours(8), ignored.events.filterIsInstance<TraitGained>().single().at)

            var answered = creature(Lineage.MOTTE, Phase.ADULT)
            for (i in 0L until 3) {
                answered = reminderSent(simulate(answered, T0.plusHours(3 * i), ZONE, EXACT).state, T0.plusHours(3 * i))
                if (i == 1L) answered = applyAction(answered, ActionType.PET, T0.plusHours(3 * i + 1), ZONE, EXACT).state
            }
            assertFalse(simulate(answered, T0.plusHours(9), ZONE, EXACT).state.has(Trait.RANCUNIER))
        }

        @Test
        fun `Survivant - revenu de la detresse 48, il devient cicatrice`() {
            val c = creature(Lineage.MOTTE, Phase.ADULT, distress = 4.0).copy(reachedWill = true)
            val r = simulate(c, T0.plusHours(3), ZONE, EXACT)
            assertEquals(Trait.SURVIVANT, r.state.scar)
            assertEquals(T0.plusHours(2), r.events.filterIsInstance<ScarFormed>().single().at)
            assertFalse(r.state.reachedWill)
        }

        @Test
        fun `la detresse 48 arme Survivant`() {
            val c = creature(Lineage.MOTTE, Phase.ADULT, needs = Needs(0.0, 0.0, 0.0, 50.0), distress = 47.0)
                .copy(emptySince = mapOf(Need.HUNGER to T0, Need.CLEAN to T0, Need.MOOD to T0))
            assertTrue(simulate(c, T0.plusHours(2), ZONE, EXACT).state.reachedWill)
        }
    }

    @Nested
    inner class Emplacements {
        private val base = creature(Lineage.PLUMO, Phase.ADULT).copy(
            traits = listOf(
                ActiveTrait(Trait.JOUEUR, T0.minus(Duration.ofDays(3))),
                ActiveTrait(Trait.SIESTEUR, T0.minus(Duration.ofDays(2))),
                ActiveTrait(Trait.MANIAQUE, T0.minus(Duration.ofDays(1))),
            ),
        )

        @Test
        fun `un 4e trait chasse le plus ancien`() {
            val events = mutableListOf<SimEvent>()
            val c = gainTrait(base, Trait.GOURMAND, T0, events)
            assertEquals(listOf(Trait.SIESTEUR, Trait.MANIAQUE, Trait.GOURMAND), c.traits.map { it.trait })
            assertEquals(TraitGained(T0, Trait.GOURMAND, Trait.JOUEUR), events.single())
        }

        @Test
        fun `Calin chasse son oppose Sauvage, meme avec de la place`() {
            val wild = creature().copy(traits = listOf(ActiveTrait(Trait.SAUVAGE, T0)))
            val events = mutableListOf<SimEvent>()
            val c = gainTrait(wild, Trait.CALIN, T0.plusHours(1), events)
            assertEquals(listOf(Trait.CALIN), c.traits.map { it.trait })
            assertEquals(Trait.SAUVAGE, (events.single() as TraitGained).replaced)
        }

        @Test
        fun `cicatrice - Sauvage tenu 7 jours devient permanent et ne compte plus dans les 3`() {
            val wild = creature(Lineage.MOTTE, Phase.ADULT).copy(
                traits = listOf(
                    ActiveTrait(Trait.SAUVAGE, T0.minus(Duration.ofDays(7))),
                    ActiveTrait(Trait.SIESTEUR, T0.minus(Duration.ofDays(1))),
                ),
                recentDays = listOf(CareStats(), CareStats()),
            )
            val r = simulate(wild, afterClose(0), ZONE, EXACT)
            assertEquals(Trait.SAUVAGE, r.state.scar)
            assertTrue(r.events.any { it is ScarFormed && it.trait == Trait.SAUVAGE })
            assertTrue(r.state.traits.none { it.trait == Trait.SAUVAGE })
            assertTrue(r.state.has(Trait.SAUVAGE), "la cicatrice garde ses effets")
        }

        @Test
        fun `une seule cicatrice par vie`() {
            val c = creature(Lineage.MOTTE, Phase.ADULT, distress = 2.0).copy(scar = Trait.SAUVAGE, reachedWill = true)
            val r = simulate(c, T0.plusHours(2), ZONE, EXACT)
            assertEquals(Trait.SAUVAGE, r.state.scar)
            assertTrue(r.state.traits.any { it.trait == Trait.SURVIVANT })
        }

        @Test
        fun `perte - 3 jours sans le comportement, le trait s'en va`() {
            val player = creature(Lineage.PLUMO, Phase.ADULT).copy(
                traits = listOf(ActiveTrait(Trait.JOUEUR, T0.minus(Duration.ofDays(5)))),
                recentDays = listOf(CareStats(), CareStats()),
            )
            val r = simulate(player, afterClose(0), ZONE, EXACT)
            assertEquals(TraitLost(at(1, 4), Trait.JOUEUR), r.events.filterIsInstance<TraitLost>().single())
            assertFalse(r.state.has(Trait.JOUEUR))
        }

        @Test
        fun `un seul bon jour sur 3 suffit a garder le trait`() {
            val played = CareStats(actions = mapOf(ActionType.PLAY to 3))
            val player = creature(Lineage.PLUMO, Phase.ADULT).copy(
                traits = listOf(ActiveTrait(Trait.JOUEUR, T0.minus(Duration.ofDays(5)))),
                recentDays = listOf(played, CareStats()),
            )
            assertTrue(simulate(player, afterClose(0), ZONE, EXACT).state.has(Trait.JOUEUR))
        }
    }

    @Nested
    inner class Effets {
        private fun with(trait: Trait, c: Creature = creature(Lineage.PLUMO, Phase.ADULT)) =
            c.copy(traits = listOf(ActiveTrait(trait, T0.minus(Duration.ofDays(1)))))

        @Test
        fun `Calin - caresse +8 au lieu de +5`() {
            val needs = Needs(80.0, 80.0, 50.0, 80.0)
            val plain = applyAction(creature(Lineage.PLUMO, Phase.ADULT, needs = needs), ActionType.PET, T0, ZONE, EXACT)
            val cuddly = applyAction(with(Trait.CALIN, creature(Lineage.PLUMO, Phase.ADULT, needs = needs)), ActionType.PET, T0, ZONE, EXACT)
            assertEquals(55.0, plain.state.needs.mood, 1e-9)
            assertEquals(58.0, cuddly.state.needs.mood, 1e-9)
        }

        @Test
        fun `Joueur - l'humeur baisse 20 pour cent moins vite`() {
            val lost = { c: Creature -> 100 - simulate(c, T0.plusHours(2), ZONE, EXACT).state.needs.mood }
            assertEquals(lost(creature(Lineage.PLUMO, Phase.ADULT)) * 0.8, lost(with(Trait.JOUEUR)), 1e-6)
        }

        @Test
        fun `Couche-tard - la fenetre de sommeil est decalee de 2 h`() {
            val plain = applyAction(creature(Lineage.PLUMO, Phase.ADULT), ActionType.BED, at(0, 22), ZONE, EXACT)
            assertEquals(SleepKind.NIGHT, plain.state.sleepKind)
            val late = applyAction(with(Trait.COUCHE_TARD), ActionType.BED, at(0, 22), ZONE, EXACT)
            assertEquals(SleepKind.NAP, late.state.sleepKind)
            val later = applyAction(with(Trait.COUCHE_TARD), ActionType.BED, at(0, 23, 30), ZONE, EXACT)
            assertEquals(at(1, 9), later.state.sleepUntil)
        }

        @Test
        fun `Maniaque - humeur -10 quand la proprete passe sous 50`() {
            val needs = Needs(100.0, 52.0, 100.0, 100.0)
            val plain = simulate(creature(Lineage.PLUMO, Phase.ADULT, needs = needs), T0.plusHours(2), ZONE, EXACT).state
            val fussy = simulate(with(Trait.MANIAQUE, creature(Lineage.PLUMO, Phase.ADULT, needs = needs)), T0.plusHours(2), ZONE, EXACT).state
            assertTrue(plain.needs.clean < 50)
            assertEquals(plain.needs.mood - 10.0, fussy.needs.mood, 1e-6)
        }

        @Test
        fun `Gourmand - refuse environ 1 repas sur 5`() {
            val greedy = with(Trait.GOURMAND, creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(20.0, 80.0, 80.0, 80.0)))
            val refused = (0L until 200).count { i ->
                val c = greedy.copy(lastUpdate = T0.plusSeconds(i * 3700), lastActionAt = T0.plusSeconds(i * 3700))
                applyAction(c, ActionType.FEED_MEAL, c.lastUpdate, ZONE, EXACT).events
                    .any { it is ActionRefused && it.reason == RefusalReason.GREEDY }
            }
            assertTrue(refused in 20..60, "$refused refus sur 200")
        }

        @Test
        fun `Sauvage - fuit environ 1 caresse sur 3, et ses besoins baissent 10 pour cent moins vite`() {
            val wild = with(Trait.SAUVAGE, creature(Lineage.PLUMO, Phase.ADULT))
            val fled = (0L until 300).count { i ->
                val c = wild.copy(lastUpdate = T0.plusSeconds(i * 3700), lastActionAt = T0.plusSeconds(i * 3700))
                applyAction(c, ActionType.PET, c.lastUpdate, ZONE, EXACT).events
                    .any { it is ActionRefused && it.reason == RefusalReason.FLED }
            }
            assertTrue(fled in 70..130, "$fled fuites sur 300")
            val lostHunger = { c: Creature -> 100 - simulate(c, T0.plusHours(2), ZONE, EXACT).state.needs.hunger }
            assertEquals(lostHunger(creature(Lineage.PLUMO, Phase.ADULT)) * 0.9, lostHunger(wild), 1e-6)
        }

        @Test
        fun `aucun trait au depart`() {
            val c = creature()
            assertTrue(c.traits.isEmpty())
            assertNull(c.scar)
        }
    }
}

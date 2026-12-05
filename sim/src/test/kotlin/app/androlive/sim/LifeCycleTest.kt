package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Besoins figés : utile pour tester l'évolution et la vieillesse sans que les jauges bougent. */
private val FROZEN = Tuning(baseDecayPerHour = Need.entries.associateWith { 0.0 })

private fun near(expected: Instant, actual: Instant?, tolerance: Duration = Duration.ofMillis(1)): Boolean =
    actual != null && Duration.between(expected, actual).abs() <= tolerance

private fun Creature.atAge(age: Duration): Creature = copy(bornAt = lastUpdate.minus(age))

class LifeCycleTest {

    @Nested
    inner class Evolution {
        @Test
        fun `evolution soignee - bebe a 80 partout devient Ado Soigne a exactement 2 jours`() {
            val baby = creature(phase = Phase.BABY, needs = Needs(80.0, 80.0, 80.0, 80.0), age = Duration.ZERO)
            val result = simulate(baby, T0.plus(Duration.ofDays(3)), ZONE, FROZEN)
            val evolved = result.events.filterIsInstance<Evolved>().single()
            assertEquals(T0.plus(Duration.ofDays(2)), evolved.at)
            assertEquals(Form.PLUMO_BEBE, evolved.from)
            assertEquals(Form.PLUMET, evolved.to)
            assertEquals(Phase.TEEN, result.state.phase)
        }

        @Test
        fun `bebe mal soigne - Ado Debraille`() {
            val baby = creature(phase = Phase.BABY, needs = Needs(40.0, 40.0, 40.0, 40.0), age = Duration.ZERO)
            val result = simulate(baby, T0.plus(Duration.ofDays(3)), ZONE, FROZEN)
            assertEquals(Form.EBOURIFFE, result.state.form)
        }

        @Test
        fun `priorite negligence - ado avec score 75 mais 30 h de negligence devient adulte neglige`() {
            val teen = creature(age = Duration.ofDays(7).minusHours(1)).copy(
                phaseStats = CareStats(careIntegral = 75.0 * 100, hours = 100.0, neglectHours = 30.0),
            )
            val result = simulate(teen, T0.plusHours(2), ZONE, FROZEN)
            assertEquals(Phase.ADULT, result.state.phase)
            assertEquals(Form.CORBEAU_NOTAIRE, result.state.form)
        }

        @Test
        fun `ado qui joue beaucoup - adulte excentrique`() {
            val teen = creature(age = Duration.ofDays(7).minusHours(1)).copy(
                phaseStats = CareStats(
                    careIntegral = 90.0 * 100, hours = 100.0,
                    actions = mapOf(ActionType.PLAY to 5, ActionType.FEED_MEAL to 5),
                ),
            )
            assertEquals(Form.PIGEON_OPERA, simulate(teen, T0.plusHours(2), ZONE, FROZEN).state.form)
        }

        @Test
        fun `ado bien soigne sans action dominante - adulte soigne`() {
            val teen = creature(age = Duration.ofDays(7).minusHours(1)).copy(
                phaseStats = CareStats(
                    careIntegral = 80.0 * 100, hours = 100.0,
                    actions = mapOf(ActionType.PLAY to 3, ActionType.FEED_MEAL to 10),
                ),
            )
            assertEquals(Form.HERAUT, simulate(teen, T0.plusHours(2), ZONE, FROZEN).state.form)
        }

        @Test
        fun `ado moyen - excentrique par defaut`() {
            val teen = creature(age = Duration.ofDays(7).minusHours(1)).copy(
                phaseStats = CareStats(careIntegral = 60.0 * 100, hours = 100.0),
            )
            assertEquals(Form.PIGEON_OPERA, simulate(teen, T0.plusHours(2), ZONE, FROZEN).state.form)
        }

        @Test
        fun `les 3 especes ont leur arbre de 6 formes`() {
            for (lineage in listOf(Lineage.BULBE, Lineage.PLUMO, Lineage.MOTTE)) {
                for (stage in Form.Stage.entries) assertNotNull(Form.of(lineage, stage), "$lineage $stage")
            }
            assertNull(Form.of(Lineage.PLOUF, Form.Stage.BABY))
        }

        @Test
        fun `le score de soin et les actions de la phase sont remis a zero au passage`() {
            val baby = creature(phase = Phase.BABY, age = Duration.ofDays(2).minusMinutes(10))
            val played = applyAction(baby, ActionType.PLAY, T0, ZONE).state
            assertEquals(1, played.phaseStats.actions[ActionType.PLAY])
            val teen = simulate(played, T0.plusHours(1), ZONE).state
            assertEquals(Phase.TEEN, teen.phase)
            assertEquals(0, teen.phaseStats.totalActions)
            assertTrue(teen.phaseStats.hours < 1.0)
        }

        @Test
        fun `eclosion 30 min apres le choix`() {
            val egg = creature(lineage = Lineage.MOTTE, phase = Phase.EGG).copy(hatchAt = T0.plus(Duration.ofMinutes(30)))
            val result = simulate(egg, T0.plusHours(1), ZONE)
            assertEquals(Hatched(T0.plus(Duration.ofMinutes(30)), Lineage.MOTTE), result.events.first())
            assertEquals(Phase.BABY, result.state.phase)
            assertEquals(Form.MOTTE_BEBE, result.state.form)
            assertEquals(T0.plus(Duration.ofMinutes(30)), result.state.bornAt)
            assertTrue(result.state.needs.hunger < 100.0)
        }

        @Test
        fun `vieillesse - ancien a 30 jours, depart paisible entre 40 et 50 jours`() {
            val adult = creature(phase = Phase.ADULT, age = Duration.ofDays(29))
            val born = adult.bornAt!!
            val result = simulate(adult, T0.plus(Duration.ofDays(30)), ZONE, FROZEN)
            assertEquals(BecameElder(born.plus(Duration.ofDays(30))), result.events.filterIsInstance<BecameElder>().single())
            val died = result.events.filterIsInstance<Died>().single()
            assertEquals(DeathCause.OLD_AGE, died.cause)
            val age = Duration.between(born, died.at)
            assertTrue(age >= Duration.ofDays(40) && age <= Duration.ofDays(50), "parti à $age")
            assertEquals(result.state.elderDeathAt, died.at)
        }

        @Test
        fun `l'age du depart depend de la creature mais pas de l'appel`() {
            fun departure(id: Long) = simulate(
                creature(phase = Phase.ADULT, age = Duration.ofDays(29), id = id), T0.plus(Duration.ofDays(2)), ZONE, FROZEN,
            ).state.elderDeathAt
            assertEquals(departure(1), departure(1))
            assertTrue((1L..5L).map(::departure).toSet().size > 1)
        }
    }

    @Nested
    inner class DetresseEtMort {
        private val empty = Needs(0.0, 0.0, 0.0, 0.0)

        @Test
        fun `pas de mort surprise - 71 h a 0 vivant, 72 h Died(NEGLECT)`() {
            val start = creature(needs = empty)
            val after71 = simulate(start, T0.plusHours(71), ZONE)
            assertTrue(after71.state.phase != Phase.DEAD)
            assertEquals(71.0, after71.state.distress, 1e-6)

            val after73 = simulate(start, T0.plusHours(73), ZONE)
            val died = after73.events.filterIsInstance<Died>().single()
            assertEquals(DeathCause.NEGLECT, died.cause)
            assertTrue(near(T0.plusHours(72), died.at))
            assertEquals(Phase.DEAD, after73.state.phase)
        }

        @Test
        fun `les signes - detresse 24 puis 48, une seule fois chacun`() {
            val events = simulate(creature(needs = empty), T0.plusHours(60), ZONE).events
            assertTrue(near(T0.plusHours(24), events.filterIsInstance<DistressFading>().single().at))
            assertTrue(near(T0.plusHours(48), events.filterIsInstance<DistressWill>().single().at))
        }

        @Test
        fun `recul de la detresse - 50 h a 0, un repas, 30 h sans soin, pas encore 72`() {
            val start = creature(lineage = Lineage.MOTTE, needs = empty)
            val fifty = simulate(start, T0.plusHours(50), ZONE).state
            assertEquals(50.0, fifty.distress, 1e-6)
            val fed = applyAction(fifty, ActionType.FEED_MEAL, T0.plusHours(50), ZONE).state
            val later = simulate(fed, T0.plusHours(80), ZONE)
            assertTrue(later.state.phase != Phase.DEAD)
            assertTrue(later.state.distress < 72.0, "détresse ${later.state.distress}")
        }

        @Test
        fun `abandon total depuis l'eclosion - un bebe Plumo jamais soigne meurt au plus tot apres 3 jours`() {
            val baby = creature(phase = Phase.BABY, age = Duration.ZERO)
            val died = simulate(baby, T0.plus(Duration.ofDays(30)), ZONE).events.filterIsInstance<Died>().single()
            assertTrue(Duration.between(T0, died.at) > Duration.ofDays(3), "mort après ${Duration.between(T0, died.at)}")
        }

        @Test
        fun `une creature morte ne bouge plus`() {
            val dead = simulate(creature(needs = empty), T0.plusHours(80), ZONE).state
            val later = simulate(dead, T0.plusHours(200), ZONE)
            // Rien ne bouge, sauf l'horloge ; le seul événement est l'œuf posé sur la tombe.
            assertEquals(dead.copy(lastUpdate = later.state.lastUpdate), later.state)
            assertEquals(listOf(NewEggAvailable::class), later.events.map { it::class })
            assertEquals(
                RefusalReason.DEAD,
                (applyAction(dead, ActionType.FEED_MEAL, T0.plusHours(100), ZONE).events.last() as ActionRefused).reason,
            )
        }

        @Test
        fun `l'energie seule ne cause pas de detresse`() {
            val tired = creature(needs = Needs(80.0, 80.0, 80.0, 0.0))
            assertEquals(0.0, simulate(tired, T0.plusHours(5), ZONE).state.distress)
        }
    }

    @Nested
    inner class Maladies {
        @Test
        fun `maladie - proprete Vide pendant 6 h declenche Moisi, un lavage la guerit`() {
            val start = creature(lineage = Lineage.MOTTE, needs = Needs(100.0, 5.0, 100.0, 100.0))
            val result = simulate(start, T0.plusHours(8), ZONE)
            assertEquals(IllnessStarted(T0.plusHours(6), Illness.MOISI), result.events.filterIsInstance<IllnessStarted>().single())
            assertTrue(Illness.MOISI in result.state.illnesses)

            val washed = applyAction(result.state, ActionType.WASH, T0.plusHours(8), ZONE)
            assertTrue(washed.events.contains(IllnessCured(T0.plusHours(8), Illness.MOISI)))
            assertTrue(washed.state.illnesses.isEmpty())
        }

        @Test
        fun `Maigrichon - faim Vide 12 h, gueri apres 2 repas`() {
            val start = creature(lineage = Lineage.MOTTE, needs = Needs(0.0, 100.0, 100.0, 100.0))
            val sick = simulate(start, T0.plusHours(13), ZONE).state
            assertTrue(Illness.MAIGRICHON in sick.illnesses)
            val once = applyAction(sick, ActionType.FEED_MEAL, T0.plusHours(13), ZONE).state
            assertTrue(Illness.MAIGRICHON in once.illnesses)
            val twice = applyAction(once, ActionType.FEED_MEAL, T0.plusHours(13), ZONE)
            assertFalse(Illness.MAIGRICHON in twice.state.illnesses)
            assertTrue(twice.events.any { it is IllnessCured })
        }

        @Test
        fun `une jauge qui remonte avant 6 h n'est pas malade`() {
            val start = creature(lineage = Lineage.MOTTE, needs = Needs(100.0, 5.0, 100.0, 100.0))
            val washed = applyAction(start, ActionType.WASH, T0.plusHours(5), ZONE).state
            assertTrue(Need.CLEAN !in washed.emptySince)
            assertTrue(simulate(washed, T0.plusHours(12), ZONE).state.illnesses.isEmpty())
        }
    }

    @Nested
    inner class Actions {
        @Test
        fun `rendements decroissants - le 3e jeu dans l'heure donne +5`() {
            val start = creature(lineage = Lineage.MOTTE, needs = Needs(100.0, 100.0, 10.0, 100.0))
            val one = applyAction(start, ActionType.PLAY, T0, ZONE).state
            val two = applyAction(one, ActionType.PLAY, T0, ZONE).state
            val three = applyAction(two, ActionType.PLAY, T0, ZONE).state
            assertEquals(35.0, one.needs.mood, 1e-9)
            assertEquals(60.0, two.needs.mood, 1e-9)
            assertEquals(65.0, three.needs.mood, 1e-9)
            assertEquals(85.0, three.needs.energy, 1e-9)
        }

        @Test
        fun `Plumo aime jouer - +35`() {
            val start = creature(needs = Needs(100.0, 100.0, 10.0, 100.0))
            assertEquals(45.0, applyAction(start, ActionType.PLAY, T0, ZONE).state.needs.mood, 1e-9)
        }

        @Test
        fun `trop fatigue pour jouer`() {
            val start = creature(needs = Needs(100.0, 100.0, 50.0, 5.0))
            val result = applyAction(start, ActionType.PLAY, T0, ZONE)
            assertEquals(RefusalReason.TOO_TIRED, (result.events.last() as ActionRefused).reason)
            assertEquals(50.0, result.state.needs.mood, 1e-9)
        }

        @Test
        fun `caresser ne reveille pas, et ne rapporte plus rien apres 10 par heure`() {
            var c = applyAction(creature(needs = Needs(100.0, 100.0, 10.0, 100.0)), ActionType.BED, T0, ZONE).state
            repeat(12) { c = applyAction(c, ActionType.PET, T0, ZONE).state }
            assertTrue(c.asleep)
            assertEquals(60.0, c.needs.mood, 1e-9)
        }
    }

    @Nested
    inner class Bilans {
        @Test
        fun `le jour simule se clot a 4 h locale`() {
            val result = simulate(creature(), T0.plus(Duration.ofHours(17)), ZONE)
            val closed = result.events.filterIsInstance<DayClosed>().single()
            assertEquals(LocalDate.of(2026, 1, 5), closed.day)
            assertEquals(T0.plusHours(16), closed.at)
            assertEquals(16.0, closed.stats.hours, 1e-9)
            assertTrue(closed.stats.careScore in 0.0..100.0)
        }

        @Test
        fun `heures de negligence - au moins 2 jauges Vides`() {
            val start = creature(lineage = Lineage.MOTTE, needs = Needs(0.0, 0.0, 100.0, 100.0))
            val result = simulate(start, T0.plusHours(3), ZONE)
            assertEquals(3.0, result.state.phaseStats.neglectHours, 1e-9)
        }
    }

    @Nested
    inner class Rappels {
        @Test
        fun `la faim d'un ado Plumo urge 6 h apres un repas complet`() {
            val reminders = upcomingReminders(creature(), ZONE)
            val hunger = reminders.first { it.kind == ReminderKind.HUNGER_URGENT }
            assertTrue(near(T0.plusHours(6), hunger.at))
        }

        @Test
        fun `detresse 48 prevue quand tout est vide`() {
            val reminders = upcomingReminders(creature(needs = Needs(0.0, 0.0, 0.0, 0.0)), ZONE)
            assertTrue(near(T0.plusHours(48), reminders.single { it.kind == ReminderKind.DISTRESS_WILL }.at))
        }
    }
}

class SpeciesTest {
    @Test
    fun `choisir un oeuf - espece fixee, eclosion 30 min plus tard`() {
        val egg = creature(lineage = null, phase = Phase.EGG)
        val chosen = chooseEgg(egg, Lineage.BULBE, T0)
        assertEquals(Lineage.BULBE, chosen.lineage)
        assertEquals(T0.plus(Duration.ofMinutes(30)), chosen.hatchAt)
        // Un œuf déjà choisi ne change plus d'avis.
        assertEquals(chosen, chooseEgg(chosen, Lineage.MOTTE, T0.plusHours(0)))
        val hatched = simulate(chosen, T0.plusHours(1), ZONE)
        assertEquals(Form.BULBE_BEBE, hatched.state.form)
    }

    @Test
    fun `un oeuf non choisi n'eclot pas`() {
        val egg = creature(lineage = null, phase = Phase.EGG)
        assertEquals(Phase.EGG, simulate(egg, T0.plus(Duration.ofDays(3)), ZONE).state.phase)
    }

    @Test
    fun `friandise - faim +15, humeur +5, proprete -5, plus d'humeur apres 2 par heure`() {
        var c = creature(needs = Needs(40.0, 50.0, 50.0, 80.0))
        c = applyAction(c, ActionType.FEED_TREAT, T0, ZONE).state
        assertEquals(55.0, c.needs.hunger, 1e-9)
        assertEquals(55.0, c.needs.mood, 1e-9)
        assertEquals(45.0, c.needs.clean, 1e-9)
        c = applyAction(c, ActionType.FEED_TREAT, T0, ZONE).state
        c = applyAction(c, ActionType.FEED_TREAT, T0, ZONE).state
        assertEquals(60.0, c.needs.mood, 1e-9)
        assertEquals(85.0, c.needs.hunger, 1e-9)
    }

    @Test
    fun `aliment bizarre - faim +20, humeur +3, ne salit pas`() {
        val c = applyAction(creature(needs = Needs(40.0, 50.0, 50.0, 80.0)), ActionType.FEED_ODD, T0, ZONE).state
        assertEquals(60.0, c.needs.hunger, 1e-9)
        assertEquals(53.0, c.needs.mood, 1e-9)
        assertEquals(50.0, c.needs.clean, 1e-9)
    }

    @Test
    fun `les 3 especes vivent a des rythmes differents`() {
        fun after8h(l: Lineage) = simulate(creature(lineage = l), T0.plusHours(8), ZONE).state.needs
        val bulbe = after8h(Lineage.BULBE)
        val plumo = after8h(Lineage.PLUMO)
        val motte = after8h(Lineage.MOTTE)
        // Plumo a le plus faim, Bulbe se salit le plus, Motte encaisse.
        assertTrue(plumo.hunger < bulbe.hunger && bulbe.hunger < motte.hunger)
        assertTrue(bulbe.clean < plumo.clean && plumo.clean < motte.clean)
    }

    @Test
    fun `Bulbe est nocturne - il dort le jour`() {
        val bulbe = creature(lineage = Lineage.BULBE, needs = Needs.FULL.copy(energy = 25.0))
        // T0 = 12 h : en pleine fenêtre de sommeil de Bulbe (9 h - 17 h).
        val result = simulate(bulbe, T0.plus(Duration.ofMinutes(1)), ZONE)
        assertTrue(result.state.asleep)
        assertEquals(SleepKind.NIGHT, result.state.sleepKind)
    }
}

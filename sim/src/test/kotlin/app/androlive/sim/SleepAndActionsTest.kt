package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

private fun at(hour: Int, minute: Int = 0, dayOffset: Long = 0): Instant =
    ZonedDateTime.of(2026, 1, 5, hour, minute, 0, 0, ZONE).plusDays(dayOffset).toInstant()

private fun near(expected: Instant, actual: Instant?, tolerance: Duration = Duration.ofMillis(1)): Boolean =
    actual != null && Duration.between(expected, actual).abs() <= tolerance

class SleepAndActionsTest {

    @Nested
    inner class Sommeil {
        @Test
        fun `sommeil Bulbe - couche a 9 h il dort jusqu'a 17 h et l'energie remonte de 20 par heure`() {
            val start = creature(Lineage.BULBE, needs = Needs.FULL.copy(energy = 20.0), lastUpdate = at(9))
            val bed = applyAction(start, ActionType.BED, at(9), ZONE)
            assertTrue(bed.state.asleep)
            assertEquals(SleepKind.NIGHT, bed.state.sleepKind)
            assertEquals(at(17), bed.state.sleepUntil)

            val twoHours = simulate(bed.state, at(11), ZONE)
            assertEquals(60.0, twoHours.state.needs.energy, 1e-9)
            assertTrue(twoHours.state.asleep)

            val evening = simulate(bed.state, at(17, 1), ZONE)
            assertFalse(evening.state.asleep)
            val woke = evening.events.filterIsInstance<WokeUp>().single()
            assertEquals(at(17), woke.at)
            assertEquals(WakeReason.RESTED, woke.reason)
        }

        @Test
        fun `nuit pas assez reposee - il dort jusqu'a energie 100`() {
            // Plumo couché à 6 h (fenêtre jusqu'à 7 h) avec énergie 20 : 100 atteint à 10 h.
            val start = creature(needs = Needs.FULL.copy(energy = 20.0), lastUpdate = at(6))
            val bed = applyAction(start, ActionType.BED, at(6), ZONE)
            val result = simulate(bed.state, at(12), ZONE)
            assertTrue(near(at(10), result.events.filterIsInstance<WokeUp>().single().at))
        }

        @Test
        fun `sieste hors fenetre - 1 h au plus`() {
            val bed = applyAction(creature(), ActionType.BED, T0, ZONE)
            assertEquals(SleepKind.NAP, bed.state.sleepKind)
            assertEquals(T0.plusHours(1), bed.state.sleepUntil)
            assertFalse(simulate(bed.state, T0.plusHours(2), ZONE).state.asleep)
        }

        @Test
        fun `deja endormi - coucher est ignore`() {
            val asleep = applyAction(creature(), ActionType.BED, T0, ZONE).state
            val again = applyAction(asleep, ActionType.BED, T0.plus(Duration.ofMinutes(10)), ZONE)
            assertEquals(asleep.sleepUntil, again.state.sleepUntil)
            assertTrue(again.events.none { it is ActionApplied })
        }

        @Test
        fun `sommeil spontane - energie a 0 il s'endort seul et remonte jusqu'a 60`() {
            val start = creature(needs = Needs.FULL.copy(energy = 3.0))
            val result = simulate(start, T0.plusHours(6), ZONE)

            val fell = result.events.filterIsInstance<FellAsleepAlone>().single()
            // Plumo ado éveillé de jour : énergie -7,5 / h, de 3 à 0 en 24 min.
            assertTrue(near(T0.plus(Duration.ofMinutes(24)), fell.at))
            val woke = result.events.filterIsInstance<WokeUp>().single()
            assertTrue(near(fell.at.plus(Duration.ofHours(3)), woke.at))
            assertFalse(result.state.asleep)
        }

        @Test
        fun `fenetre de sommeil - eveille il s'endort seul sous 30`() {
            // Plumo à 20 h avec énergie 40 : 32,5 à 21 h, puis -11,25 / h, 30 atteint vers 21 h 13.
            val start = creature(needs = Needs.FULL.copy(energy = 40.0), lastUpdate = at(20))
            val result = simulate(start, at(23), ZONE)
            val fell = result.events.filterIsInstance<FellAsleepAlone>().single()
            assertTrue(near(at(21).plusHours(2.5 / 11.25), fell.at))
            assertTrue(result.state.asleep)
            assertEquals(at(7, dayOffset = 1), result.state.sleepUntil)
        }

        @Test
        fun `une nuit complete - endormi le soir, reveille le matin, faim ralentie`() {
            val start = creature(needs = Needs.FULL.copy(energy = 31.0), lastUpdate = at(20, 50))
            val morning = simulate(start, at(8, dayOffset = 1), ZONE)
            assertEquals(1, morning.events.filterIsInstance<FellAsleepAlone>().size)
            assertEquals(1, morning.events.filterIsInstance<WokeUp>().size)
            assertFalse(morning.state.asleep)
            // Reposé à 100, réveillé à 7 h, puis 1 h éveillé : -7,5.
            assertEquals(92.5, morning.state.needs.energy, 1e-6)
        }

        @Test
        fun `fenetre qui passe minuit et fenetre de jour`() {
            val night = SleepWindow(21, 0, 7, 0)
            assertTrue(java.time.LocalTime.of(23, 0) in night)
            assertTrue(java.time.LocalTime.of(3, 0) in night)
            assertFalse(java.time.LocalTime.of(7, 0) in night)
            val nap = SleepWindow(14, 0, 15, 30)
            assertTrue(java.time.LocalTime.of(15, 29) in nap)
            assertFalse(java.time.LocalTime.of(15, 30) in nap)
        }
    }

    @Nested
    inner class Actions {
        @Test
        fun `nourrir - faim +35 et proprete -10`() {
            val start = creature(needs = Needs(hunger = 40.0, clean = 50.0, mood = 80.0, energy = 80.0))
            val result = applyAction(start, ActionType.FEED_MEAL, T0, ZONE)
            assertEquals(75.0, result.state.needs.hunger, 1e-9)
            assertEquals(40.0, result.state.needs.clean, 1e-9)
            assertEquals(ActionApplied(T0, ActionType.FEED_MEAL), result.events.last())
        }

        @Test
        fun `refus - nourrir a faim 100 emet ActionRefused et humeur -2`() {
            val start = creature(needs = Needs.FULL.copy(mood = 50.0))
            val result = applyAction(start, ActionType.FEED_MEAL, T0, ZONE)
            assertEquals(ActionRefused(T0, ActionType.FEED_MEAL, RefusalReason.FULL), result.events.last())
            assertEquals(48.0, result.state.needs.mood, 1e-9)
            assertEquals(100.0, result.state.needs.hunger, 1e-9)
        }

        @Test
        fun `nourrir ne depasse jamais 100`() {
            val start = creature(needs = Needs.FULL.copy(hunger = 90.0))
            assertEquals(100.0, applyAction(start, ActionType.FEED_MEAL, T0, ZONE).state.needs.hunger)
        }

        @Test
        fun `laver - proprete 100, et humeur -3 au 2e lavage dans l'heure`() {
            val start = creature(needs = Needs(80.0, 20.0, 70.0, 80.0))
            val first = applyAction(start, ActionType.WASH, T0, ZONE)
            assertEquals(100.0, first.state.needs.clean)
            val moodAfterFirst = first.state.needs.mood
            assertEquals(70.0, moodAfterFirst, 1e-9)

            val second = applyAction(first.state, ActionType.WASH, T0.plus(Duration.ofMinutes(20)), ZONE)
            val moodDrift = 70.0 - simulate(first.state, T0.plus(Duration.ofMinutes(20)), ZONE).state.needs.mood
            assertEquals(70.0 - moodDrift - 3.0, second.state.needs.mood, 1e-9)

            // Plus d'une heure après le précédent : pas de pénalité.
            val later = applyAction(second.state, ActionType.WASH, T0.plusHours(2), ZONE)
            val drift = simulate(second.state, T0.plusHours(2), ZONE).state.needs.mood
            assertEquals(drift, later.state.needs.mood, 1e-9)
        }

        @Test
        fun `une action reveille`() {
            val asleep = applyAction(creature(needs = Needs.FULL.copy(hunger = 40.0)), ActionType.BED, T0, ZONE).state
            val fed = applyAction(asleep, ActionType.FEED_MEAL, T0.plus(Duration.ofMinutes(10)), ZONE)
            assertFalse(fed.state.asleep)
            assertTrue(fed.events.any { it is WokeUp && it.reason == WakeReason.ACTION })
        }

        @Test
        fun `un oeuf ou un mort refuse toute action`() {
            val egg = creature(lineage = null, phase = Phase.EGG)
            assertEquals(
                RefusalReason.NOT_HATCHED,
                (applyAction(egg, ActionType.FEED_MEAL, T0, ZONE).events.last() as ActionRefused).reason,
            )
            val dead = creature(phase = Phase.DEAD)
            assertEquals(
                RefusalReason.DEAD,
                (applyAction(dead, ActionType.WASH, T0, ZONE).events.last() as ActionRefused).reason,
            )
        }

        @Test
        fun `l'action simule d'abord jusqu'a son instant`() {
            val result = applyAction(creature(needs = Needs.FULL.copy(hunger = 50.0)), ActionType.FEED_MEAL, T0.plusHours(2), ZONE)
            assertEquals(50 - 2 * 100.0 / 12 * 1.4 + 35, result.state.needs.hunger, 1e-9)
            assertEquals(T0.plusHours(2), result.state.lastUpdate)
        }

        @Test
        fun `les actions de plus d'une heure sont oubliees`() {
            val washed = applyAction(creature(), ActionType.WASH, T0, ZONE).state
            assertEquals(1, washed.recentActions.size)
            assertTrue(simulate(washed, T0.plusHours(2), ZONE).state.recentActions.isEmpty())
        }
    }

    @Nested
    inner class JournalAbsence {
        @Test
        fun `une nuit racontee - garde l'endormissement et les jauges vides, une ligne par type`() {
            val events = listOf(
                TierCrossed(at(18), Need.HUNGER, Tier.GOOD, Tier.OK),
                TierCrossed(at(22), Need.HUNGER, Tier.URGENT, Tier.EMPTY),
                FellAsleepAlone(at(21)),
                FellAsleepAlone(at(23)),
                WokeUp(at(7, dayOffset = 1), WakeReason.RESTED),
                TierCrossed(at(2, dayOffset = 1), Need.CLEAN, Tier.URGENT, Tier.EMPTY),
            )
            val journal = absenceJournal(events)
            assertEquals(
                listOf(
                    FellAsleepAlone(at(21)),
                    TierCrossed(at(22), Need.HUNGER, Tier.URGENT, Tier.EMPTY),
                    TierCrossed(at(2, dayOffset = 1), Need.CLEAN, Tier.URGENT, Tier.EMPTY),
                ),
                journal,
            )
        }

        @Test
        fun `3 lignes au plus, les plus importantes d'abord`() {
            val events = Need.entries.map { TierCrossed(at(10 + it.ordinal), it, Tier.URGENT, Tier.EMPTY) } +
                FellAsleepAlone(at(20))
            val journal = absenceJournal(events)
            assertEquals(3, journal.size)
            assertTrue(journal.any { it is FellAsleepAlone })
            assertEquals(journal.sortedBy { it.at }, journal)
        }

        @Test
        fun `rien de notable - journal vide`() {
            assertTrue(absenceJournal(listOf(TierCrossed(at(9), Need.MOOD, Tier.GOOD, Tier.OK))).isEmpty())
        }
    }
}

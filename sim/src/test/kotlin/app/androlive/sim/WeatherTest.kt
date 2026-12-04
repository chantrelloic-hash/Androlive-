package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

private val NORTH = Climate(seed = 42, hemisphere = Hemisphere.NORTH)

/** Instants toutes les [stepHours] heures sur [days] jours à partir de [from]. */
private fun hours(from: Instant, days: Long, stepHours: Long = 1): Sequence<Instant> =
    generateSequence(from) { it.plusHours(stepHours) }.takeWhile { it.isBefore(from.plus(Duration.ofDays(days))) }

class WeatherTest {

    @Nested
    inner class Meteo {
        @Test
        fun `meteo deterministe - meme graine et meme instant, meme meteo, deux graines, deux series`() {
            val a = hours(T0, 30, 6).map { weatherAt(NORTH, it, ZONE) }.toList()
            val again = hours(T0, 30, 6).map { weatherAt(NORTH, it, ZONE) }.toList()
            val other = hours(T0, 30, 6).map { weatherAt(Climate(7), it, ZONE) }.toList()
            assertEquals(a, again)
            assertNotEquals(a.map { it.sky }, other.map { it.sky })
        }

        @Test
        fun `saisons - sur 10 ans, janvier froid et juillet chaud au nord, l'inverse au sud`() {
            val start = ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZONE).toInstant()
            for (hemisphere in Hemisphere.entries) {
                val climate = Climate(3, hemisphere)
                val byMonth = hours(start, 3650, 3).groupBy({ it.atZone(ZONE).monthValue }) { weatherAt(climate, it, ZONE).tempC }
                val january = byMonth.getValue(1).average()
                val july = byMonth.getValue(7).average()
                if (hemisphere == Hemisphere.NORTH) {
                    assertTrue(january < 8 && july > 20, "nord : janvier $january, juillet $july")
                } else {
                    assertTrue(july < 8 && january > 20, "sud : janvier $january, juillet $july")
                }
            }
        }

        @Test
        fun `neige - jamais au-dessus de 2 degres, et il neige parfois en hiver`() {
            // La neige est décidée au début du bloc de 6 h, à la température de cet instant.
            val blocks = hours(T0.minus(Duration.ofHours(12)), 3650, 6).map { weatherAt(NORTH, it, ZONE) }.toList()
            val snow = blocks.filter { it.sky == Sky.SNOW }
            assertTrue(snow.isNotEmpty(), "il neige au moins une fois en 10 ans")
            assertTrue(snow.all { it.tempC < 2.0 }, "neige au-dessus de 2 °C : ${snow.maxOf { it.tempC }}")
        }

        @Test
        fun `le temps change par blocs de 6 h`() {
            // En heures locales : le 29 mars (changement d'heure) compte aussi.
            val firstDay = ZonedDateTime.of(2026, 3, 10, 0, 0, 0, 0, ZONE).toLocalDate()
            for (day in 0L until 60) {
                for (block in 0 until 4) {
                    val skies = (0 until 6).map { h ->
                        val local = firstDay.plusDays(day).atTime(block * 6 + h, 30).atZone(ZONE)
                        weatherAt(NORTH, local.toInstant(), ZONE).sky
                    }.toSet()
                    assertEquals(1, skies.size, "jour $day bloc $block : $skies")
                }
            }
        }

        @Test
        fun `les 6 temps apparaissent, et des phenomenes absurdes, rarement`() {
            val blocks = hours(T0.minus(Duration.ofHours(12)), 3650, 6).map { weatherAt(NORTH, it, ZONE) }.toList()
            assertEquals(Sky.entries.toSet(), blocks.map { it.sky }.toSet())
            val share = blocks.count { it.oddity != null }.toDouble() / blocks.size
            assertTrue(share in 0.003..0.012, "part de phénomènes absurdes : $share")
        }

        @Test
        fun `bornes - le coefficient meteo reste entre 0,7 et 1,3`() {
            for (lineage in Lineage.entries) for (sky in Sky.entries) for (temp in listOf(-10.0, 15.0, 38.0)) {
                val f = weatherFactors(lineage, Weather(temp, sky, null, Season.SUMMER))
                for (need in Need.entries) assertTrue(f[need] in 0.7..1.3, "$lineage $sky $temp $need : ${f[need]}")
            }
            // Bulbe en pleine chaleur : propreté ×1,5 dans le DESIGN, bornée à 1,3.
            assertEquals(1.3, weatherFactors(Lineage.BULBE, Weather(35.0, Sky.CLOUDS, null, Season.SUMMER)).clean, 1e-9)
        }

        @Test
        fun `la meteo change vraiment la vie de la creature`() {
            val c = creature(Lineage.PLUMO, Phase.ADULT)
            val plain = simulate(c, T0.plusHours(48), ZONE).state.needs
            val weathered = simulate(c, T0.plusHours(48), ZONE, climate = NORTH).state.needs
            assertNotEquals(plain, weathered)
        }

        @Test
        fun `foyer - la meteo vient de la graine du foyer`() {
            val c = creature(Lineage.PLUMO, Phase.ADULT)
            val household = Household(1, mapOf(Role.PRINCIPAL to c), weatherSeed = 42)
            val viaHousehold = simulateHousehold(household, T0.plusHours(30), ZONE, hemisphere = Hemisphere.NORTH)
            val direct = simulate(c, T0.plusHours(30), ZONE, climate = NORTH)
            assertEquals(direct.state, viaHousehold.household.members[Role.PRINCIPAL])
            assertEquals(direct.events, viaHousehold.events[c.id])
        }
    }

    @Nested
    inner class Maladies {
        /** Plumo adulte sale, en janvier : il finit par s'enrhumer avec l'une des graines. */
        private fun firstRhume(): Pair<Climate, Instant> {
            val dirty = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(100.0, 40.0, 100.0, 100.0))
            for (seed in 1L..200) {
                val climate = Climate(seed)
                val events = simulate(dirty, T0.plusHours(48), ZONE, climate = climate).events
                val onset = events.filterIsInstance<IllnessStarted>().firstOrNull { it.illness == Illness.RHUME }
                if (onset != null) return climate to onset.at
            }
            error("aucun rhume en 200 graines")
        }

        @Test
        fun `rhume - attrape par le froid quand il est sale, puis guerit seul en 36 h au plus`() {
            val (climate, onset) = firstRhume()
            assertEquals(onset, hourStart(onset, ZONE), "le tirage tombe au début d'une heure")
            val dirty = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(100.0, 40.0, 100.0, 100.0))
            val events = simulate(dirty, onset.plusHours(37), ZONE, climate = climate).events
            val cured = events.filterIsInstance<IllnessCured>().first { it.illness == Illness.RHUME }
            val length = Duration.between(onset, cured.at)
            assertTrue(length >= Duration.ofHours(24) && length <= Duration.ofHours(36), "durée $length")
        }

        @Test
        fun `rhume - jamais quand il est propre et repose`() {
            val clean = creature(Lineage.PLUMO, Phase.ADULT)
            for (seed in 1L..50) {
                val events = simulate(clean, T0.plusHours(3), ZONE, climate = Climate(seed)).events
                assertFalse(events.any { it is IllnessStarted && it.illness == Illness.RHUME }, "graine $seed")
            }
        }

        @Test
        fun `plafond - jamais plus de 2 maladies, quoi qu'il arrive`() {
            for (seed in 1L..10) {
                var c = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(20.0, 20.0, 50.0, 20.0))
                for (h in 1L..240) {
                    c = simulate(c, T0.plusHours(h), ZONE, climate = Climate(seed)).state
                    assertTrue(c.illnesses.size <= 2, "graine $seed, heure $h : ${c.illnesses}")
                    if (c.phase == Phase.DEAD) break
                }
            }
        }

        @Test
        fun `pas de mort par maladie - 2 maladies et des besoins tenus, aucune detresse`() {
            var c = creature(Lineage.BULBE, Phase.ADULT).copy(
                illnesses = mapOf(Illness.RHUME to T0, Illness.COUP_DE_CHALEUR to T0),
                selfCureAt = mapOf(Illness.RHUME to T0.plusHours(1000)),
            )
            for (h in 1L..72) {
                c = simulate(c, T0.plusHours(h), ZONE).state
                assertEquals(0.0, c.distress)
                assertTrue(c.phase != Phase.DEAD)
                c = c.copy(needs = Needs(80.0, 80.0, 80.0, 80.0), emptySince = emptyMap())
            }
        }

        @Test
        fun `effets - le rhume accelere la faim de 20 pour cent`() {
            val healthy = creature(Lineage.PLUMO, Phase.ADULT)
            val sick = healthy.copy(
                illnesses = mapOf(Illness.RHUME to T0),
                selfCureAt = mapOf(Illness.RHUME to T0.plusHours(30)),
            )
            val lostHealthy = 100 - simulate(healthy, T0.plusHours(2), ZONE).state.needs.hunger
            val lostSick = 100 - simulate(sick, T0.plusHours(2), ZONE).state.needs.hunger
            assertEquals(lostHealthy * 1.2, lostSick, 1e-6)
        }

        @Test
        fun `coup de chaleur - gueri apres 3 h au frais`() {
            // En janvier il fait bien moins de 28 °C : 3 heures pleines au frais, puis guéri.
            val c = creature(Lineage.MOTTE, Phase.ADULT).copy(illnesses = mapOf(Illness.COUP_DE_CHALEUR to T0))
            val events = simulate(c, T0.plusHours(5), ZONE, climate = NORTH).events
            val cured = events.filterIsInstance<IllnessCured>().single { it.illness == Illness.COUP_DE_CHALEUR }
            assertEquals(T0.plusHours(4), cured.at)
        }

        @Test
        fun `coup de chaleur - laver le guerit`() {
            val c = creature(Lineage.MOTTE, Phase.ADULT).copy(illnesses = mapOf(Illness.COUP_DE_CHALEUR to T0))
            val result = applyAction(c, ActionType.WASH, T0.plusHours(1).plusSeconds(60), ZONE)
            assertTrue(result.events.any { it is IllnessCured && it.illness == Illness.COUP_DE_CHALEUR })
            assertTrue(result.state.illnesses.isEmpty())
        }
    }

    @Nested
    inner class Soigner {
        private val sick = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(80.0, 80.0, 50.0, 80.0)).copy(
            illnesses = mapOf(Illness.RHUME to T0),
            selfCureAt = mapOf(Illness.RHUME to T0.plusHours(30)),
        )

        @Test
        fun `soigner - guerit le rhume et donne +3 d'humeur`() {
            val before = simulate(sick, T0.plusSeconds(60), ZONE).state.needs.mood
            val result = applyAction(sick, ActionType.HEAL, T0.plusSeconds(60), ZONE)
            assertTrue(result.events.any { it is IllnessCured && it.illness == Illness.RHUME })
            assertTrue(result.state.illnesses.isEmpty())
            assertTrue(result.state.selfCureAt.isEmpty())
            assertEquals(before + 3.0, result.state.needs.mood, 1e-9)
        }

        @Test
        fun `soigner a vide - ActionRefused et humeur -1`() {
            val healthy = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(80.0, 80.0, 50.0, 80.0))
            val before = simulate(healthy, T0.plusSeconds(60), ZONE).state.needs.mood
            val result = applyAction(healthy, ActionType.HEAL, T0.plusSeconds(60), ZONE)
            val refusal = result.events.filterIsInstance<ActionRefused>().single()
            assertEquals(RefusalReason.NOT_SICK, refusal.reason)
            assertEquals(before - 1.0, result.state.needs.mood, 1e-9)
        }

        @Test
        fun `soigner ne guerit pas Moisi, qui se lave`() {
            val moldy = sick.copy(illnesses = mapOf(Illness.MOISI to T0), selfCureAt = emptyMap())
            val result = applyAction(moldy, ActionType.HEAL, T0.plusSeconds(60), ZONE)
            assertEquals(RefusalReason.NOT_SICK, result.events.filterIsInstance<ActionRefused>().single().reason)
            assertTrue(Illness.MOISI in result.state.illnesses)
        }

        @Test
        fun `soigner - une fois par heure au plus`() {
            val healed = applyAction(sick, ActionType.HEAL, T0.plusSeconds(60), ZONE).state
            val sickAgain = healed.copy(illnesses = mapOf(Illness.RHUME to T0.plusSeconds(120)))
            val tooSoon = applyAction(sickAgain, ActionType.HEAL, T0.plusSeconds(30 * 60), ZONE)
            assertEquals(RefusalReason.TOO_SOON, tooSoon.events.filterIsInstance<ActionRefused>().single().reason)
            val later = applyAction(sickAgain, ActionType.HEAL, T0.plusSeconds(61 * 60 + 60), ZONE)
            assertTrue(later.events.any { it is IllnessCured })
        }
    }

    @Test
    fun `les tirages ne dependent pas du decoupage`() {
        val start = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(60.0, 30.0, 70.0, 40.0))
        for (seed in 1L..20) {
            val cl = Climate(seed)
            val once = simulate(start, T0.plusHours(60), ZONE, climate = cl)
            var c = start
            val events = mutableListOf<SimEvent>()
            var t = T0
            var step = 0L
            while (t.isBefore(T0.plusHours(60))) {
                step++
                t = minOf(T0.plusHours(60), t.plusSeconds(step * 1789 % 9000 + 600))
                val r = simulate(c, t, ZONE, climate = cl)
                c = r.state
                events += r.events
            }
            assertEquals(once.state.illnesses, c.illnesses, "graine $seed")
            assertNeedsEqual(once.state.needs, c.needs, 1e-6)
            val illnessEvents = { list: List<SimEvent> -> list.filter { it is IllnessStarted || it is IllnessCured || it is WeatherOddity } }
            assertEquals(illnessEvents(once.events), illnessEvents(events), "graine $seed")
        }
    }
}

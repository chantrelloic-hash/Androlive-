package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Horloge fixe de la spec : 2026-01-05T12:00 en Europe/Paris. */
internal val ZONE: ZoneId = ZoneId.of("Europe/Paris")
internal val T0: Instant = ZonedDateTime.of(2026, 1, 5, 12, 0, 0, 0, ZONE).toInstant()

internal fun creature(
    lineage: Lineage? = Lineage.PLUMO,
    phase: Phase = Phase.TEEN,
    needs: Needs = Needs.FULL,
    lastUpdate: Instant = T0,
    asleep: Boolean = false,
    sleepKind: SleepKind? = null,
    sleepUntil: Instant? = null,
    id: Long = 1,
    distress: Double = 0.0,
    /** Âge au début du test ; par défaut au milieu de la phase. */
    age: Duration = when (phase) {
        Phase.BABY -> Duration.ofHours(1)
        Phase.TEEN -> Duration.ofDays(3)
        Phase.ADULT -> Duration.ofDays(10)
        Phase.ELDER -> Duration.ofDays(35)
        else -> Duration.ZERO
    },
) = Creature(
    id = id,
    householdId = 1,
    role = Role.PRINCIPAL,
    parentIds = emptyList(),
    generation = 1,
    name = "Test",
    lineage = lineage,
    phase = phase,
    form = lineage?.let { l ->
        when (phase) {
            Phase.BABY -> Form.of(l, Form.Stage.BABY)
            Phase.TEEN -> Form.of(l, Form.Stage.TEEN_CARED)
            Phase.ADULT, Phase.ELDER -> Form.of(l, Form.Stage.ADULT_CARED)
            else -> null
        }
    },
    bornAt = if (phase == Phase.EGG) null else lastUpdate.minus(age),
    lastUpdate = lastUpdate,
    needs = needs,
    asleep = asleep,
    sleepUntil = sleepUntil,
    sleepKind = sleepKind,
    distress = distress,
)

internal fun Instant.plusHours(h: Long): Instant = plus(Duration.ofHours(h))

internal fun assertNeedsEqual(expected: Needs, actual: Needs, tolerance: Double = 1e-9) {
    for (need in Need.entries) {
        assertEquals(expected[need], actual[need], tolerance, "besoin $need")
    }
}

class SimulationTest {

    // ---- Critères de fin de l'étape 1 (Plan d'implémentation) ----

    @Test
    fun `faim de base - ado Plumo eveille perd 6 x 8,33 x 1,4 en 6 h`() {
        val result = simulate(creature(), T0.plusHours(6), ZONE)
        assertEquals(30.0, result.state.needs.hunger, 0.01)
        assertEquals(T0.plusHours(6), result.state.lastUpdate)
    }

    @Test
    fun `decoupage neutre - 10 h d'un coup ou 10 fois 1 h donnent le meme etat`() {
        val start = creature(needs = Needs(hunger = 95.0, clean = 72.5, mood = 100.0, energy = 100.0))
        val once = simulate(start, T0.plusHours(10), ZONE)

        var stepped = start
        val steppedEvents = mutableListOf<SimEvent>()
        repeat(10) { i ->
            val r = simulate(stepped, T0.plusHours(i + 1L), ZONE)
            stepped = r.state
            steppedEvents += r.events
        }

        assertNeedsEqual(once.state.needs, stepped.needs)
        assertEquals(once.state.lastUpdate, stepped.lastUpdate)
        assertEquals(once.events.filterIsInstance<TierCrossed>(), steppedEvents.filterIsInstance<TierCrossed>())
        assertEquals(once.state.phaseStats.careScore, stepped.phaseStats.careScore, 1e-9)
    }

    @Test
    fun `decoupage neutre - meme avec des pas qui ne tombent pas sur l'heure`() {
        val start = creature(lastUpdate = T0.plus(Duration.ofMinutes(17)))
        val end = T0.plusHours(9).plus(Duration.ofMinutes(41))
        val once = simulate(start, end, ZONE)

        var stepped = start
        var t = start.lastUpdate
        while (t.isBefore(end)) {
            t = minOf(end, t.plus(Duration.ofMinutes(23)))
            stepped = simulate(stepped, t, ZONE).state
        }
        assertNeedsEqual(once.state.needs, stepped.needs, tolerance = 1e-6)
    }

    @Test
    fun `clamp - aucune jauge ne sort de 0 a 100 quelle que soit la duree`() {
        for (lineage in Lineage.entries) {
            for (phase in listOf(Phase.BABY, Phase.TEEN, Phase.ADULT, Phase.ELDER)) {
                for (days in listOf(0L, 1L, 3L, 30L, 90L, 400L)) {
                    val to = T0.plus(Duration.ofDays(days)).plusHours(5)
                    val needs = simulate(creature(lineage, phase), to, ZONE).state.needs
                    for (need in Need.entries) {
                        assertTrue(needs[need] in 0.0..100.0, "$lineage $phase $days j : $need = ${needs[need]}")
                    }
                }
            }
        }
        val after90Days = simulate(creature(), T0.plus(Duration.ofDays(90)), ZONE).state
        assertEquals(0.0, after90Days.needs.hunger)
        assertEquals(0.0, after90Days.needs.clean)
    }

    @Test
    fun `palier exact - le passage URGENT vers EMPTY est date a l'instant calcule`() {
        // Ado Plumo : faim -100/12 x 1,4 par heure. De 20 à 10 : 10 / 11,666… h = 51 min 25,714 s.
        val start = creature(needs = Needs.FULL.copy(hunger = 20.0))
        val result = simulate(start, T0.plusHours(3), ZONE)

        val crossing = result.events.filterIsInstance<TierCrossed>()
            .single { it.need == Need.HUNGER && it.to == Tier.EMPTY }
        assertEquals(Tier.URGENT, crossing.from)
        val expected = T0.plusNanos((10.0 / (100.0 / 12 * 1.4) * 3_600e9).toLong())
        assertTrue(
            Duration.between(expected, crossing.at).abs() < Duration.ofMillis(1),
            "attendu $expected, obtenu ${crossing.at}",
        )
        // Pas à la fin de la tranche : avant 12 h 52, heure de Paris.
        assertEquals(51, crossing.at.atZone(ZONE).minute)
    }

    @Test
    fun `horloge qui recule - etat inchange et aucun evenement`() {
        val start = creature(needs = Needs.FULL.copy(hunger = 42.0), lastUpdate = T0.plusHours(5))
        val back = simulate(start, T0, ZONE)
        assertEquals(start, back.state)
        assertTrue(back.events.isEmpty())

        val same = simulate(start, start.lastUpdate, ZONE)
        assertEquals(start, same.state)
        assertTrue(same.events.isEmpty())
    }

    @Test
    fun `neutralite du foyer - un foyer d'une creature donne exactement simulate`() {
        val alone = creature(needs = Needs(80.0, 55.0, 100.0, 100.0))
        val household = Household(id = 1, members = mapOf(Role.PRINCIPAL to alone))
        val to = T0.plus(Duration.ofDays(2)).plusHours(7)

        val direct = simulate(alone, to, ZONE)
        val viaHousehold = simulateHousehold(household, to, ZONE)

        assertEquals(direct.state, viaHousehold.household.members.getValue(Role.PRINCIPAL))
        assertEquals(mapOf(alone.id to direct.events), viaHousehold.events)
        assertEquals(household.id, viaHousehold.household.id)
    }

    // ---- Garde-fous supplémentaires ----

    @Nested
    inner class Paliers {
        @Test
        fun `une faim qui se vide traverse les 3 paliers dans l'ordre`() {
            val events = simulate(creature(), T0.plusHours(12), ZONE).events
                .filterIsInstance<TierCrossed>().filter { it.need == Need.HUNGER }
            assertEquals(
                listOf(Tier.GOOD to Tier.OK, Tier.OK to Tier.URGENT, Tier.URGENT to Tier.EMPTY),
                events.map { it.from to it.to },
            )
            assertEquals(events.sortedBy { it.at }, events)
        }

        @Test
        fun `chaque palier n'est emis qu'une fois meme en simulant minute par minute`() {
            var state = creature()
            val events = mutableListOf<SimEvent>()
            for (m in 1..(12 * 60)) {
                val r = simulate(state, T0.plus(Duration.ofMinutes(m.toLong())), ZONE)
                state = r.state
                events += r.events
            }
            val hunger = events.filterIsInstance<TierCrossed>().filter { it.need == Need.HUNGER }
            assertEquals(3, hunger.size)
        }

        @Test
        fun `tierOf - une valeur egale au seuil est dans le palier du dessous`() {
            val tuning = Tuning.DEFAULT
            assertEquals(Tier.GOOD, tuning.tierOf(100.0))
            assertEquals(Tier.GOOD, tuning.tierOf(60.01))
            assertEquals(Tier.OK, tuning.tierOf(60.0))
            assertEquals(Tier.URGENT, tuning.tierOf(30.0))
            assertEquals(Tier.EMPTY, tuning.tierOf(10.0))
            assertEquals(Tier.EMPTY, tuning.tierOf(0.0))
        }
    }

    @Nested
    inner class Coefficients {
        @Test
        fun `bebe - faim x 1,3`() {
            val result = simulate(creature(Lineage.MOTTE, Phase.BABY), T0.plusHours(4), ZONE)
            assertEquals(100 - 4 * (100.0 / 12) * 0.6 * 1.3, result.state.needs.hunger, 1e-9)
        }

        @Test
        fun `Bulbe - proprete x 1,5`() {
            val result = simulate(creature(Lineage.BULBE), T0.plusHours(8), ZONE)
            assertEquals(100 - 8 * (100.0 / 24) * 1.5, result.state.needs.clean, 1e-9)
        }

        @Test
        fun `endormi - faim x 0,6 et proprete x 0,5`() {
            val result = simulate(creature(asleep = true), T0.plusHours(5), ZONE)
            assertEquals(100 - 5 * (100.0 / 12) * 1.4 * 0.6, result.state.needs.hunger, 1e-9)
            assertEquals(100 - 5 * (100.0 / 24) * 0.8 * 0.5, result.state.needs.clean, 1e-9)
        }

        @Test
        fun `humeur - 5 par heure de plus par jauge Vide`() {
            val start = creature(Lineage.MOTTE, needs = Needs(hunger = 5.0, clean = 5.0, mood = 100.0, energy = 100.0))
            val result = simulate(start, T0.plus(Duration.ofMinutes(30)), ZONE)
            val perHour = (100.0 / 36 + 2 * 5.0) * 0.8
            assertEquals(100 - 0.5 * perHour, result.state.needs.mood, 1e-9)
        }

        @Test
        fun `Motte trop propre - humeur 2 par heure de plus au-dessus de 90`() {
            val result = simulate(creature(Lineage.MOTTE), T0.plusHours(1), ZONE)
            // Propreté de 100 à 99,67 : toujours au-dessus de 90 pendant l'heure.
            assertEquals(100 - (100.0 / 36 * 0.8 + 2.0), result.state.needs.mood, 1e-9)
        }

        @Test
        fun `energie x 1,5 eveille pendant la fenetre de sommeil`() {
            // Plumo, fenêtre 21 h - 7 h : de 21 h à 22 h, éveillé avec assez d'énergie.
            val start = creature(lastUpdate = T0.plusHours(9))
            val result = simulate(start, T0.plusHours(10), ZONE)
            assertEquals(100 - 100.0 / 16 * 1.2 * 1.5, result.state.needs.energy, 1e-9)
            assertTrue(!result.state.asleep)
        }

        @Test
        fun `energie remonte de 20 par heure en dormant`() {
            val start = creature(
                needs = Needs.FULL.copy(energy = 40.0),
                asleep = true, sleepKind = SleepKind.NAP, sleepUntil = T0.plusHours(1),
            )
            val result = simulate(start, T0.plus(Duration.ofMinutes(45)), ZONE)
            assertEquals(55.0, result.state.needs.energy, 1e-9)
        }
    }

    @Nested
    inner class CasParticuliers {
        @Test
        fun `un oeuf n'a pas de besoins`() {
            val egg = creature(lineage = null, phase = Phase.EGG)
            val result = simulate(egg, T0.plusHours(48), ZONE)
            assertEquals(Needs.FULL, result.state.needs)
            assertEquals(T0.plusHours(48), result.state.lastUpdate)
            assertTrue(result.events.isEmpty())
        }

        @Test
        fun `une creature morte ne bouge plus`() {
            val dead = creature(phase = Phase.DEAD, needs = Needs(3.0, 4.0, 5.0, 6.0))
            val result = simulate(dead, T0.plusHours(48), ZONE)
            assertEquals(dead, result.state)
            assertTrue(result.events.isEmpty())
        }

        @Test
        fun `rattrapage long - 90 jours d'absence finissent sur une tombe, vite`() {
            simulate(creature(), T0.plus(Duration.ofDays(90)), ZONE) // chauffe la JVM
            val start = System.nanoTime()
            val result = simulate(creature(), T0.plus(Duration.ofDays(90)), ZONE)
            val ms = (System.nanoTime() - start) / 1_000_000
            assertEquals(Phase.DEAD, result.state.phase)
            assertEquals(DeathCause.NEGLECT, result.state.deathCause)
            assertTrue(ms < 200, "rattrapage en $ms ms")
        }

        @Test
        fun `changement d'heure - les tranches restent alignees sur l'heure locale`() {
            // Nuit du passage à l'heure d'hiver 2026 à Paris (25 octobre).
            val beforeDst = ZonedDateTime.of(2026, 10, 25, 1, 30, 0, 0, ZONE).toInstant()
            val start = creature(lastUpdate = beforeDst)
            val result = simulate(start, beforeDst.plusHours(4), ZONE)
            // 4 h réelles écoulées, peu importe l'heure affichée.
            assertEquals(100 - 4 * (100.0 / 12) * 1.4, result.state.needs.hunger, 1e-9)
            // La tranche suivante commence à l'heure locale pile, une heure réelle plus tard au plus.
            val next = nextLocalHour(beforeDst, ZONE)
            assertEquals(0, next.atZone(ZONE).minute)
            assertTrue(Duration.between(beforeDst, next) <= Duration.ofHours(1))
        }

        @Test
        fun `deux appels identiques donnent le meme resultat`() {
            val start = creature(needs = Needs(61.0, 33.0, 100.0, 100.0))
            assertEquals(
                simulate(start, T0.plusHours(30), ZONE),
                simulate(start, T0.plusHours(30), ZONE),
            )
        }
    }
}

package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class LodgersTest {
    private val exact = Tuning(traitJitter = 0.0)
    private val host = creature(Lineage.MOTTE, Phase.ADULT, needs = Needs(90.0, 90.0, 90.0, 90.0))

    private fun household(c: Creature = host, lodger: Lodger? = null, next: java.time.Instant? = null) =
        Household(id = 1, members = mapOf(Role.PRINCIPAL to c), weatherSeed = 7, lodger = lodger, nextGuestAt = next)

    private fun lodger(leavesIn: Long, mood: Double = 70.0, fed: Int = 0) =
        Lodger(LodgerKind.ESCARGOT, T0, T0.plusHours(leavesIn), hunger = 80.0, mood = mood, fedCount = fed, lastUpdate = T0)

    @Test
    fun `un visiteur arrive a l'heure dite et reste 1 a 3 jours`() {
        val r = simulateHousehold(household(next = T0.plusHours(1)), T0.plusHours(2), ZONE)
        val l = r.household.lodger!!
        assertEquals(T0.plusHours(1), l.arrivedAt)
        val stay = Duration.between(l.arrivedAt, l.leavesAt)
        assertTrue(stay >= Duration.ofDays(1) && stay <= Duration.ofDays(3))
        assertNull(r.household.nextGuestAt)
        assertTrue(r.events.getValue(1).any { it is LodgerArrived && it.at == T0.plusHours(1) })
    }

    @Test
    fun `premiere visite tiree entre 7 et 14 jours`() {
        val r = simulateHousehold(household(), T0.plusHours(1), ZONE)
        val next = r.household.nextGuestAt!!
        assertTrue(next >= T0.plus(Duration.ofDays(7)) && next <= T0.plus(Duration.ofDays(14)))
    }

    @Test
    fun `ignore, il repart furieux et la visite suivante est tiree`() {
        val r = simulateHousehold(household(lodger = lodger(1, mood = 30.0)), T0.plusHours(2), ZONE)
        assertNull(r.household.lodger)
        assertTrue(r.events.getValue(1).contains(LodgerLeft(T0.plusHours(1), LodgerKind.ESCARGOT, happy = false)))
        assertEquals(1, r.household.members.getValue(Role.PRINCIPAL).lodgersIgnored)
        val next = r.household.nextGuestAt!!
        assertTrue(next >= T0.plusHours(1).plus(Duration.ofDays(7)))
    }

    @Test
    fun `le colocataire ne meurt pas - ses jauges s'arretent a 0`() {
        val l = lodger(100, mood = 100.0).copy(hunger = 100.0)
        val day = l.at(T0.plusHours(24))
        assertEquals(0.0, day.hunger, 1e-9)
        assertEquals(50.0, day.mood, 1e-9)
        assertEquals(0.0, l.at(T0.plusHours(36)).mood, 1e-9)
        assertEquals(l.at(T0.plusHours(36)), l.at(T0.plusHours(10)).at(T0.plusHours(36)))
    }

    @Test
    fun `nourrir et jouer avec le colocataire`() {
        val h = household(lodger = lodger(48))
        val fed = applyLodgerAction(h, ActionType.FEED_MEAL, T0).lodger!!
        assertEquals(1, fed.fedCount)
        assertEquals(100.0, fed.hunger, 1e-9)
        val played = applyLodgerAction(h, ActionType.PLAY, T0).lodger!!
        assertEquals(90.0, played.mood, 1e-9)
        assertEquals(0, played.fedCount)
    }

    @Test
    fun `Hospitalier - au 3e visiteur nourri, puis les visiteurs restent un jour de plus`() {
        val r = simulateHousehold(household(host.copy(lodgersFed = 2), lodger(1, mood = 60.0, fed = 1)), T0.plusHours(2), ZONE, exact)
        val p = r.household.members.getValue(Role.PRINCIPAL)
        assertTrue(p.has(Trait.HOSPITALIER))
        assertTrue(r.events.getValue(1).contains(LodgerLeft(T0.plusHours(1), LodgerKind.ESCARGOT, happy = true)))
        val again = simulateHousehold(household(p, next = T0.plusHours(3)), T0.plusHours(4), ZONE, exact)
        val l = again.household.lodger!!
        assertTrue(Duration.between(l.arrivedAt, l.leavesAt) >= Duration.ofDays(2))
    }

    @Test
    fun `Territorial - au 3e ignore, puis il chasse les visiteurs`() {
        val r = simulateHousehold(household(host.copy(lodgersIgnored = 2), lodger(1, mood = 10.0)), T0.plusHours(2), ZONE, exact)
        val p = r.household.members.getValue(Role.PRINCIPAL)
        assertTrue(p.has(Trait.TERRITORIAL))
        val again = simulateHousehold(household(p, next = T0.plusHours(3)), T0.plusHours(4), ZONE, exact)
        assertNull(again.household.lodger)
        assertTrue(again.events.getValue(1).any { it is LodgerChased })
        assertNotNull(again.household.nextGuestAt)
    }

    @Test
    fun `pas de visiteur pour un oeuf`() {
        val egg = creature(Lineage.MOTTE, Phase.EGG).copy(bornAt = null, hatchAt = T0.plus(Duration.ofDays(30)))
        val r = simulateHousehold(household(egg, next = T0.plusHours(1)), T0.plusHours(3), ZONE)
        assertNull(r.household.lodger)
        assertNull(r.household.nextGuestAt)
        assertFalse(r.events.values.flatten().any { it is LodgerArrived })
    }

    @Test
    fun `neutralite - couper l'appel pile a l'arrivee ne change rien`() {
        val h = household(next = T0.plusHours(1))
        val once = simulateHousehold(h, T0.plusHours(5), ZONE)
        val a = simulateHousehold(h, T0.plusHours(1), ZONE)
        val b = simulateHousehold(a.household, T0.plusHours(5), ZONE)
        assertEquals(once.household.lodger, b.household.lodger)
        assertEquals(once.household.members, b.household.members)
    }
}

package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class FamilyTest {
    private val elderIn1h = Duration.ofDays(30).minusHours(1)

    private fun adult(score: Double) = creature(Lineage.MOTTE, Phase.ADULT, age = elderIn1h)
        .copy(phaseStats = CareStats(careIntegral = score * 100, hours = 100.0))

    private fun household(vararg members: Creature) =
        Household(id = 1, members = members.associateBy { it.role }, weatherSeed = 42)

    private fun child(phase: Phase = Phase.BABY, needs: Needs = Needs.FULL) =
        creature(Lineage.MOTTE, phase, needs = needs, id = 2).copy(role = Role.CHILD, generation = 2, parentIds = listOf(1))

    @Test
    fun `oeuf merite - un ancien bien soigne pond, la simulation s'arrete a la ponte`() {
        val r = simulateHousehold(household(adult(80.0)), T0.plusHours(5), ZONE)
        val elderAt = T0.plusHours(1)
        val egg = r.laid!!
        assertEquals(Role.CHILD, egg.role)
        assertEquals(Lineage.MOTTE, egg.lineage)
        assertEquals(Phase.EGG, egg.phase)
        assertEquals(2, egg.generation)
        assertEquals(listOf(1L), egg.parentIds)
        assertEquals(elderAt.plus(Tuning.DEFAULT.hatchDelay), egg.hatchAt)
        assertEquals(elderAt, egg.lastUpdate)
        val parent = r.household.members.getValue(Role.PRINCIPAL)
        assertEquals(Phase.ELDER, parent.phase)
        assertEquals(elderAt, parent.lastUpdate)
        assertTrue(r.events.getValue(1).contains(EggLaid(elderAt)))
    }

    @Test
    fun `pas d'oeuf si le score adulte est sous 50, ni si un enfant est la`() {
        assertNull(simulateHousehold(household(adult(40.0)), T0.plusHours(5), ZONE).laid)
        assertNull(simulateHousehold(household(adult(80.0), child()), T0.plusHours(5), ZONE).laid)
    }

    @Test
    fun `heritage - un trait actif du parent et sa cicatrice en trait de famille`() {
        val parent = adult(80.0).copy(traits = listOf(ActiveTrait(Trait.JOUEUR, T0)), scar = Trait.SAUVAGE)
        val egg = layEgg(parent, T0)
        assertEquals(listOf(Trait.JOUEUR), egg.traits.map { it.trait })
        assertEquals(Trait.SAUVAGE, egg.familyTrait)
        assertNull(layEgg(parent.copy(traits = emptyList(), scar = null), T0).familyTrait)
    }

    @Test
    fun `l'enfant eclot dans le foyer et vit au pas du parent`() {
        val first = simulateHousehold(household(adult(80.0)), T0.plusHours(5), ZONE)
        val egg = first.laid!!.copy(id = 2)
        val both = first.household.copy(members = first.household.members + (Role.CHILD to egg))
        val r = simulateHousehold(both, T0.plusHours(5), ZONE)
        val kid = r.household.members.getValue(Role.CHILD)
        assertEquals(Phase.BABY, kid.phase)
        assertEquals(T0.plusHours(5), kid.lastUpdate)
        assertEquals(T0.plusHours(5), r.household.members.getValue(Role.PRINCIPAL).lastUpdate)
    }

    @Test
    fun `passage de relais - l'enfant devient principal, pas d'oeuf sur la tombe`() {
        val parent = creature(Lineage.MOTTE, Phase.ELDER).copy(elderDeathAt = T0.plusHours(2), name = "Vieux")
        val r = simulateHousehold(household(parent, child()), T0.plus(Duration.ofDays(2)), ZONE)
        val heir = r.household.members.getValue(Role.PRINCIPAL)
        assertEquals(2, heir.id)
        assertNull(r.household.members[Role.CHILD])
        assertEquals(listOf(1L), r.left.map { it.id })
        assertEquals(Phase.DEAD, r.left.single().phase)
        assertTrue(r.events.getValue(2).contains(ParentDeparted(T0.plusHours(2), "Vieux")))
        assertTrue(r.events.getValue(1).none { it is NewEggAvailable })
        assertEquals(T0.plus(Duration.ofDays(2)), heir.lastUpdate)
    }

    @Test
    fun `dernier vivant - l'enfant meurt, le parent reste principal`() {
        val doomed = child(needs = Needs(0.0, 0.0, 0.0, 50.0)).copy(
            distress = 71.0,
            emptySince = mapOf(Need.HUNGER to T0, Need.CLEAN to T0, Need.MOOD to T0),
        )
        val r = simulateHousehold(household(adult(80.0).copy(phase = Phase.ELDER), doomed), T0.plus(Duration.ofDays(2)), ZONE)
        assertEquals(1, r.household.members.getValue(Role.PRINCIPAL).id)
        assertNull(r.household.members[Role.CHILD])
        assertEquals(Phase.DEAD, r.left.single().phase)
        assertTrue(r.events.getValue(2).none { it is NewEggAvailable })
    }

    @Test
    fun `neutralite - seul, le foyer revient a simulate`() {
        val solo = creature(Lineage.BULBE, Phase.TEEN)
        val to = T0.plusHours(30)
        val r = simulateHousehold(household(solo), to, ZONE)
        assertEquals(simulate(solo, to, ZONE).state, r.household.members.getValue(Role.PRINCIPAL))
        assertNull(r.laid)
    }

    @Test
    fun `neutralite - a deux, le decoupage des appels ne change rien`() {
        val h = household(creature(Lineage.MOTTE, Phase.ELDER), child(needs = Needs(70.0, 60.0, 40.0, 80.0)))
        val to = T0.plusHours(30)
        val once = simulateHousehold(h, to, ZONE, hemisphere = Hemisphere.NORTH)
        val a = simulateHousehold(h, T0.plus(Duration.ofMinutes(330)), ZONE, hemisphere = Hemisphere.NORTH)
        val b = simulateHousehold(a.household, T0.plusHours(9), ZONE, hemisphere = Hemisphere.NORTH)
        val c = simulateHousehold(b.household, to, ZONE, hemisphere = Hemisphere.NORTH)
        // Au dernier chiffre près des intégrales de soin (sommes flottantes coupées autrement).
        for (role in listOf(Role.PRINCIPAL, Role.CHILD)) {
            val x = once.household.members.getValue(role)
            val y = c.household.members.getValue(role)
            Need.entries.forEach { assertEquals(x.needs[it], y.needs[it], 1e-9) }
            assertEquals(x.copy(phaseStats = y.phaseStats, dayStats = y.dayStats, recentDays = y.recentDays), y)
        }
    }

    @Test
    fun `interactions - ensemble et eveilles, l'humeur tient mieux`() {
        val p = creature(Lineage.MOTTE, Phase.ELDER, needs = Needs(90.0, 90.0, 50.0, 90.0))
        val k = child(needs = Needs(90.0, 90.0, 50.0, 90.0))
        val to = T0.plusHours(4)
        val r = simulateHousehold(household(p, k), to, ZONE)
        assertTrue(r.household.members.getValue(Role.PRINCIPAL).needs.mood > simulate(p, to, ZONE).state.needs.mood)
        assertTrue(r.household.members.getValue(Role.CHILD).needs.mood > simulate(k, to, ZONE).state.needs.mood)
    }

    @Test
    fun `vol de nourriture - l'autre a faim et chipe une part du repas`() {
        val p = creature(Lineage.MOTTE, Phase.ELDER, needs = Needs(40.0, 90.0, 80.0, 90.0))
        val k = child(needs = Needs(30.0, 90.0, 80.0, 90.0)).copy(name = "Petit")
        val r = applyHouseholdAction(household(p, k), Role.PRINCIPAL, ActionType.FEED_MEAL, T0, ZONE)
        val solo = applyAction(p, ActionType.FEED_MEAL, T0, ZONE).state
        val stolen = Tuning.DEFAULT.stealAmount
        assertEquals(solo.needs.hunger - stolen, r.household.members.getValue(Role.PRINCIPAL).needs.hunger, 1e-9)
        assertEquals(30.0 + stolen, r.household.members.getValue(Role.CHILD).needs.hunger, 1e-9)
        assertTrue(r.events.getValue(1).contains(FoodStolen(T0, "Petit")))
    }

    @Test
    fun `cible par defaut - le membre le plus mal en point, sinon le principal`() {
        val p = creature(Lineage.MOTTE, Phase.ELDER, needs = Needs(60.0, 90.0, 80.0, 90.0))
        assertEquals(Role.CHILD, defaultTarget(household(p, child(needs = Needs(20.0, 90.0, 80.0, 90.0)))))
        assertEquals(Role.PRINCIPAL, defaultTarget(household(p, child(phase = Phase.EGG))))
        assertEquals(Role.PRINCIPAL, defaultTarget(household(p.copy(needs = Needs.FULL), child().copy(needs = Needs.FULL))))
    }
}

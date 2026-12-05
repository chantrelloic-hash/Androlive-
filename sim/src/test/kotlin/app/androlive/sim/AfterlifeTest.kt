package app.androlive.sim

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime

class AfterlifeTest {
    private fun local(day: Int, hour: Int, minute: Int = 0): Instant =
        ZonedDateTime.of(2026, 1, day, hour, minute, 0, 0, ZONE).toInstant()

    private val dead = creature(Lineage.PLUMO, Phase.ADULT).copy(
        phase = Phase.DEAD,
        diedAt = local(5, 12),
        deathCause = DeathCause.NEGLECT,
        lastUpdate = local(5, 12),
        generation = 2,
    )

    @Test
    fun `l'oeuf arrive au prochain 7 h local`() {
        assertEquals(local(6, 7), newEggAt(local(5, 12), ZONE))
        assertEquals(local(5, 7), newEggAt(local(5, 3), ZONE))
        assertEquals(local(6, 7), newEggAt(local(5, 7), ZONE), "mort à 7 h pile : le lendemain")
    }

    @Test
    fun `NewEggAvailable une seule fois, quel que soit le decoupage`() {
        val before = simulate(dead, local(6, 6), ZONE)
        assertTrue(before.events.isEmpty())
        assertEquals(dead, before.state, "la tombe ne bouge pas avant 7 h")
        val split = simulate(before.state, local(6, 9), ZONE)
        assertEquals(listOf(NewEggAvailable(local(6, 7))), split.events)
        assertTrue(simulate(split.state, local(7, 9), ZONE).events.isEmpty())
        assertEquals(split.events, simulate(dead, local(6, 9), ZONE).events)
    }

    @Test
    fun `mort puis oeuf dans le meme rattrapage`() {
        val doomed = creature(Lineage.PLUMO, Phase.ADULT, needs = Needs(0.0, 0.0, 0.0, 50.0), distress = 70.0)
            .copy(emptySince = mapOf(Need.HUNGER to T0, Need.CLEAN to T0, Need.MOOD to T0))
        val r = simulate(doomed, T0.plus(Duration.ofDays(2)), ZONE)
        val died = r.events.filterIsInstance<Died>().single()
        val egg = r.events.filterIsInstance<NewEggAvailable>().single()
        assertEquals(newEggAt(died.at, ZONE), egg.at)
        assertEquals(died.at, r.state.diedAt)
    }

    @Test
    fun `oeuf sur la tombe - generation suivante, un souvenir, rien d'autre`() {
        assertNull(eggOnGrave(dead, local(6, 6), ZONE))
        val heir = dead.copy(scar = Trait.RANCUNIER, traits = listOf(ActiveTrait(Trait.JOUEUR, T0)))
        val egg = eggOnGrave(heir, local(6, 8), ZONE)!!
        assertEquals(Phase.EGG, egg.phase)
        assertEquals(3, egg.generation)
        assertNull(egg.lineage)
        assertEquals(Souvenir.CARNET_DE_RANCUNES, egg.heirloom)
        assertTrue(egg.traits.isEmpty() && egg.scar == null && egg.lifeStats == CareStats())
    }

    @Test
    fun `souvenir - le trait le plus ancien, sinon l'espece`() {
        val c = creature(Lineage.BULBE).copy(
            traits = listOf(ActiveTrait(Trait.CALIN, T0.plusHours(5)), ActiveTrait(Trait.SIESTEUR, T0)),
        )
        assertEquals(Souvenir.OREILLER, souvenirOf(c))
        assertEquals(Souvenir.BOCAL_FELE, souvenirOf(creature(Lineage.BULBE)))
        assertEquals(Souvenir.CAILLOU_POLI, souvenirOf(creature(Lineage.MOTTE)))
    }

    @Test
    fun `statistiques de vie - actions et plus longue absence`() {
        var c = creature(Lineage.MOTTE, Phase.ADULT).copy(lastActionAt = T0)
        c = applyAction(c, ActionType.FEED_MEAL, T0.plusHours(5), ZONE).state
        c = applyAction(c, ActionType.PLAY, T0.plusHours(6), ZONE).state
        c = applyAction(c, ActionType.PLAY, T0.plusHours(20), ZONE).state
        assertEquals(mapOf(ActionType.FEED_MEAL to 1, ActionType.PLAY to 2), c.lifeStats.actions)
        assertEquals(Duration.ofHours(14), c.longestAbsence)
    }
}

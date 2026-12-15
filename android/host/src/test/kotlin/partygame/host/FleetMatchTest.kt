package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class FleetMatchTest {
    @Test fun validatesFleetAndHidesUnhitShips() {
        val ships = FleetRules.randomFleet(Random(1))
        assertTrue(FleetRules.valid(ships))
        assertFalse(FleetRules.valid(listOf(listOf(0),listOf(11)),false))
        assertFalse(FleetRules.valid(listOf(listOf(9,10)),false))
        assertEquals(20,ships.flatten().size)
        assertTrue(FleetRules.marks(ships,emptySet(),false).all { it=="unknown" })
        assertEquals(20,FleetRules.marks(ships,emptySet(),true).count { it=="ship" })
    }

    @Test fun timedOutTurnPassesWithoutFiring() {
        var now = 0L
        val party = PartyMatch({ now }, Random(3))
        party.configureFleet(15)
        party.start(PartyMode.BATTLESHIP, linkedMapOf("a" to "Анна", "b" to "Борис"))
        val id = party.view()!!.gameId
        for (player in listOf("a", "b")) {
            party.randomizeFleet(player, id, 1)
            party.readyFleet(player, id, 1)
        }
        val before = party.view()!!
        now += 15001
        assertTrue(party.tick())
        val after = party.view()!!
        assertNotEquals(before.turn, after.turn)
        assertEquals(before.fleets, after.fleets)
        assertEquals(before.scores, after.scores)
        assertNull(after.lastShot)
    }

    @Test fun serverEnforcesTurnAndExtraShotAndRestores() {
        var now=0L
        val party=PartyMatch({ now },Random(3))
        party.configureFleet(20)
        party.start(PartyMode.BATTLESHIP,linkedMapOf("a" to "Анна","b" to "Борис"))
        val id=party.view()!!.gameId
        val a=FleetRules.randomFleet(Random(11))
        val b=FleetRules.randomFleet(Random(12))
        party.arrangeFleet("a",id,1,a)
        party.arrangeFleet("b",id,1,b)
        assertEquals(a,party.privateView("a")!!.fleet)
        assertTrue(party.view()!!.fleets.values.flatten().all { it=="unknown" })
        party.readyFleet("a",id,1)
        party.readyFleet("b",id,1)
        val current=party.view()!!
        val shooter=current.turn!!
        val target=if(shooter=="a")"b" else "a"
        val fleet=if(target=="a")a else b
        val hit=fleet.first().first()
        assertTrue(runCatching { party.shootFleet(target,id,1,hit) }.isFailure)
        party.shootFleet(shooter,id,1,hit)
        assertEquals(shooter,party.view()!!.turn)
        assertEquals("hit",party.view()!!.fleets.getValue(target)[hit])
        assertTrue(runCatching { party.shootFleet(shooter,id,2,hit) }.isFailure)
        val restored=PartyMatch({ now })
        restored.configureFleet(20)
        restored.restore(party.checkpoint()!!)
        assertTrue(restored.view()!!.paused)
        assertEquals(fleet,restored.privateView(target)!!.fleet)
        restored.resume()
        val miss=restored.view()!!.fleets.getValue(target).indices.first { it !in fleet.flatten() }
        restored.shootFleet(shooter,id,2,miss)
        assertEquals(target,restored.view()!!.turn)
        assertEquals(20000L,restored.view()!!.remaining)
    }
}

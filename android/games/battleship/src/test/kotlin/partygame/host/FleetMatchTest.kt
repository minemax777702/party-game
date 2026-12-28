package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import kotlin.random.Random

class FleetMatchTest {
    @Test fun rejectsMoreThanTwoPlayers() {
        val players = linkedMapOf("a" to "Анна", "b" to "Борис", "c" to "Саша")
        assertTrue(runCatching { PartyMatch(BattleshipLifecycle, { 0L }).start(players) }.isFailure)
    }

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
        val party = PartyMatch(BattleshipLifecycle, { now }, Random(3))
        party.configure(BattleshipSettings(15))
        party.start(linkedMapOf("a" to "Анна", "b" to "Борис"))
        val id = party.view()!!.gameId
        for (player in listOf("a", "b")) {
            party.execute(player, id, 1, RandomizeFleet)
            party.execute(player, id, 1, ReadyFleet)
        }
        val before = party.view()!!
        now += 15001
        assertTrue(party.tick())
        val after = party.view()!!
        assertNotEquals(before.publicState.data["turn"], after.publicState.data["turn"])
        assertEquals(before.publicState.data["fleets"], after.publicState.data["fleets"])
        assertEquals(before.scores, after.scores)
        assertNull(after.publicState.data["lastShot"])
    }

    @Test fun serverEnforcesTurnAndExtraShotAndRestores() {
        var now=0L
        val party=PartyMatch(BattleshipLifecycle, { now },Random(3))
        party.configure(BattleshipSettings(20))
        party.start(linkedMapOf("a" to "Анна","b" to "Борис"))
        val id=party.view()!!.gameId
        val a=FleetRules.randomFleet(Random(11))
        val b=FleetRules.randomFleet(Random(12))
        party.execute("a",id,1, ArrangeFleet(a))
        party.execute("b",id,1, ArrangeFleet(b))
        assertEquals(a,party.privateView("a")!!["fleet"])
        assertTrue((party.view()!!.publicState.data["fleets"] as Map<String, List<String>>).values.flatten().all { it=="unknown" })
        party.execute("a",id,1, ReadyFleet)
        party.execute("b",id,1, ReadyFleet)
        val current=party.view()!!
        val shooter=current.publicState.data["turn"] as String
        val target=if(shooter=="a")"b" else "a"
        val fleet=if(target=="a")a else b
        val hit=fleet.first().first()
        assertTrue(runCatching { party.execute(target,id,1, ShootFleet(hit)) }.isFailure)
        party.execute(shooter,id,1, ShootFleet(hit))
        assertEquals(shooter,party.view()!!.publicState.data["turn"])
        assertEquals("hit",(party.view()!!.publicState.data["fleets"] as Map<String, List<String>>).getValue(target)[hit])
        assertTrue(runCatching { party.execute(shooter,id,2, ShootFleet(hit)) }.isFailure)
        val restored=PartyMatch(BattleshipLifecycle, { now })
        restored.configure(BattleshipSettings(20))
        restored.restore(party.checkpoint()!!)
        assertTrue(restored.view()!!.paused)
        assertEquals(fleet,restored.privateView(target)!!["fleet"])
        restored.resume()
        val miss=(restored.view()!!.publicState.data["fleets"] as Map<String, List<String>>).getValue(target).indices.first { it !in fleet.flatten() }
        restored.execute(shooter,id,2, ShootFleet(miss))
        assertEquals(target,restored.view()!!.publicState.data["turn"])
        assertEquals(20000L,restored.view()!!.remaining)
    }
}

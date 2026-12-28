package partygame.server

import org.junit.Assert.*
import org.junit.Test
import partygame.lobby.Player
import partygame.game.*
import java.nio.file.Files

class GamePresentationTest {
    private val members = listOf(Player("a", "Анна", true, true), Player("b", "Борис", false, true))
    private val participants = members.associate { it.id to it.name }

    @Test fun catalogAndSettingsAreIndependent() {
        val directory = Files.createTempDirectory("game-catalog").toFile()
        PartyGameHost(directory, null) { 0L }.use { host ->
            assertEquals(setOf("QUIZ", "REACTION", "WORD_DUEL", "BATTLESHIP"), host.games.keys)
            host.games.getValue("WORD_DUEL").configure(WordDuelSettings(90))
            host.games.getValue("BATTLESHIP").configure(BattleshipSettings(20))
            host.games.getValue("REACTION").start(participants)
            assertFalse(host.games.getValue("WORD_DUEL").active)
            assertFalse(host.games.getValue("BATTLESHIP").active)
            assertEquals(90, host.state(members).getInt("wordSeconds"))
            assertEquals(20, host.state(members).getInt("fleetSeconds"))
        }
        directory.deleteRecursively()
    }

    @Test fun fleetPresentationDoesNotExposeUnhitShips() {
        val directory = Files.createTempDirectory("fleet-presentation").toFile()
        PartyGameHost(directory, null) { 0L }.use { host ->
            val game = host.games.getValue("BATTLESHIP")
            game.start(participants)
            val id = host.state(members).getString("gameId")
            val fleet = FleetRules.randomFleet(kotlin.random.Random(1))
            game.execute(PartyCommandRequest("a", id, 1, ArrangeFleet(fleet)))
            val public = host.state(members).getJSONObject("party").getJSONObject("fleets").getJSONArray("a")
            assertEquals(100, public.length())
            assertTrue((0 until public.length()).all { public.getString(it) == "unknown" })
            assertEquals(10, host.privateState("a")!!.getJSONArray("fleet").length())
            val stored = host.checkpoint()
            PartyGameHost(directory, stored) { 0L }.use { restored ->
                assertTrue(restored.state(members).getBoolean("paused"))
                assertEquals(10, restored.privateState("a")!!.getJSONArray("fleet").length())
            }
        }
        directory.deleteRecursively()
    }

    @Test fun quizPresentationSurvivesCheckpoint() {
        var now = 0L
        val directory = Files.createTempDirectory("game-presentation").toFile()
        val host = PartyGameHost(directory, null) { now }
        host.games.getValue("QUIZ").start(participants)
        now = 3000
        val before = host.state(members)
        assertEquals("QUESTION", before.getString("phase"))
        assertEquals(4, before.getJSONArray("options").length())
        assertTrue(before.getJSONArray("players").getJSONObject(0).getBoolean("participating"))
        assertNull(host.privateState("a"))
        val restored = PartyGameHost(directory, host.checkpoint() as RuntimeCheckpoint) { now }
        val after = restored.state(members)
        assertEquals(before.getString("gameId"), after.getString("gameId"))
        assertEquals(before.getString("question"), after.getString("question"))
        assertTrue(after.getBoolean("paused"))
        host.close()
        restored.close()
        directory.deleteRecursively()
    }

    @Test fun partyPresentationSurvivesCheckpoint() {
        val directory = Files.createTempDirectory("party-presentation").toFile()
        val host = PartyGameHost(directory, null) { 0L }
        host.games.getValue("REACTION").start(participants)
        val before = host.state(members)
        assertEquals("QUESTION", before.getString("phase"))
        assertEquals("WAIT", before.getJSONObject("party").getString("stage"))
        val restored = PartyGameHost(directory, host.checkpoint() as RuntimeCheckpoint) { 0L }
        val after = restored.state(members)
        assertEquals(before.getString("gameId"), after.getString("gameId"))
        assertEquals("WAIT", after.getJSONObject("party").getString("stage"))
        assertEquals(2, after.getJSONArray("players").length())
        host.close()
        restored.close()
        directory.deleteRecursively()
    }
}

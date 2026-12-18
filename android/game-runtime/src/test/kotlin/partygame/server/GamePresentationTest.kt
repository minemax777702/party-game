package partygame.server

import org.junit.Assert.*
import org.junit.Test
import partygame.lobby.Player
import java.nio.file.Files

class GamePresentationTest {
    private val members = listOf(Player("a", "Анна", true, true), Player("b", "Борис", false, true))
    private val participants = members.associate { it.id to it.name }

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
        val restored = PartyGameHost(directory, host.checkpoint() as PartyGameCheckpoint) { now }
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
        val restored = PartyGameHost(directory, host.checkpoint() as PartyGameCheckpoint) { 0L }
        val after = restored.state(members)
        assertEquals(before.getString("gameId"), after.getString("gameId"))
        assertEquals("WAIT", after.getJSONObject("party").getString("stage"))
        assertEquals(2, after.getJSONArray("players").length())
        host.close()
        restored.close()
        directory.deleteRecursively()
    }
}

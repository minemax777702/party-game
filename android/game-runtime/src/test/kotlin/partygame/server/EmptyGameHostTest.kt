package partygame.server

import org.junit.Assert.*
import org.junit.Test
import partygame.lobby.Lobby
import java.io.File

class EmptyGameHostTest {
    @Test fun gameDirectoriesAreSeparatedAndRejectTraversal() {
        val root = java.nio.file.Files.createTempDirectory("game-resources").toFile()
        try {
            val resources = GameResourceDirectories(root)
            val first = resources.forGame("first")
            val second = resources.forGame("second")
            assertNotEquals(first, second)
            File(first, "state").writeText("first")
            assertFalse(File(second, "state").exists())
            assertEquals(first, resources.forGame("first"))
            for (id in listOf("", "..", "../outside", "/absolute", "a/b")) {
                assertThrows(IllegalArgumentException::class.java) { resources.forGame(id) }
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun resourcesReleasedOnce() {
        var releases = 0
        val host = RegisteredGameHost(emptyList(), "", null) { releases++ }
        host.close()
        host.close()
        assertEquals(1, releases)
    }

    @Test fun incompatibleCheckpointRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            RegisteredGameHost(emptyList(), "", RuntimeCheckpoint(2, emptyMap()))
        }
    }

    @Test fun emptyRegistryDoesNotExposeSessionCredentials() {
        val lobby = Lobby("Host")
        val first = lobby.join("First")
        val second = lobby.join("Second")
        PartyGameHostFactory.createWithGames(File("."), null, emptyMap()).use { host ->
            val publicState = host.state(lobby.snapshot().players).toString()
            for (session in listOf(lobby.hostSession, first, second)) {
                assertFalse(publicState.contains(session.token))
                assertNull(host.privateState(session.playerId))
            }
            assertNull(host.privateState("unknown-player"))
        }
    }

    @Test fun emptyRegistrySupportsLobbyAndCheckpoint() {
        val lobby = Lobby("Host")
        lobby.join("Guest")
        val host = PartyGameHostFactory.createWithGames(File("."), null, emptyMap())
        host.use {
            assertTrue(it.games.isEmpty())
            assertEquals("", it.defaultMode)
            val state = it.state(lobby.snapshot().players)
            assertEquals("LOBBY", state.getString("phase"))
            assertEquals("", state.getString("gameId"))
            assertEquals(2, state.getJSONArray("players").length())
            assertNull(it.privateState(lobby.hostSession.playerId))
            val saved = it.checkpoint()
            PartyGameHostFactory.createWithGames(File("."), saved, emptyMap()).use { restored ->
                assertTrue(restored.games.isEmpty())
                assertEquals("LOBBY", restored.state(lobby.snapshot().players).getString("phase"))
            }
        }
    }
}

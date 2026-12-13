package partygame.host

import org.junit.Test
import org.junit.Assert.*
import partygame.game.*
import partygame.lobby.Lobby
import java.io.*

class RecoveryTest {
    @Test fun restorePlayersAndPausedGame() {
        var now = 0L
        val lobby = Lobby("Анна")
        val guest = lobby.join("Иван")
        val players = lobby.start(lobby.hostSession).players.map { it.id }.toSet()
        val quiz = Quiz(QuestionBank.all(), { now })
        quiz.start(players)
        now = 3000
        assertEquals(QuizPhase.QUESTION, quiz.view().phase)
        now = 4000
        quiz.answer(guest.playerId, 1, 0, quiz.view().gameId)
        val saved = ByteArrayOutputStream().also { output ->
            ObjectOutputStream(output).use { it.writeObject(quiz.checkpoint()); it.writeObject(lobby.checkpoint()) }
        }
        now = 100000
        val restored = Quiz(QuestionBank.all(), { now })
        ObjectInputStream(saved.toByteArray().inputStream()).use {
            restored.restore(it.readObject() as QuizCheckpoint)
            val restoredLobby = Lobby("ignored", saved = it.readObject() as partygame.lobby.LobbyCheckpoint)
            assertEquals(lobby.hostSession, restoredLobby.hostSession)
            assertTrue(restoredLobby.reconnect(guest).players.first { p -> p.id == guest.playerId }.connected)
        }
        assertTrue(restored.view().paused)
        assertTrue(guest.playerId in restored.view().answered)
        assertEquals(19000L, restored.view().remainingMillis)
        restored.resume()
        assertFalse(restored.view().paused)
    }
}

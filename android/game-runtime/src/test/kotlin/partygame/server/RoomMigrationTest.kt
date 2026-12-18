package partygame.server

import org.junit.Assert.*
import org.junit.Test
import partygame.game.QuestionBank
import partygame.game.Quiz
import partygame.game.QuizPhase
import partygame.lobby.Lobby
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

class RoomMigrationTest {
    @Test fun migratesSerializedRoomWithoutLosingState() {
        val lobby = Lobby("Анна")
        val guest = lobby.join("Иван")
        val quiz = Quiz(QuestionBank.all(), { 0L })
        quiz.start(lobby.start(lobby.hostSession).players.map { it.id }.toSet())
        val legacy = StoredRoom(RoomCheckpoint("1234", lobby.checkpoint(), quiz.checkpoint(), false, 42, "previous"),
            "QUIZ", null, 90, 20)
        val bytes = ByteArrayOutputStream().also { output ->
            ObjectOutputStream(output).use { it.writeObject(legacy) }
        }.toByteArray()
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() }
        val room = requireNotNull(PartyGameHostFactory.migrate(restored))
        val game = room.gameState as PartyGameCheckpoint
        assertEquals("1234", room.roomCode)
        assertEquals("QUIZ", room.mode)
        assertFalse(room.musicEnabled)
        assertEquals(42, room.musicVolume)
        assertEquals("previous", room.recordedGame)
        assertEquals(guest, room.lobby.members.single { it.player.name == "Иван" }.session)
        assertEquals(QuizPhase.COUNTDOWN, game.quiz.phase)
        assertEquals(90, game.wordSeconds)
        assertEquals(20, game.fleetSeconds)
    }
}

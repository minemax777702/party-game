package partygame.server

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import partygame.lobby.Lobby
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

class RoomMigrationTest {
    @Test fun migratesAllLegacyGameStates() {
        val players = linkedMapOf("a" to "Анна", "b" to "Иван")
        val quiz = Quiz(QuestionBank.all(), { 0L }).checkpoint()
        fun legacy(mode: PartyMode, stage: PartyStage, deck: List<Int> = listOf(0),
                   entries: Map<String, String> = emptyMap(), votes: Map<String, String> = emptyMap(),
                   taps: Map<String, Long> = emptyMap()) =
            PartyGameCheckpoint(quiz, PartyCheckpoint(mode, "game", 1, stage, 2000, players,
                mapOf("a" to 0, "b" to 0), deck, entries, votes, taps, emptyList(), emptyMap(), ""), 90, 20)

        val reaction = LegacyRoomMigration.migrateState(legacy(PartyMode.REACTION, PartyStage.REVEAL, taps = mapOf("a" to 10)))!!
        val reactionState = (reaction.games.getValue("REACTION") as MatchSave).checkpoint!!.state as ReactionState
        assertEquals(10L, reactionState.taps["a"])
        val word = LegacyRoomMigration.migrateState(legacy(PartyMode.WORD_DUEL, PartyStage.WORD_REVIEW,
            entries = mapOf("a" to "слово", "pending:a" to "лес"),
            votes = mapOf("review:a:лес" to "rejected", "b" to "confirmed")))!!
        val wordState = (word.games.getValue("WORD_DUEL") as MatchSave).checkpoint!!.state as WordDuelState
        assertEquals(listOf("слово", "лес"), wordState.words["a"])
        assertEquals(ReviewStatus.REJECTED, wordState.reviews["a"]?.get("лес"))
        assertTrue("b" in wordState.confirmed)
        val fleet = LegacyRoomMigration.migrateState(legacy(PartyMode.BATTLESHIP, PartyStage.FLEET_FIRE,
            entries = mapOf("fleet:a" to "1,2;50", "shots:a" to "1,7", "turn" to "b", "lastShot" to "7", "lastTarget" to "a")))!!
        val fleetState = (fleet.games.getValue("BATTLESHIP") as MatchSave).checkpoint!!.state as FleetState
        assertEquals(listOf(listOf(1,2), listOf(50)), fleetState.fleets["a"])
        assertEquals(setOf(1,7), fleetState.shots["a"])
        assertEquals("b", fleetState.turn)
        assertEquals(7, fleetState.lastShot)
    }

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
        val game = room.gameState as RuntimeCheckpoint
        assertEquals("1234", room.roomCode)
        assertEquals("QUIZ", room.mode)
        assertFalse(room.musicEnabled)
        assertEquals(42, room.musicVolume)
        assertEquals("previous", room.recordedGame)
        assertEquals(guest, room.lobby.members.single { it.player.name == "Иван" }.session)
        assertEquals(QuizPhase.COUNTDOWN, (game.games.getValue("QUIZ") as partygame.game.QuizCheckpoint).phase)
        assertEquals(90, ((game.games.getValue("WORD_DUEL") as partygame.game.MatchSave).settings as partygame.game.WordDuelSettings).seconds)
        assertEquals(20, ((game.games.getValue("BATTLESHIP") as partygame.game.MatchSave).settings as partygame.game.BattleshipSettings).seconds)
    }
}

package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import partygame.lobby.*
import partygame.server.*

class RoomMigrationTest {
    @Test fun oldVirtualPlayersAreRemovedAndMatchIsReset() {
        val lobby = Lobby("Анна")
        val guest = lobby.join("Бот 1")
        lobby.start(lobby.hostSession)
        val quiz = Quiz(QuestionBank.all(), { 0L })
        quiz.start(setOf(lobby.hostSession.playerId, guest.playerId))
        val old = StoredRoomV4(RoomCheckpoint("1234",lobby.checkpoint(),quiz.checkpoint(),true,35,""),"QUIZ",null,45,setOf(guest.playerId),true,30,1)
        val migrated = RoomStorage.migrate(old)
        assertEquals(LobbyPhase.WAITING,migrated.base.lobby.phase)
        assertEquals(listOf(lobby.hostSession.playerId),migrated.base.lobby.members.map { it.player.id })
        assertEquals(QuizPhase.LOBBY,migrated.base.quiz.phase)
        assertTrue(migrated.base.quiz.stats.isEmpty())
        assertNull(migrated.party)
        val restored = Quiz(QuestionBank.all(), { 0L })
        restored.restore(migrated.base.quiz)
        assertEquals(QuizPhase.LOBBY,restored.view().phase)
    }
}

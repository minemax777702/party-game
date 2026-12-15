package partygame.host

import org.junit.Assert.*
import org.junit.Test
import partygame.game.*
import partygame.lobby.Lobby
import kotlin.random.Random

class TestBotDriverTest {
    @Test fun allFiveGamesCompleteWithAutomatedPlayers() {
        for (mode in listOf<PartyMode?>(null) + PartyMode.supported) {
            var now = 0L
            val quiz = Quiz(QuestionBank.all(), { now }, random = Random(21))
            val party = PartyMatch({ now }, Random(22))
            val bots = TestBotDriver({ now }, Random(23))
            val count = mode?.minimum ?: 2
            val players = (1..count).associate { "p$it" to "Игрок $it" }
            if (mode == null) quiz.start(players.keys) else party.start(mode, players)
            var completed = false
            repeat(4000) {
                if (!completed) {
                    now += 250
                    bots.step(quiz, party, players.keys, true)
                    completed = if (mode == null) quiz.view().phase == QuizPhase.RESULTS
                        else party.view()?.stage == PartyStage.RESULTS
                }
            }
            assertTrue("Game did not complete: ${mode?.name ?: "QUIZ"}", completed)
        }
    }

    @Test fun manualHostIsNeverAnsweredFor() {
        var now = 0L
        val quiz = Quiz(QuestionBank.all(), { now }, random = Random(3))
        val party = PartyMatch({ now })
        val driver = TestBotDriver({ now }, Random(4))
        quiz.start(setOf("host", "bot"))
        repeat(24) {
            now += 250
            driver.step(quiz, party, setOf("bot"), false)
        }
        assertEquals(QuizPhase.QUESTION, quiz.view().phase)
        assertEquals(setOf("bot"), quiz.view().answered)
    }

    @Test fun botsCanJoinLockedRoomAndAreRemovableOnlyByAdministrator() {
        val lobby = Lobby("Администратор")
        val host = lobby.hostSession
        lobby.setLocked(host, true)
        val bot = lobby.addBot(host, "Бот 1")
        assertTrue(lobby.snapshot().players.single { it.id == bot.playerId }.connected)
        assertTrue(runCatching { lobby.addBot(bot, "Бот 2") }.isFailure)
        lobby.kick(host, bot.playerId)
        assertEquals(1, lobby.snapshot().players.size)
        assertTrue(lobby.locked)
    }
}

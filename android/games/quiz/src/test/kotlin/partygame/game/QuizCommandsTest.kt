package partygame.game

import org.junit.Assert.*
import org.junit.Test

class QuizCommandsTest {
    @Test fun decodesAnswersAndSettings() {
        val game = QuizRegistration(Quiz(QuestionBank.all(), clock = { 0L }))
        assertEquals(QuizAnswer(2), game.commands.getValue("answer")(mapOf("option" to 2)))
        val config = game.settingsActions.getValue("configure")(mapOf("rounds" to 10, "seconds" to 20,
            "difficulty" to "mixed", "speedBonus" to true, "streakBonus" to false, "automatic" to true))
        assertEquals(GameSettings(10, 20, "all", "mixed", true, false, true), config)
        assertTrue(runCatching { game.commands.getValue("answer")(emptyMap()) }.isFailure)
    }
}

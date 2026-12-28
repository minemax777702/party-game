package partygame.game

import org.junit.Assert.*
import org.junit.Test

class WordDuelCommandsTest {
    @Test fun decodesWordReviewAndSettings() {
        assertEquals(SubmitWord("слово"), WordDuelLifecycle().commands.getValue("word")(mapOf("text" to "слово")))
        assertEquals(ConfirmWords(listOf("ошибка")), WordDuelLifecycle().commands.getValue("confirmWords")(mapOf("excluded" to listOf("ошибка"))))
        assertEquals(WordDuelSettings(60), WordDuelLifecycle().settingsActions.getValue("configureWordDuel")(mapOf("seconds" to 60)))
        assertTrue(runCatching { WordDuelLifecycle().commands.getValue("confirmWords")(mapOf("excluded" to listOf(1))) }.isFailure)
    }
}

package partygame.server

import android.os.SystemClock
import partygame.game.*
import java.io.File
import java.io.Serializable

object PartyGameHostFactory : GameHostFactory {
    override fun create(directory: File, saved: Serializable?): GameHost =
        PartyGameHost(directory, saved)

    override fun migrate(saved: Any): RoomRecord? = LegacyRoomMigration.migrateRoom(saved)
}

internal class PartyGameHost(directory: File, saved: Serializable?, clock: () -> Long = SystemClock::elapsedRealtime) :
    GameHost by createGameHost(directory, saved, clock)

private fun createGameHost(directory: File, saved: Serializable?, clock: () -> Long): GameHost {
    val reviewedWords = ReviewedWordStore(File(directory, "reviewed-words.db"))
    try {
        val registrations = listOf(
            QuizRegistration(Quiz(QuestionBank.all(), clock)),
            PartyMatch(ReactionLifecycle, clock),
            PartyMatch(WordDuelLifecycle(
                isLearnedWord = { word ->
                    runCatching { reviewedWords.contains(word) }.getOrElse { error ->
                        android.util.Log.e("PartyGame", "Could not read reviewed vocabulary", error)
                        false
                    }
                },
                rememberWords = { words ->
                    runCatching { reviewedWords.remember(words) }.onFailure { error ->
                        android.util.Log.e("PartyGame", "Could not save reviewed vocabulary", error)
                    }
                }
            ), clock),
            PartyMatch(BattleshipLifecycle, clock)
        )
        return RegisteredGameHost(registrations, "QUIZ", LegacyRoomMigration.migrateState(saved), reviewedWords::close)
    } catch (error: Exception) {
        reviewedWords.close()
        throw error
    }
}

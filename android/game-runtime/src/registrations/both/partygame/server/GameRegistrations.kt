package partygame.server

import android.os.SystemClock
import partygame.game.RegisteredGame
import partygame.games.quiz.OwnQuizGame
import partygame.games.whoami.WhoAmIGame
import java.io.File

internal object GameRegistrations {
    val factories: Map<String, (File) -> RegisteredGame> = mapOf(
        "who-am-i" to { WhoAmIGame.create(SystemClock::elapsedRealtime) },
        "own-quiz" to { OwnQuizGame.create(SystemClock::elapsedRealtime, directory = it) }
    )
}

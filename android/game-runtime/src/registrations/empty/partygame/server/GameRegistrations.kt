package partygame.server

import partygame.game.RegisteredGame
import java.io.File

internal object GameRegistrations {
    val factories = emptyMap<String, (File) -> RegisteredGame>()
}

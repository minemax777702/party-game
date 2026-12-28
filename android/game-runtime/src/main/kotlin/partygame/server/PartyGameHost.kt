package partygame.server

import java.io.File
import java.io.Serializable
import partygame.game.RegisteredGame

object PartyGameHostFactory : GameHostFactory {
    override fun create(directory: File, saved: Serializable?): GameHost {
        val registrations = emptyList<RegisteredGame>()
        val checkpoint = saved?.let { it as? RuntimeCheckpoint ?: error("Неизвестный формат состояния") }
        return RegisteredGameHost(registrations, registrations.firstOrNull()?.descriptor?.id.orEmpty(), checkpoint)
    }
}

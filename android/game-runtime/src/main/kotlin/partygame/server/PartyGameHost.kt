package partygame.server

import java.io.File
import java.io.Serializable
import partygame.game.RegisteredGame

internal class GameResourceDirectories(directory: File) {
    private val root = File(directory, "games").canonicalFile

    fun forGame(id: String): File {
        require(Regex("[a-zA-Z0-9_-]{1,64}").matches(id)) { "Недопустимый идентификатор игры" }
        val target = File(root, id)
        require(target.canonicalFile == target && target.parentFile == root) { "Недопустимый каталог игры" }
        check(target.isDirectory || target.mkdirs()) { "Не удалось создать каталог игры" }
        return target
    }
}

object PartyGameHostFactory : GameHostFactory {
    override fun create(directory: File, saved: Serializable?): GameHost =
        createWithGames(directory, saved, GameRegistrations.factories)

    internal fun createWithGames(directory: File, saved: Serializable?, factories: Map<String, (File) -> RegisteredGame>): GameHost {
        val checkpoint = saved?.let { it as? RuntimeCheckpoint ?: error("Неизвестный формат состояния") }
        val resources = GameResourceDirectories(directory)
        val registrations = mutableListOf<RegisteredGame>()
        try {
            for ((id, factory) in factories) {
                val game = factory(resources.forGame(id))
                registrations.add(game)
                require(game.descriptor.id == id) { "Идентификатор игры не соответствует регистрации" }
            }
            return RegisteredGameHost(registrations, registrations.firstOrNull()?.descriptor?.id.orEmpty(), checkpoint)
        } catch (failure: Throwable) {
            for (game in registrations.asReversed()) {
                try { game.close() } catch (error: Throwable) {
                    if (error !== failure) failure.addSuppressed(error)
                }
            }
            throw failure
        }
    }
}

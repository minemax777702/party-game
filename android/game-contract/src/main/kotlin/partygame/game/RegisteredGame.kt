package partygame.game
import java.io.Serializable

data class GameDescriptor(val id: String, val title: String, val minimum: Int, val maximum: Int, val rounds: Int? = null)

const val GAME_CONTRACT_VERSION = 1

interface RegisteredGame : AutoCloseable {
    override fun close() = Unit
    val contractVersion: Int get() = GAME_CONTRACT_VERSION
    val active: Boolean
    fun tick(): Boolean = false
    val descriptor: GameDescriptor
    val privateUpdateActions: Set<String> get() = emptySet()
    val settingsActions: Map<String, (CommandPayload) -> PartyGameSettings>
    val commands: Map<String, CommandDecoder>
    val session: GameSession<*, *>
    fun start(players: Map<String, String>)
    fun configure(settings: PartyGameSettings)
    fun execute(request: PartyCommandRequest)
    fun presentation(): GamePresentation
    fun lobbyFields(): Map<String, Any?> = emptyMap()
    fun privatePresentation(player: String): Map<String, Any?>? = null
    fun saveState(): Serializable
    fun restoreState(saved: Serializable)
}

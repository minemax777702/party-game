package partygame.game

data class GameDescriptor(val id: String, val title: String, val minimum: Int, val maximum: Int, val rounds: Int? = null)

interface RegisteredGame {
    val descriptor: GameDescriptor
    val session: GameSession<*, *>
    fun start(players: Map<String, String>)
    fun configure(settings: PartyGameSettings)
    fun execute(request: PartyCommandRequest)
}

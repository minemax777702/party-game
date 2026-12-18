package partygame.game

data class PartyPublicState(
    val prompt: String,
    val submitted: Set<String> = emptySet(),
    val turn: String? = null,
    val letters: String? = null,
    val signalAt: Long? = null,
    val fleets: Map<String, List<String>> = emptyMap(),
    val shipsLeft: Map<String, Int> = emptyMap(),
    val lastShot: Int? = null,
    val lastTarget: String? = null
)

interface PartyViewProvider {
    fun publicState(context: PartyMatchContext): PartyPublicState
    fun privateState(context: PartyMatchContext, player: String): PartyPrivate
}

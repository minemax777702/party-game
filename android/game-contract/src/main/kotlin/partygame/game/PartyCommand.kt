package partygame.game

interface PartyCommand

data class PartyCommandRequest(
    val player: String,
    val match: String,
    val round: Int,
    val command: PartyCommand
)

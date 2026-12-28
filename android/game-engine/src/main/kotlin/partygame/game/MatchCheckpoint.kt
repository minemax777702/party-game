package partygame.game
import java.io.Serializable

data class MatchCheckpoint<S : Serializable>(
    val gameId: String,
    val round: Int,
    val phase: MatchPhase,
    val remaining: Long,
    val players: Map<String, String>,
    val scores: Map<String, Int>,
    val results: Map<String, PartyRoundResult>,
    val summary: String,
    val state: S
) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

data class MatchSave(val settings: Serializable?, val checkpoint: MatchCheckpoint<*>?) : Serializable {
    private companion object { const val serialVersionUID = 1L }
}

data class MatchView(
    val gameId: String, val round: Int, val phase: MatchPhase, val remaining: Long,
    val paused: Boolean, val publicState: MatchPublicState, val scores: Map<String, Int>,
    val results: Map<String, PartyRoundResult>, val summary: String
)

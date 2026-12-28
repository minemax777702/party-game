package partygame.game
import java.io.Serializable
data class PartyRoundResult(val points: Int, val message: String) : Serializable
enum class MatchPhase { PLAYING, REVEAL, RESULTS }

data class GamePresentation(
    val fields: Map<String, Any?>,
    val players: Map<String, Map<String, Any?>> = emptyMap(),
    val defaultScore: Int? = 0
)

data class MatchPublicState(
    val stage: String,
    val prompt: String,
    val submitted: Set<String> = emptySet(),
    val timed: Boolean = false,
    val data: Map<String, Any?> = emptyMap()
)

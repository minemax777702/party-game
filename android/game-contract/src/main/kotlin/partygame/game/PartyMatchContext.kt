package partygame.game
import java.io.Serializable
import kotlin.random.Random

interface PartyMatchContext<S : Serializable, C : PartyGameSettings> {
    val clock: () -> Long
    val random: Random
    val settings: C
    val state: S
    val phase: MatchPhase
    var round: Int
    var deadline: Long
    val players: Map<String, String>
    val scores: MutableMap<String, Int>
    var summary: String
    fun transition(phase: MatchPhase, duration: Long = 0)
    fun validate(player: String, match: String, currentRound: Int)
    fun award(player: String, points: Int, message: String)
}

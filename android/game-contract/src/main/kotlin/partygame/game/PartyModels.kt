package partygame.game

import java.io.Serializable

enum class PartyMode(val title: String, val minimum: Int, val rounds: Int, val maximum: Int = 8) {
    REACTION("Битва на реакцию", 2, 5),
    WORD_DUEL("Словесная дуэль", 2, 5, 2),
    BATTLESHIP("Морской бой", 2, 200, 2);
    companion object {
        val supported = listOf(REACTION, WORD_DUEL, BATTLESHIP)
    }
}

enum class PartyStage { WAIT, SIGNAL, WORDS, WORD_REVIEW, FLEET_SETUP, FLEET_FIRE, REVEAL, RESULTS }
data class PartyChoice(val id: String, val text: String, val owner: String? = null, val truth: Boolean = false) : Serializable
data class PartyRoundResult(val points: Int, val message: String) : Serializable
data class PartyCheckpoint(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val players: Map<String, String>, val scores: Map<String, Int>,
    val deck: List<Int>, val entries: Map<String, String>, val votes: Map<String, String>,
    val taps: Map<String, Long>, val choices: List<PartyChoice>,
    val results: Map<String, PartyRoundResult>, val summary: String
) : Serializable
data class PartyView(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val paused: Boolean, val prompt: String, val choices: List<PartyChoice>,
    val scores: Map<String, Int>, val submitted: Set<String>, val results: Map<String, PartyRoundResult>,
    val summary: String,
    val turn: String? = null,
    val letters: String? = null,
    val signalAt: Long? = null,
    val fleets: Map<String, List<String>> = emptyMap(), val shipsLeft: Map<String, Int> = emptyMap(), val lastShot: Int? = null, val lastTarget: String? = null
)
data class WordReview(val word: String, val status: String, val known: Boolean = false)
data class PartyPrivate(val words: List<String> = emptyList(), val pendingWords: List<WordReview> = emptyList(), val reviewWords: List<WordReview> = emptyList(), val fleet: List<List<Int>> = emptyList())


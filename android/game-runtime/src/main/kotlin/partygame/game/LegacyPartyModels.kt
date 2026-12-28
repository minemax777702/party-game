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
data class PartyCheckpoint(
    val mode: PartyMode, val gameId: String, val round: Int, val stage: PartyStage,
    val remaining: Long, val players: Map<String, String>, val scores: Map<String, Int>,
    val deck: List<Int>, val entries: Map<String, String>, val votes: Map<String, String>,
    val taps: Map<String, Long>, val choices: List<PartyChoice>,
    val results: Map<String, PartyRoundResult>, val summary: String
) : Serializable

package partygame.game

interface PartyMatchContext {
    val clock: () -> Long
    val random: kotlin.random.Random
    val isLearnedWord: (String) -> Boolean
    val rememberWords: (Set<String>) -> Unit
    var mode: PartyMode?
    var round: Int
    var stage: PartyStage
    var deadline: Long
    var players: LinkedHashMap<String, String>
    var scores: LinkedHashMap<String, Int>
    var deck: List<Int>
    var entries: LinkedHashMap<String, String>
    var votes: LinkedHashMap<String, String>
    var taps: LinkedHashMap<String, Long>
    var choices: List<PartyChoice>
    var summary: String
    fun settings(mode: PartyMode): PartyGameSettings
    fun transition(next: PartyStage, duration: Long = 0)
    fun validate(player: String, match: String, currentRound: Int)
    fun award(player: String, points: Int, message: String)
}

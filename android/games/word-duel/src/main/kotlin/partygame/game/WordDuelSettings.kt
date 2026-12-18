package partygame.game

data class WordDuelSettings(val seconds: Int = 45) : PartyGameSettings {
    init {
        require(seconds in listOf(30, 45, 60, 90, 120, 180)) { "Недопустимое время раунда" }
    }
}

val PartyMatchContext.wordSeconds: Int
    get() = (settings(PartyMode.WORD_DUEL) as WordDuelSettings).seconds

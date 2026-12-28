package partygame.game

data class WordDuelSettings(val seconds: Int = 45) : PartyGameSettings, java.io.Serializable {
    private companion object { const val serialVersionUID = 1L }
    init {
        require(seconds in listOf(30, 45, 60, 90, 120, 180)) { "Недопустимое время раунда" }
    }
}

package partygame.game

data class BattleshipSettings(val seconds: Int = 30) : PartyGameSettings, java.io.Serializable {
    private companion object { const val serialVersionUID = 1L }
    init {
        require(seconds in listOf(15, 20, 30, 45, 60)) { "Недопустимое время раунда" }
    }
}

package partygame.game

data class BattleshipSettings(val seconds: Int = 30) : PartyGameSettings {
    init {
        require(seconds in listOf(15, 20, 30, 45, 60)) { "Недопустимое время раунда" }
    }
}

val PartyMatchContext.fleetSeconds: Int
    get() = (settings(PartyMode.BATTLESHIP) as BattleshipSettings).seconds

package partygame.game

data class ArrangeFleet(val ships: List<List<Int>>) : PartyCommand
object RandomizeFleet : PartyCommand
object ReadyFleet : PartyCommand
data class ShootFleet(val cell: Int) : PartyCommand

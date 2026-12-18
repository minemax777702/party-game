package partygame.game

interface PartyLifecycle : PartyViewProvider {
    fun defaultSettings(): PartyGameSettings = EmptyPartyGameSettings

    fun deck(context: PartyMatchContext, rounds: Int): List<Int> =
        (0 until rounds).toList().shuffled(context.random)

    fun open(context: PartyMatchContext)
    fun tick(context: PartyMatchContext): Boolean
}

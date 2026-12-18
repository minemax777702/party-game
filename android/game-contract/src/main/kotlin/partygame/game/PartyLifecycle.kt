package partygame.game

interface PartyLifecycle : PartyViewProvider {
    fun recoveryPolicy(context: PartyMatchContext): PartyRecoveryPolicy = PartyRecoveryPolicy.KEEP_STATE

    fun canPause(context: PartyMatchContext): Boolean = false

    fun skip(context: PartyMatchContext) {
        error("Пропуск недоступен")
    }

    fun execute(context: PartyMatchContext, request: PartyCommandRequest)

    fun defaultSettings(): PartyGameSettings = EmptyPartyGameSettings

    fun deck(context: PartyMatchContext, rounds: Int): List<Int> =
        (0 until rounds).toList().shuffled(context.random)

    fun open(context: PartyMatchContext)
    fun tick(context: PartyMatchContext): Boolean
}

package partygame.game

object ReactionLifecycle : PartyLifecycle {
    override val commands: Map<String, CommandDecoder> = mapOf(
        "tap" to { ReactionTap }
    )

    override fun recoveryPolicy(context: PartyMatchContext): PartyRecoveryPolicy =
        if (context.stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL)) PartyRecoveryPolicy.RESTART_ROUND
        else PartyRecoveryPolicy.KEEP_STATE

    override fun execute(context: PartyMatchContext, request: PartyCommandRequest) {
        with(context) {
            when (val command = request.command) {
                ReactionTap -> gameTap(request.player, request.match, request.round)
                else -> error("Команда недоступна для текущей игры")
            }
        }
    }

    override fun open(context: PartyMatchContext) = with(context) {
        transition(PartyStage.WAIT, random.nextLong(2500, 6501))
    }

    override fun tick(context: PartyMatchContext): Boolean = with(context) {
        when (stage) {
            PartyStage.WAIT -> {
                stage = PartyStage.SIGNAL
                deadline += ReactionRules.signalMillis
                if (taps.size == players.size) revealReaction()
            }
            PartyStage.SIGNAL -> revealReaction()
            else -> return false
        }
        true
    }

    override fun publicState(context: PartyMatchContext) = with(context) {
        PartyPublicState(
            prompt = when (stage) {
                PartyStage.WAIT -> "Ждите сигнала"
                PartyStage.SIGNAL -> "ЖМИ!"
                else -> "Результаты реакции"
            },
            submitted = if (stage in listOf(PartyStage.WAIT, PartyStage.SIGNAL)) taps.keys.toSet() else emptySet(),
            signalAt = when (stage) {
                PartyStage.WAIT -> deadline
                PartyStage.SIGNAL -> deadline - ReactionRules.signalMillis
                else -> null
            }
        )
    }

    override fun privateState(context: PartyMatchContext, player: String) = PartyPrivate()
}
